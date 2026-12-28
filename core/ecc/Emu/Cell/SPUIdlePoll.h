// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "util/atomic.hpp"

// An SPU without work never sleeps on the console: its SPURS kernel asks the job queue again and again, and each
// question is a PUTLLC that writes back what it read. In a fight of Spider-Man 3 five of the six SPUs did only
// that, 12 million times a second, on the cores the game's own threads and the RSX thread were waiting for.
//
// So one idle SPU of a group keeps asking and the others sleep. When it finds something, it wakes them. The sleep
// has a limit, because a queue may hold work that only a certain SPU may take.
//
// Times are in microseconds, of any clock that all threads share.
namespace spu_idle
{
	constexpr u32 no_spu = umax;

	// Unchanged stores in a row, closer together than max_gap, that count as idling: about 50 us of asking
	constexpr u32 polls_until_idle = 128;
	constexpr u32 polls_after_sleep = 16;
	constexpr u64 max_gap = 10;

	// The one who asks was not heard of for so long: the system took its core away, or it is busy
	constexpr u64 max_silence = 200;

	constexpr u64 max_sleep = 500;

	enum class action
	{
		none,
		sleep,
		wake_others,
	};

	// One for each thread group
	struct group_state
	{
		atomic_t<u32> watcher{no_spu};
		atomic_t<u64> watcher_seen{0};
		atomic_t<u32> sleepers{0};
		atomic_t<u32> wakeups{0};
	};

	// One for each SPU
	class poll_state
	{
		u32 m_polls = 0;
		u64 m_last = 0;

		bool was_idle() const
		{
			return m_polls >= polls_until_idle - polls_after_sleep;
		}

	public:
		// A conditional store that changed something, or a pause long enough for some work
		action on_work(group_state& group, u32 spu)
		{
			const bool idle = was_idle();
			m_polls = 0;

			if (!idle)
			{
				return action::none;
			}

			if (group.watcher.observe() == spu)
			{
				group.watcher.release(no_spu);
			}

			return group.sleepers.observe() ? action::wake_others : action::none;
		}

		// A conditional store that wrote back what was there
		action on_unchanged(group_state& group, u32 spu, u64 now)
		{
			if (now - std::exchange(m_last, now) > max_gap && m_polls)
			{
				const action result = on_work(group, spu);
				m_polls = 1;
				return result;
			}

			if (m_polls < polls_until_idle && ++m_polls < polls_until_idle)
			{
				return action::none;
			}

			const u32 watcher = group.watcher.observe();

			if (watcher != spu)
			{
				if (watcher != no_spu && now - group.watcher_seen.observe() <= max_silence)
				{
					return action::sleep;
				}

				if (!group.watcher.compare_and_swap_test(watcher, spu))
				{
					return action::sleep;
				}
			}

			group.watcher_seen.release(now);
			return action::none;
		}

		// Look around once more before the next sleep
		void on_sleep_end(u64 now)
		{
			m_polls = polls_until_idle - polls_after_sleep;
			m_last = now;
		}
	};
}
