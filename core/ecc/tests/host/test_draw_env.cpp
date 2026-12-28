// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/RSX/VK/draw_env.h"

using vk::draw_env::entries_per_draw;

// An offset the device cannot bind gives the shader the constants of another draw. Mali takes steps of 16 bytes,
// Adreno of 64, and Vulkan allows up to 256.
TEST(DrawEnv, EveryDrawStartsAtAnOffsetTheDeviceCanBind)
{
	for (const u32 entry_size : {16u, 32u, 96u, 168u, 768u})
	{
		for (const u64 alignment : {1, 4, 16, 64, 256})
		{
			for (u32 count = 1; count < 600; count++)
			{
				const u32 taken = entries_per_draw(entry_size, count, alignment);
				ASSERT_GE(taken, count);
				ASSERT_EQ(u64{taken} * entry_size % alignment, 0u) << entry_size << " x " << count << " by " << alignment;
			}
		}
	}
}

TEST(DrawEnv, NothingIsWastedWhereTheStepIsSmall)
{
	EXPECT_EQ(entries_per_draw(16, 7, 16), 7u);
	EXPECT_EQ(entries_per_draw(96, 1, 16), 1u);
	EXPECT_EQ(entries_per_draw(96, 1, 64), 2u);
}
