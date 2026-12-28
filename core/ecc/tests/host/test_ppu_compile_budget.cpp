// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/Cell/PPUCompileBudget.h"

namespace
{
	constexpr u64 MB = 1ull << 20;

	// Modules of one size that end up compiling at the same time, up to a limit
	u32 modules_at_once(u64 available, u64 bytes, u32 workers)
	{
		if (ppu_compile_budget::must_go_alone(available))
		{
			return 1;
		}

		u64 promised = 0;
		u32 count = 0;

		while (count < workers && ppu_compile_budget::may_start(available, promised, bytes))
		{
			promised += bytes;
			count++;
		}

		return count;
	}
}

// Grand Theft Auto V on a tablet with 7.5 GiB, 2 GiB of it available: one core out of six was at work
TEST(PpuCompileBudget, TwoGigabytesAreEnoughForSeveralModules)
{
	EXPECT_GE(modules_at_once(2000 * MB, 250 * MB, 6), 4u);
	EXPECT_GE(modules_at_once(1960 * MB, 250 * MB, 6), 4u);
}

TEST(PpuCompileBudget, TheQueueNarrowsGraduallyAsMemoryRunsOut)
{
	u32 last = 8;

	for (u64 available = 6000; available >= 800; available -= 50)
	{
		const u32 now = modules_at_once(available * MB, 250 * MB, 8);
		EXPECT_LE(now, last) << available;
		EXPECT_GE(now + 1, last) << available << ": more than one worker lost in a step";
		EXPECT_GE(now, 1u);
		last = now;
	}

	EXPECT_EQ(last, 1u);
}

TEST(PpuCompileBudget, TheSystemKeepsItsReserve)
{
	for (u64 available = 1300; available <= 6000; available += 100)
	{
		if (const u32 count = modules_at_once(available * MB, 250 * MB, 64); count > 1)
		{
			EXPECT_GT(available - count * 250, 768u);
		}
	}
}

// A module larger than the whole budget still gets its turn, alone
TEST(PpuCompileBudget, AHugeModuleIsNeverStuck)
{
	EXPECT_TRUE(ppu_compile_budget::may_start(900 * MB, 0, 4000 * MB));
	EXPECT_FALSE(ppu_compile_budget::may_start(3000 * MB, 100 * MB, 4000 * MB));
}

TEST(PpuCompileBudget, NoReadingNoBrake)
{
	EXPECT_FALSE(ppu_compile_budget::must_go_alone(0));
	EXPECT_FALSE(ppu_compile_budget::must_wait(0));
}
