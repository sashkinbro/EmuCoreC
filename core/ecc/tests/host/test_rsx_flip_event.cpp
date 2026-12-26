// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/RSX/Core/RSXFlipEvent.h"

// Spider-Man 3 stopped for good in its movies when the flip event overtook the commands behind the flip

TEST(RSXFlipEvent, WaitsForTheCommandsBehindTheFlip)
{
	rsx::flip_event_t event;
	event.post(1, 7, 2);

	for (u32 i = 0; i < rsx::flip_event_t::max_packets; i++)
	{
		EXPECT_FALSE(event.on_packet()) << i;
	}

	EXPECT_TRUE(event.on_packet());
	EXPECT_EQ(event.context_id, 7u);
	EXPECT_EQ(event.buffer, 2u);
}

TEST(RSXFlipEvent, AJumpEndsTheWait)
{
	rsx::flip_event_t event;
	event.post(1, 0, 0);
	EXPECT_FALSE(event.on_packet());

	event.jumped = true;
	EXPECT_TRUE(event.on_packet());
}

TEST(RSXFlipEvent, NeverOvertakesALabel)
{
	rsx::flip_event_t event;
	event.post(1, 0, 0);
	event.jumped = true;

	EXPECT_TRUE(event.on_packet());
	EXPECT_FALSE(event.can_send(true));
	EXPECT_TRUE(event.pending()) << "the event must not be lost while the label waits";
	EXPECT_TRUE(event.can_send(false));
}

TEST(RSXFlipEvent, NothingToSendWithoutAFlip)
{
	rsx::flip_event_t event;
	event.jumped = true;

	EXPECT_FALSE(event.on_packet());
	EXPECT_FALSE(event.can_send(false));
}

TEST(RSXFlipEvent, ANewFlipStartsOver)
{
	rsx::flip_event_t event;
	event.post(1, 0, 0);
	event.jumped = true;
	event.post(1, 0, 1);

	EXPECT_FALSE(event.on_packet());
}
