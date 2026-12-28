// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/RSX/VK/vkutils/mobile_memory_budget.hpp"

namespace
{
	constexpr std::uint64_t KB = 1ull << 10;
	constexpr std::uint64_t MB = 1ull << 20;

	vk::mobile_memory_budget budget_for(std::uint64_t total)
	{
		return {vk::mobile_memory_budget::limit_for_device(2048 * MB, total), vk::mobile_memory_budget::system_reserve(total)};
	}
}

// Grand Theft Auto V on a tablet with 7.5 GiB: the RSX thread ended here
TEST(MobileMemoryBudget, ASmallRequestMayUseHalfOfTheReserve)
{
	auto budget = budget_for(7762656 * KB);
	const auto available = 945044 * KB;
	ASSERT_LT(available, budget.reserve());

	EXPECT_FALSE(budget.try_reserve(256 * MB, available));
	EXPECT_FALSE(budget.try_reserve(64 * MB, available));
	EXPECT_TRUE(budget.try_reserve(32 * MB, available));
	EXPECT_TRUE(budget.try_reserve(576 * KB, available));
}

TEST(MobileMemoryBudget, NothingGoesBelowHalfOfTheReserve)
{
	auto budget = budget_for(7762656 * KB);
	const auto half = budget.reserve() / 2;

	EXPECT_FALSE(budget.try_reserve(576 * KB, half));
	EXPECT_FALSE(budget.try_reserve(32 * MB, half + 31 * MB));
	EXPECT_TRUE(budget.try_reserve(32 * MB, half + 32 * MB));
	EXPECT_EQ(budget.used(), 32 * MB);
}

TEST(MobileMemoryBudget, UsingTheReserveIsFullPressure)
{
	auto budget = budget_for(7762656 * KB);
	ASSERT_TRUE(budget.try_reserve(256 * MB, 4096 * MB));

	EXPECT_LT(budget.pressure(4096 * MB), 50.f);
	EXPECT_FLOAT_EQ(budget.pressure(budget.reserve()), 100.f);
}

TEST(MobileMemoryBudget, TheLimitHoldsForEverySize)
{
	auto budget = budget_for(7762656 * KB);
	ASSERT_TRUE(budget.try_reserve(budget.limit() - 1 * MB, 1ull << 40));

	EXPECT_FALSE(budget.try_reserve(2 * MB, 1ull << 40));
	EXPECT_TRUE(budget.try_reserve(1 * MB, 1ull << 40));
}
