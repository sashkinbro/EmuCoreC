// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>

#include "Emu/Cell/SPUKeepStep.h"

using namespace spu_step;

namespace
{
	struct fake_group
	{
		u64 time = 1'000'000;
		std::array<u64, 8> last{};
		std::array<u64, 8> core_back{}; // has no core until then
		std::array<u64, 8> transfer_end{}; // is in the middle of a transfer until then
		u32 asked = 0;
		bool speaks_when_back = true;

		u64 now() const { return time; }
		u64 seen(u32 i) const { return last[i]; }

		bool in_transfer(u32 i) const { return time < transfer_end[i]; }

		bool has_no_core(u32 i)
		{
			asked++;
			time += 5;
			return time < core_back[i];
		}

		void pause()
		{
			time += 50;

			for (u32 i = 0; i < 8; i++)
			{
				if (speaks_when_back && core_back[i] && time >= core_back[i])
				{
					last[i] = time;
				}
			}
		}
	};
}

TEST(SpuKeepStep, WaitsForTheOneWithoutACore)
{
	fake_group group;
	watcher spu;
	group.last = {group.time, group.time - 20, group.time - 500};
	group.core_back[2] = group.time + 8'000;

	const u64 waited = spu.wait_for_others(group, 0, 3);
	EXPECT_GE(group.time, group.core_back[2]);
	EXPECT_LT(waited, 8'200u);
}

// The Last of Us: it had asked for a tile that only the GPU had, and slept until the graphics thread brought it
TEST(SpuKeepStep, WaitsForTheOneStuckInATransfer)
{
	fake_group group;
	watcher spu;
	group.last = {group.time, group.time - 20, group.time - 500};
	group.transfer_end[2] = group.time + 4'000;

	const u64 waited = spu.wait_for_others(group, 0, 3);
	EXPECT_GE(group.time, group.transfer_end[2]);
	EXPECT_LT(waited, 4'200u);
}

// A transfer takes a few microseconds, so one that has just begun is no reason to stop
TEST(SpuKeepStep, ATransferThatHasJustBegunIsNotWaitedFor)
{
	fake_group group;
	watcher spu;
	group.last[1] = group.time - min_silence / 2;
	group.transfer_end[1] = group.time + 10;

	EXPECT_EQ(spu.wait_for_others(group, 0, 3), 0u);
}

TEST(SpuKeepStep, NobodyIsAskedWhileAllAreAtWork)
{
	fake_group group;
	watcher spu;
	group.last.fill(group.time - min_silence / 2);

	EXPECT_EQ(spu.wait_for_others(group, 0, 6), 0u);
	EXPECT_EQ(group.asked, 0u);
}

TEST(SpuKeepStep, OneThatComputesOrSleepsHoldsNobodyUp)
{
	fake_group group;
	watcher spu;
	group.last[1] = group.time - 1'000; // silent, but it has a core or waits by itself

	EXPECT_LT(spu.wait_for_others(group, 0, 6), 20u);
	EXPECT_EQ(group.asked, 1u);

	// And is not asked about at every transfer
	spu.wait_for_others(group, 0, 6);
	EXPECT_EQ(group.asked, 1u);
	group.time += ask_again;
	spu.wait_for_others(group, 0, 6);
	EXPECT_EQ(group.asked, 2u);
}

TEST(SpuKeepStep, NotForThreadsThatAreGoneOrLongIdle)
{
	fake_group group;
	watcher spu;
	group.core_back.fill(~u64{0});
	group.last[1] = 0;
	group.last[2] = group.time - max_silence - 1;

	EXPECT_EQ(spu.wait_for_others(group, 0, 6), 0u);
	EXPECT_EQ(group.asked, 0u);
}

TEST(SpuKeepStep, TheWaitHasALimit)
{
	fake_group group;
	watcher spu;
	group.speaks_when_back = false;

	for (u32 i = 1; i < 6; i++)
	{
		group.last[i] = group.time - 500;
		group.core_back[i] = ~u64{0};
	}

	EXPECT_LT(spu.wait_for_others(group, 0, 6), max_wait + 200);
}
