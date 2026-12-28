// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

#include <algorithm>
#include <array>
#include <bit>

namespace utils
{
	// Which cores each kind of thread may use on a chip with cores of different speed
	struct arm_core_masks
	{
		u64 fast = 0;    // RSX
		u64 spu = 0;
		u64 helpers = 0; // Shader compilers and the like
	};

	// caps: the kernel's cpu_capacity of every core, 0 for one that does not exist.
	// All masks are 0 when the kernel told nothing.
	constexpr arm_core_masks get_arm_core_masks(const std::array<u32, 64>& caps, u64 process_mask)
	{
		// Anything within 25% of the fastest core counts as "fast", so a mid cluster (A715/A710) joins the
		// prime core rather than being lumped in with the A510s
		const u32 best = *std::max_element(caps.begin(), caps.end());
		const u32 threshold = best * 3 / 4;

		u64 fast = 0, slow = 0, prime = 0;
		u32 prime_capacity = 0;

		for (u32 core = 0; core < 64u; core++)
		{
			const u64 bit = u64{1} << core;

			if (!(process_mask & bit) || !caps[core])
			{
				continue;
			}

			(caps[core] >= threshold ? fast : slow) |= bit;

			if (caps[core] > prime_capacity)
			{
				prime_capacity = caps[core];
				prime = bit;
			}
		}

		if (!fast)
		{
			return {};
		}

		// The fastest core is left to RSX, the thread the frame waits for, where the SPU threads can spare it:
		// that takes four other fast cores for six of them. With three (4+3+1 chips) they stood in each other's
		// way half of the time: Spider-Man 3 on a Unisoc T820 ran at 13.3 fps so, and at 16 with all four.
		const u64 rest = fast & ~prime;

		// Only cores that exist: bits past the last one made pools sized to the helper mask too large, and where
		// every core is fast (Snapdragon 8 Elite) they were the whole mask, which the kernel rejects. There the
		// helpers share the fast cores. Contributed by k1r4ct (PR #234).
		return {fast, std::popcount(rest) >= 4 ? rest : fast, slow ? slow : fast};
	}
}
