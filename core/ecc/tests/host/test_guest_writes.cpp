// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "stdafx.h"
#include "Emu/RSX/Common/guest_writes.h"
#include "Emu/RSX/Common/texture_cache_types.h"

#include <memory>

using rsx::is_guest_memory_newer;

// The light of The Last of Us: depth copied out at 10, the SPUs write a few blocks of light over it at 12
TEST(GuestWrites, AWriteOverTheCopyMakesTheTargetOld)
{
	EXPECT_TRUE(is_guest_memory_newer(12, 10, 5));
}

TEST(GuestWrites, TheTargetIsNewestUntilThen)
{
	EXPECT_FALSE(is_guest_memory_newer(0, 10, 5)); // nobody wrote
	EXPECT_FALSE(is_guest_memory_newer(8, 10, 5)); // the write was before the copy
	EXPECT_FALSE(is_guest_memory_newer(12, 0, 5)); // never copied: guest memory has nothing of this picture
}

// The same address gets the depth of the next frame. The write of the last frame must not hide it.
TEST(GuestWrites, WhatTheGpuDrawsAfterwardsCounts)
{
	EXPECT_FALSE(is_guest_memory_newer(12, 10, 15));
}

TEST(GuestWrites, FindsTheLastWriteByAddress)
{
	const auto log = std::make_unique<rsx::guest_write_log>();
	EXPECT_EQ(log->last(0x31b20000), 0u);

	log->add(0x31b20000, 7);
	log->add(0xc2060000, 8);
	EXPECT_EQ(log->last(0x31b20000), 7u);
	EXPECT_EQ(log->last(0xc2060000), 8u);
	EXPECT_EQ(log->last(0x31b21000), 0u);

	log->add(0x31b20000, 9);
	EXPECT_EQ(log->last(0x31b20000), 9u);
}

// A page that shares the slot of another is never taken for it: the picture would be read from memory that has
// nothing of it
TEST(GuestWrites, AnotherPageInTheSameSlotIsNotMistaken)
{
	const auto log = std::make_unique<rsx::guest_write_log>();
	log->add(0x00001000, 5);

	for (u32 page = 2; page < 0x100000; page++)
	{
		ASSERT_EQ(log->last(page << 12), 0u) << page;
	}
}

// Several SPUs read the picture at once. The second one is in the queue while the first has it copied out, and is
// served after that: it must still count as a read of the CPU, or it would take the write protection away again.
TEST(GuestWrites, AReadThatHadToWaitIsStillOneOfTheCpu)
{
	using cause = rsx::invalidation_cause;
	const cause waiting(u32{cause::cause_is_read | cause::cause_is_deferred});
	EXPECT_TRUE(waiting.is_cpu_read());
	EXPECT_TRUE(waiting.undefer().is_cpu_read());
	EXPECT_FALSE(waiting.undefer().deferred_flush());
	EXPECT_FALSE(waiting.is_cpu_write());

	EXPECT_FALSE(cause(u32{cause::cause_is_read}).is_cpu_read()); // the renderer makes room for a texture

	// A write that was the first to touch the picture is noted at the copy
	const cause write(u32{cause::cause_is_write | cause::cause_is_deferred});
	EXPECT_TRUE(write.is_cpu_write());
	EXPECT_TRUE(write.undefer().is_cpu_write());
	EXPECT_FALSE(write.is_cpu_read());
	EXPECT_FALSE(cause(u32{cause::cause_is_write}).is_cpu_write());
}
