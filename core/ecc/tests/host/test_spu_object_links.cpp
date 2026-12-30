// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "stdafx.h"
#include "Emu/Cell/SPUObjectLinks.h"

TEST(SpuObjectLinks, TheNextStartKnowsWhatThisOneWrote)
{
	spu_object_links first;
	std::string file = first.add("spu_read_channel", 0x12ab0);
	file += first.add("vm_pages", 0x4567000);
	EXPECT_TRUE(first.add("vm_pages", 0x4567000).empty()); // each name once

	spu_object_links next;
	next.load(file);
	u64 offset = 0;
	EXPECT_TRUE(next.find("spu_read_channel", offset));
	EXPECT_EQ(offset, 0x12ab0u);
	EXPECT_TRUE(next.find("vm_pages", offset));
	EXPECT_EQ(offset, 0x4567000u);
	EXPECT_FALSE(next.find("spu_syscall", offset));
}

// To call the wrong function is far worse than to compile once more
TEST(SpuObjectLinks, ANameWithTwoAddressesIsNotUsed)
{
	spu_object_links links;
	std::string file = links.add("spu_exec", 0x100);
	file += links.add("spu_exec", 0x200);
	u64 offset = 0;
	EXPECT_FALSE(links.find("spu_exec", offset));
	EXPECT_TRUE(links.add("spu_exec", 0x100).empty());

	spu_object_links next;
	next.load(file);
	EXPECT_FALSE(next.find("spu_exec", offset));
}

TEST(SpuObjectLinks, ADamagedFileGivesNothingWrong)
{
	spu_object_links links;
	links.load("100 good\nzz bad\n200\n 300 bad\n40x worse\n12 cut_o");
	u64 offset = 0;
	EXPECT_TRUE(links.find("good", offset));
	EXPECT_EQ(offset, 0x100u);

	for (const char* name : {"bad", "worse", "cut_o", ""})
	{
		EXPECT_FALSE(links.find(name, offset)) << name;
	}
}
