// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <util/types.hpp>

namespace rsx
{
	// Main memory inside a tile region is laid out in tiles for everything the RSX reads there, the
	// texture units included. What a shader samples from such memory has to be put in rows first,
	// just as the source of a blit.
	//
	// The Last of Us: the SPUs light the picture in tiles of 16x16 and write them over the copy of
	// the depth buffer, in the tiled layout they read it in. Taken as rows, a shader found depth where
	// the light was to be, with an exponent of 2^116, and left a white square on the screen.
	struct tiled_texture_source
	{
		u32 tile_pitch = 0; // 0: not in a tile region
		u32 pitch = 0;
		u32 width = 0;
		u32 block_bytes = 0;
		u32 depth = 1;
		u32 mipmaps = 1;
		bool flat = true; // neither a cube nor a volume
		bool swizzled = false;
	};

	constexpr bool is_sampled_in_tiles(const tiled_texture_source& src)
	{
		if (!src.tile_pitch || src.pitch != src.tile_pitch)
		{
			// With another pitch it is not the picture the region was made for
			return false;
		}

		// The decoder takes one flat picture of 16 or 32 bit texels
		return src.flat && !src.swizzled && src.depth <= 1 && src.mipmaps <= 1 &&
			(src.block_bytes == 2 || src.block_bytes == 4) && src.width * src.block_bytes <= src.tile_pitch;
	}

	// Tiles are 64 rows high and the rows of one lie all over it. So the last rows of a picture reach past
	// its size: of rows 704 to 719 three quarters are behind the end of 1280x720. Returns by how many bytes.
	//
	// The Last of Us: an SPU that began with the bottom of the picture read these before anything had them
	// copied out, and a strip of pink noise came out there.
	constexpr u32 tiled_tail(u32 offset_in_region, u32 length, u32 tile_pitch, u32 region_size)
	{
		const u64 end = u64{offset_in_region} + length;
		if (!tile_pitch || end >= region_size)
		{
			return 0;
		}

		const u64 block = u64{tile_pitch} * 64;
		const u64 aligned = (end + block - 1) / block * block;
		return static_cast<u32>((aligned < region_size ? aligned : region_size) - end);
	}
}
