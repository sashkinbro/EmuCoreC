// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "util/atomic.hpp"

#include <array>

// The SPUs of the console never stop in the middle of their work, and games count on it. The blur of The Last of Us
// writes its picture over the one it reads, two rows of tiles behind: six SPUs that take a tile each 90 us cannot
// catch up with one another by twenty tiles. Here the system takes the core of an SPU thread away for 2 to 16 ms,
// also while other cores are idle. The others go on, write over what that thread still has to read, and its two tiles
// come out white: the flashing blocks.
//
// So before an SPU writes a list to memory, it looks at the others of its group, and waits for one that wants to run
// but has no core. An SPU that waits by itself, or that computes for long, holds nobody up.
//
// Nor does the console stop an SPU in the middle of a transfer. Here one that touches a picture the graphics thread
// still has only on the GPU waits right there until it is copied, for milliseconds, and the system calls that asleep.
// So a transfer that has begun long ago and is not over counts as well.
//
// Times are in microseconds, of any clock that all threads share.
namespace spu_step
{
	// Silent for less: it is at work. For more than max_silence: it had nothing to do with this work.
	constexpr u64 min_silence = 50;
	constexpr u64 max_silence = 100'000;

	// To ask the system about a thread costs a few microseconds, so not again for so long. Five SPUs of the game are
	// through the twenty tiles in 400 us, so a pause has to be found well before that.
	constexpr u64 ask_again = 50;

	// Never wait for longer. The longest pause in a trace of the game was 28 ms.
	constexpr u64 max_wait = 30'000;

	// One for each SPU
	struct pulse
	{
		// When it last started a list transfer, 0 before the first
		atomic_t<u64> seen{0};

		// The thread, for the system
		atomic_t<u32> tid{0};

		// Between the start and the end of a list transfer
		atomic_t<bool> in_transfer{false};
	};

	class watcher
	{
		std::array<u64, 8> m_next_ask{};

	public:
		// Host: u64 now(), u64 seen(i), bool in_transfer(i), bool has_no_core(i), void pause()
		// Returns for how long it waited
		template <typename Host>
		u64 wait_for_others(Host& host, u32 self, u32 count)
		{
			const u64 start = host.now();
			u64 now = start;

			for (u32 i = 0; i < count && i < m_next_ask.size(); i++)
			{
				if (i == self)
				{
					continue;
				}

				const u64 seen = host.seen(i);

				if (!seen || seen + min_silence > now || seen + max_silence < now || m_next_ask[i] > now)
				{
					continue;
				}

				while (host.in_transfer(i) || host.has_no_core(i))
				{
					host.pause();
					now = host.now();

					if (host.seen(i) != seen || now - start >= max_wait)
					{
						break;
					}
				}

				now = host.now();
				m_next_ask[i] = now + ask_again;

				if (now - start >= max_wait)
				{
					break;
				}
			}

			return now - start;
		}
	};
}
