// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>

#include "Emu/Cell/SPUIdlePoll.h"

using namespace spu_idle;

namespace
{
	// Asks every microsecond until the answer is not "none", at most so many times
	action ask(poll_state& spu, group_state& group, u32 id, u64& now, u32 times)
	{
		action result = action::none;

		for (u32 i = 0; i < times && result == action::none; i++)
		{
			result = spu.on_unchanged(group, id, ++now);
		}

		return result;
	}
}

TEST(SpuIdlePoll, OneKeepsAskingAndTheOthersSleep)
{
	group_state group;
	poll_state a, b;
	u64 now = 1000;

	EXPECT_EQ(ask(a, group, 0, now, 10000), action::none);

	for (u32 i = 1; i < polls_until_idle; i++)
	{
		EXPECT_EQ(ask(a, group, 0, now, 1), action::none);
		EXPECT_EQ(ask(b, group, 1, now, 1), action::none);
	}

	EXPECT_EQ(ask(a, group, 0, now, 1), action::none);
	EXPECT_EQ(ask(b, group, 1, now, 1), action::sleep);
}

TEST(SpuIdlePoll, FoundWorkWakesTheOthers)
{
	group_state group;
	poll_state a;
	u64 now = 1000;

	ask(a, group, 0, now, 1000);
	group.sleepers++;

	EXPECT_EQ(a.on_work(group, 0), action::wake_others);
	EXPECT_EQ(group.watcher.load(), no_spu);

	// Work after work wakes nobody again
	EXPECT_EQ(a.on_work(group, 0), action::none);
}

// The compiled code can finish a store without telling, then only the time shows that there was work
TEST(SpuIdlePoll, APauseCountsAsWork)
{
	group_state group;
	poll_state a;
	u64 now = 1000;

	ask(a, group, 0, now, 1000);
	group.sleepers++;
	now += max_gap;

	EXPECT_EQ(a.on_unchanged(group, 0, ++now), action::wake_others);
}

TEST(SpuIdlePoll, AWorkingSpuNeverSleeps)
{
	group_state group;
	poll_state a, b;
	u64 now = 1000;
	ask(a, group, 0, now, 1000);

	for (u32 job = 0; job < 100; job++)
	{
		EXPECT_EQ(ask(b, group, 1, now, polls_until_idle - 1), action::none);
		EXPECT_NE(b.on_work(group, 1), action::sleep);
	}
}

TEST(SpuIdlePoll, ASilentWatcherIsReplaced)
{
	group_state group;
	poll_state a, b;
	u64 now = 1000;
	ask(a, group, 0, now, 1000);

	now += max_silence;
	EXPECT_EQ(ask(b, group, 1, now, 1000), action::none);
	EXPECT_EQ(group.watcher.load(), 1u);
}

TEST(SpuIdlePoll, ASleeperLooksAroundBeforeTheNextSleep)
{
	group_state group;
	poll_state a, b;
	u64 now = 1000;
	ask(a, group, 0, now, 1000);
	ASSERT_EQ(ask(b, group, 1, now, 1000), action::sleep);

	b.on_sleep_end(now);
	EXPECT_EQ(ask(b, group, 1, now, polls_after_sleep - 1), action::none);
	EXPECT_EQ(ask(b, group, 1, now, 1), action::sleep);
}
