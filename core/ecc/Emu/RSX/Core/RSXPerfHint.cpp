// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "util/debug_tools.hpp"
#include "RSXPerfHint.h"

#ifdef __ANDROID__

#include "Emu/IdManager.h"
#include "Emu/Cell/PPUThread.h"
#include "Emu/Cell/SPUThread.h"
#include "Emu/Cell/timers.hpp"
#include "Emu/system_config.h"

#include <dlfcn.h>
#include <time.h>
#include <unistd.h>

LOG_CHANNEL(perf_log, "PERF");

namespace rsx
{
	namespace
	{
		// Android 13 and later, looked up at run time: the app also runs on 10
		struct hint_api
		{
			void* (*get_manager)() = nullptr;
			void* (*create_session)(void*, const s32*, size_t, s64) = nullptr;
			int (*update_target)(void*, s64) = nullptr;
			int (*report_actual)(void*, s64) = nullptr;
			void (*close_session)(void*) = nullptr;
			int (*set_threads)(void*, const s32*, size_t) = nullptr; // Android 14
			void* manager = nullptr;

			hint_api()
			{
				// ECC_ADPF=0 in driver_env.txt turns the hints off, to compare
				if (const char* v = ecc::debug_env("ECC_ADPF"); v && v[0] == '0')
				{
					return;
				}

				void* lib = ::dlopen("libandroid.so", RTLD_NOW);
				if (!lib)
				{
					return;
				}

				const auto load = [&](auto& func, const char* name)
				{
					func = reinterpret_cast<std::remove_reference_t<decltype(func)>>(::dlsym(lib, name));
				};

				load(get_manager, "APerformanceHint_getManager");
				load(create_session, "APerformanceHint_createSession");
				load(update_target, "APerformanceHint_updateTargetWorkDuration");
				load(report_actual, "APerformanceHint_reportActualWorkDuration");
				load(close_session, "APerformanceHint_closeSession");
				load(set_threads, "APerformanceHint_setThreads");

				if (get_manager && create_session && update_target && report_actual && close_session)
				{
					manager = get_manager();
				}
			}
		};

		struct hint_session
		{
			const hint_api api{};

			struct tracked_thread
			{
				s32 tid;
				u64 cpu_ns;
			};

			void* session = nullptr;
			s64 target_ns = 0;
			u32 failures = 0;
			u64 next_scan = 0;
			std::vector<tracked_thread> threads; // Emulated CPU threads
			std::vector<s32> tids; // What the session holds, this thread first

			~hint_session()
			{
				if (session)
				{
					api.close_session(session);
				}
			}

			static u64 thread_cpu_ns(s32 tid)
			{
				// The kernel's encoding of "scheduler clock of thread tid". Fails once the thread is gone.
				const clockid_t clock = static_cast<clockid_t>((~static_cast<u32>(tid) << 3) | 6);
				timespec ts{};
				return ::clock_gettime(clock, &ts) == 0 ? ts.tv_sec * 1'000'000'000ull + ts.tv_nsec : 0;
			}

			void scan_threads()
			{
				std::vector<s32> found;

				idm::select<named_thread<ppu_thread>>([&](u32, named_thread<ppu_thread>& ppu)
				{
					found.push_back(static_cast<s32>(thread_ctrl::get_native_tid(ppu)));
				});

				idm::select<named_thread<spu_thread>>([&](u32, named_thread<spu_thread>& spu)
				{
					found.push_back(static_cast<s32>(thread_ctrl::get_native_tid(spu)));
				});

				std::erase(found, 0);
				std::sort(found.begin(), found.end());

				std::vector<tracked_thread> next;
				next.reserve(found.size());

				for (const s32 tid : found)
				{
					const auto old = std::find_if(threads.begin(), threads.end(), [&](const auto& t) { return t.tid == tid; });
					next.push_back({tid, old != threads.end() ? old->cpu_ns : thread_cpu_ns(tid)});
				}

				threads = std::move(next);

				found.insert(found.begin(), static_cast<s32>(::gettid()));

				if (session && found == tids)
				{
					return;
				}

				if (session && api.set_threads && api.set_threads(session, found.data(), found.size()) == 0)
				{
					tids = std::move(found);
					return;
				}

				// No way to change the threads of a session here, or one of them has just exited
				void* created = api.create_session(api.manager, found.data(), found.size(), target_ns);

				if (!created)
				{
					if (++failures == 3)
					{
						perf_log.notice("The system takes no performance hints");
					}

					return;
				}

				if (session)
				{
					api.close_session(session);
				}
				else
				{
					perf_log.notice("Performance hints: %u threads, %d us per frame", ::size32(found), target_ns / 1000);
				}

				session = created;
				failures = 0;
				tids = std::move(found);
			}

			void report(u64 wall_us, u64 busy_us)
			{
				if (!api.manager || failures >= 3)
				{
					return;
				}

				// The busiest emulated thread since the last flip
				u64 busy_ns = busy_us * 1000;

				for (auto& thread : threads)
				{
					const u64 now = thread_cpu_ns(thread.tid);

					if (now > thread.cpu_ns && thread.cpu_ns)
					{
						busy_ns = std::max(busy_ns, now - thread.cpu_ns);
					}

					thread.cpu_ns = now;
				}

				// Paused, loading or just started: not a frame
				if (!wall_us || wall_us > 250'000 || !busy_ns)
				{
					return;
				}

				// A game shows a new frame on every vblank or on every second one. The deadline is the slower
				// of the two it still meets, so a 30 fps game is not driven to 60.
				const u64 vblank_us = 1'000'000 / std::max<u64>(g_cfg.video.vblank_rate, 1);
				const u64 deadline_us = wall_us * 100 >= vblank_us * 2 * 97 ? vblank_us * 2 : vblank_us;
				const s64 new_target = static_cast<s64>(deadline_us * 1000);
				const bool target_changed = std::exchange(target_ns, new_target) != new_target;

				if (const u64 now = get_system_time(); now >= next_scan)
				{
					next_scan = now + 1'000'000;
					scan_threads();
				}

				if (!session)
				{
					return;
				}

				if (target_changed)
				{
					api.update_target(session, target_ns);
				}

				// A late frame took all of its time, whichever threads passed the work along
				const bool late = wall_us * 10 > deadline_us * 11;
				api.report_actual(session, static_cast<s64>(late ? wall_us * 1000 : std::min(busy_ns, wall_us * 1000)));
			}
		};
	}

	void report_frame_to_system(u64 wall_us, u64 busy_us)
	{
		// Closed with the RSX thread, so the next game starts a session of its own
		static thread_local hint_session s_session;
		s_session.report(wall_us, busy_us);
	}
}

#endif
