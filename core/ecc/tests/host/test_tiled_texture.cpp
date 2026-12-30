// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "stdafx.h"
#include "Emu/RSX/Common/tiled_texture.h"
#include "Emu/RSX/Common/tiled_dma_copy.hpp"

#include <vector>

using rsx::is_sampled_in_tiles;
using rsx::tiled_texture_source;

namespace
{
	// The light buffer of The Last of Us: 1280x720, 32 bit, at 0x120000 of main memory
	constexpr tiled_texture_source light{.tile_pitch = 0x1400, .pitch = 0x1400, .width = 1280, .block_bytes = 4};
}

TEST(TiledTexture, ThePictureOfATileRegionIsReadInTiles)
{
	EXPECT_TRUE(is_sampled_in_tiles(light));

	auto half = light;
	half.block_bytes = 2;
	EXPECT_TRUE(is_sampled_in_tiles(half));
}

TEST(TiledTexture, OrdinaryMemoryIsLeftAlone)
{
	auto src = light;
	src.tile_pitch = 0;
	EXPECT_FALSE(is_sampled_in_tiles(src));
}

TEST(TiledTexture, WhatTheDecoderCannotTakeIsLeftAlone)
{
	const auto with = [](auto change) { auto src = light; change(src); return is_sampled_in_tiles(src); };

	EXPECT_FALSE(with([](auto& s) { s.pitch = 0x500; s.width = 320; }));
	EXPECT_FALSE(with([](auto& s) { s.mipmaps = 4; }));
	EXPECT_FALSE(with([](auto& s) { s.swizzled = true; }));
	EXPECT_FALSE(with([](auto& s) { s.flat = false; }));
	EXPECT_FALSE(with([](auto& s) { s.depth = 2; }));
	EXPECT_FALSE(with([](auto& s) { s.block_bytes = 8; }));
	EXPECT_FALSE(with([](auto& s) { s.block_bytes = 16; }));
	EXPECT_FALSE(with([](auto& s) { s.width = 1281; }));
}

// 1280x720 ends at 0x384000, its last rows at 0x3bcffc
TEST(TiledTexture, TheLastRowsReachPastTheSize)
{
	constexpr u32 pitch = 0x1400, region = pitch * 1024, length = pitch * 720;
	EXPECT_EQ(length + rsx::tiled_tail(0, length, pitch, region), pitch * 768);

	std::vector<u32> picture(1280 * 720), memory(region / 4);
	for (u32 i = 1280 * 704; i < 1280 * 720; i++)
	{
		picture[i] = 1;
	}

	rsx::tile_texel_data32(memory.data(), picture.data(), 0x31b20000, 0, region, 0, pitch, 1280, 720);

	u32 inside = 0, behind = 0, lost = 0;
	for (u32 i = 0; i < region / 4; i++)
	{
		if (memory[i])
		{
			(i * 4 < length ? inside : i * 4 < length + rsx::tiled_tail(0, length, pitch, region) ? behind : lost)++;
		}
	}

	EXPECT_EQ(behind, 1280u * 16 * 3 / 4);
	EXPECT_EQ(inside, 1280u * 16 / 4);
	EXPECT_EQ(lost, 0u);
}

TEST(TiledTexture, NoTailWhereThereIsNone)
{
	constexpr u32 pitch = 0x1400;
	EXPECT_EQ(rsx::tiled_tail(0, pitch * 768, pitch, pitch * 1024), 0u); // whole tiles
	EXPECT_EQ(rsx::tiled_tail(0, pitch * 720, 0, 0), 0u); // no region
	EXPECT_EQ(rsx::tiled_tail(0, pitch * 720, pitch, pitch * 730), pitch * 10); // not past the region
	EXPECT_EQ(rsx::tiled_tail(0, pitch * 720, pitch, pitch * 700), 0u);
	EXPECT_EQ(rsx::tiled_tail(pitch * 64, pitch * 20, pitch, pitch * 1024), pitch * 44); // counted from the region
	EXPECT_EQ(rsx::tiled_tail(0xfff00000, 0x000fffff, 0x100, 0xffffffff), 0u);
}

// Recorded in the game: the SPUs wrote 128 bytes at 0x31c2f400 while they lit the tile at (288, 240).
// Read as rows these bytes are the start of row 217, a place no light was asked for.
TEST(TiledTexture, TheLightOfTheSpusLandsInItsTile)
{
	constexpr u32 region = 0x31b20000, pitch = 0x1400, width = 1280, height = 768;
	constexpr u32 size = pitch * height, written = 0x31c2f400 - region;

	std::vector<u32> memory(size / 4), picture(size / 4);
	for (u32 i = 0; i < 32; i++)
	{
		memory[written / 4 + i] = i + 1;
	}

	rsx::detile_texel_data32(picture.data(), memory.data(), region, 0, size, 0, pitch, width, height);

	u32 found = 0;
	for (u32 y = 0; y < height; y++)
	{
		for (u32 x = 0; x < width; x++)
		{
			if (picture[y * width + x])
			{
				found++;
				EXPECT_GE(x, 288u);
				EXPECT_LT(x, 320u);
				EXPECT_GE(y, 240u);
				EXPECT_LT(y, 256u);
			}
		}
	}

	EXPECT_EQ(found, 32u);
}
