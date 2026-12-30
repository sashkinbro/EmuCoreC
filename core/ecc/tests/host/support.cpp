// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "util/types.hpp"
#include "util/logs.hpp"
#include "util/atomic.hpp"

#include <cstdio>
#include <condition_variable>
#include <cstdlib>
#include <mutex>

// What the core headers call from the parts of the core that these tests leave out

namespace fmt
{
	[[noreturn]] void raw_verify_error(std::source_location loc, const char8_t* msg, usz object)
	{
		std::fprintf(stderr, "%s:%u: %s (0x%llx)\n", loc.file_name(), static_cast<unsigned>(loc.line()),
			msg ? reinterpret_cast<const char*>(msg) : "verification failed", static_cast<unsigned long long>(object));
		std::abort();
	}

	[[noreturn]] void raw_range_error(std::source_location loc, usz index, usz size)
	{
		std::fprintf(stderr, "%s:%u: index %llu out of %llu\n", loc.file_name(), static_cast<unsigned>(loc.line()),
			static_cast<unsigned long long>(index), static_cast<unsigned long long>(size));
		std::abort();
	}
}

namespace logs
{
	registerer::registerer(channel&)
	{
	}

	void message::broadcast(const char* fmt, const fmt_type_info*, ...) const
	{
		std::fprintf(stderr, "log: %s\n", fmt);
	}
}

namespace utils
{
	u64 _get_main_tid()
	{
		return 0;
	}
}

namespace
{
	std::mutex g_wait_mutex;
	std::condition_variable g_wait_changed;
}

void atomic_wait_engine::wait(const void* data, u32 old_value, u64 /*timeout*/, atomic_wait::info* /*ext*/)
{
	std::unique_lock lock(g_wait_mutex);
	g_wait_changed.wait(lock, [&] { return static_cast<const atomic_t<u32>*>(data)->load() != old_value; });
}

void atomic_wait_engine::notify_all(const void* /*data*/)
{
	{ std::lock_guard lock(g_wait_mutex); }
	g_wait_changed.notify_all();
}
