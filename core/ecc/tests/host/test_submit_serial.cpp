// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>

#include "Emu/RSX/VK/submit_serial.h"

// A guest thread may read a copied picture without stopping the RSX thread only when the copy was submitted:
// one that still sits in the open command buffer would never finish, and the guest would wait for nothing.
TEST(SubmitSerial, WorkIsReadyOnlyAfterItsOwnSubmit)
{
	vk::submit_serial serial;

	const u64 first = serial.recording();
	EXPECT_FALSE(serial.is_submitted(first));

	serial.submitted();
	EXPECT_TRUE(serial.is_submitted(first));

	const u64 second = serial.recording();
	EXPECT_FALSE(serial.is_submitted(second));

	serial.submitted();
	EXPECT_TRUE(serial.is_submitted(first));
	EXPECT_TRUE(serial.is_submitted(second));
}
