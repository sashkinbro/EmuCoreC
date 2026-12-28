// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Utilities/arm_core_masks.h"

#include <initializer_list>

namespace
{
	std::array<u32, 64> cores(std::initializer_list<u32> list)
	{
		std::array<u32, 64> caps{};
		std::copy(list.begin(), list.end(), caps.begin());
		return caps;
	}
}

// Unisoc T820 (RG556). Six SPU threads on cores 4-6 only waited for a core half of the time.
TEST(ArmCoreMasks, FourFastCoresAreAllForTheSpus)
{
	const auto m = utils::get_arm_core_masks(cores({336, 336, 336, 336, 869, 869, 869, 1024}), ~0ull);
	EXPECT_EQ(m.spu, 0xf0u);
	EXPECT_EQ(m.fast, 0xf0u);
	EXPECT_EQ(m.helpers, 0x0fu);
}

// Snapdragon 8 Gen 2: four fast cores stay for the SPUs when the prime core is left to RSX
TEST(ArmCoreMasks, FiveFastCoresLeaveThePrimeOneToRsx)
{
	const auto m = utils::get_arm_core_masks(cores({325, 325, 325, 800, 800, 800, 800, 1024}), ~0ull);
	EXPECT_EQ(m.spu, 0x78u);
	EXPECT_EQ(m.fast, 0xf8u);
	EXPECT_EQ(m.helpers, 0x07u);
}

// Snapdragon 8 Elite: no slow cores, the helpers get cores that exist
TEST(ArmCoreMasks, HelpersShareTheFastCoresWhereThereAreNoOthers)
{
	const auto m = utils::get_arm_core_masks(cores({792, 792, 792, 792, 792, 792, 1024, 1024}), ~0ull);
	EXPECT_EQ(m.spu, 0xbfu);
	EXPECT_EQ(m.fast, 0xffu);
	EXPECT_EQ(m.helpers, 0xffu);
}

TEST(ArmCoreMasks, NothingIsDecidedWithoutCapacities)
{
	EXPECT_EQ(utils::get_arm_core_masks(cores({}), ~0ull).fast, 0u);
}

TEST(ArmCoreMasks, OnlyCoresTheProcessMayUse)
{
	const auto m = utils::get_arm_core_masks(cores({336, 336, 336, 336, 869, 869, 869, 1024}), 0x7f);
	EXPECT_EQ(m.spu, 0x70u);
	EXPECT_EQ(m.helpers, 0x0fu);
}
