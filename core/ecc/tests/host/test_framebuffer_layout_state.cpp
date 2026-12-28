// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "stdafx.h"
#include "Emu/RSX/Core/RSXFrameBuffer.h"

#include <cstring>
#include <vector>

namespace
{
	struct reader
	{
		std::vector<u8> data;
		usz pos = 0;

		bool raw_serialize(void* to, usz size)
		{
			EXPECT_LE(pos + size, data.size());
			std::memcpy(to, data.data() + pos, size);
			pos += size;
			return true;
		}
	};

	rsx::framebuffer_layout make_layout()
	{
		rsx::framebuffer_layout layout{};
		layout.width = 1280;
		layout.height = 720;
		layout.color_write_enabled = { true, false, true, false };
		layout.color_memory_owner = { 3, 2, 1, 0 };
		layout.zeta_address = 0xc2060000;
		layout.actual_zeta_pitch = 0x1400;
		layout.aa_factors[1] = 2;
		layout.ignore_change = true;
		return layout;
	}
}

TEST(FramebufferLayoutState, ReadsWhatItWrote)
{
	const auto saved = make_layout();
	const auto* bytes = reinterpret_cast<const u8*>(&saved);
	reader ar{{bytes, bytes + sizeof(saved)}};

	rsx::framebuffer_layout loaded{};
	rsx::serialize_framebuffer_layout(ar, loaded, true);
	EXPECT_EQ(ar.pos, ar.data.size());
	EXPECT_EQ(std::memcmp(&loaded, &saved, sizeof(saved)), 0);
}

// A quick save made before the update has four bytes less, in the middle
TEST(FramebufferLayoutState, ReadsAnOlderState)
{
	const auto saved = make_layout();
	const auto* bytes = reinterpret_cast<const u8*>(&saved);
	reader ar{{bytes, bytes + sizeof(saved)}};
	const auto owners = ar.data.begin() + offsetof(rsx::framebuffer_layout, color_memory_owner);
	ar.data.erase(owners, owners + 4);

	rsx::framebuffer_layout loaded{};
	rsx::serialize_framebuffer_layout(ar, loaded, false);
	EXPECT_EQ(ar.pos, ar.data.size());
	EXPECT_EQ(loaded.color_memory_owner, (std::array<u8, 4>{ 0, 1, 2, 3 }));
	EXPECT_EQ(loaded.width, 1280);
	EXPECT_EQ(loaded.color_write_enabled, saved.color_write_enabled);
	EXPECT_EQ(loaded.zeta_address, 0xc2060000u);
	EXPECT_EQ(loaded.actual_zeta_pitch, 0x1400u);
	EXPECT_EQ(loaded.aa_factors[1], 2u);
	EXPECT_TRUE(loaded.ignore_change);
}
