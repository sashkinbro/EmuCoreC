// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/RSX/Core/RSXDisplay.h"

// While a flip waited for the vertical blank, every try found the queue empty and ended the frame once more:
// about 500 times a frame in Spider-Man 3
TEST(RSXDisplayQueue, APostponedFrameIsFoundAgain)
{
	rsx::display_flip_info_t queue{};
	queue.push(1);

	for (int tries = 0; tries < 500; tries++)
	{
		ASSERT_TRUE(queue.pop(1)) << tries;
		queue.postpone();
	}

	EXPECT_TRUE(queue.pop(1));
	EXPECT_FALSE(queue.pop(1));
}

TEST(RSXDisplayQueue, APostponedFrameStaysAheadOfLaterOnes)
{
	rsx::display_flip_info_t queue{};
	queue.push(0);
	ASSERT_TRUE(queue.pop(0));
	queue.push(1);
	queue.postpone();

	EXPECT_TRUE(queue.pop(0));
	EXPECT_TRUE(queue.pop(1));
}
