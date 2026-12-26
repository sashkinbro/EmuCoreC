// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <bit>
#include <cstdint>
#include <cstring>

// Conversion between Z-order (what the PS3 calls swizzled) and linear 2D images, a tile of 8x8 texels (4x4 for
// 32-bit ones) at a time. A tile is contiguous in Z-order, so it takes whole vector loads and a few shuffles
// (uzp/trn/zip on ARM64) instead of one load, one store and an address step per texel. The byte order can be
// changed on the way.
namespace rsx::swizzle_tiles
{
	using u8x16 = std::uint8_t __attribute__((vector_size(16)));
	using u16x8 = std::uint16_t __attribute__((vector_size(16)));
	using u32x4 = std::uint32_t __attribute__((vector_size(16)));
	using u64x2 = std::uint64_t __attribute__((vector_size(16)));

	template <typename V>
	inline V load(const std::uint8_t* p)
	{
		V v;
		std::memcpy(&v, p, 16);
		return v;
	}

	template <typename V>
	inline void store(std::uint8_t* p, V v)
	{
		std::memcpy(p, &v, 16);
	}

	template <int Lane>
	inline void store_half(std::uint8_t* p, u64x2 v)
	{
		const std::uint64_t half = v[Lane];
		std::memcpy(p, &half, 8);
	}

	inline u64x2 load_halves(const std::uint8_t* lo, const std::uint8_t* hi)
	{
		std::uint64_t a, b;
		std::memcpy(&a, lo, 8);
		std::memcpy(&b, hi, 8);
		return u64x2{ a, b };
	}

	// Reverse the bytes of every Swap-byte unit
	template <std::uint32_t Swap, typename V>
	inline V swap_bytes(V v)
	{
		const auto b = std::bit_cast<u8x16>(v);
		if constexpr (Swap == 2)
			return std::bit_cast<V>(__builtin_shufflevector(b, b, 1, 0, 3, 2, 5, 4, 7, 6, 9, 8, 11, 10, 13, 12, 15, 14));
		else if constexpr (Swap == 4)
			return std::bit_cast<V>(__builtin_shufflevector(b, b, 3, 2, 1, 0, 7, 6, 5, 4, 11, 10, 9, 8, 15, 14, 13, 12));
		else
			return v;
	}

	inline u64x2 low_halves(u64x2 a, u64x2 b) { return __builtin_shufflevector(a, b, 0, 2); }
	inline u64x2 high_halves(u64x2 a, u64x2 b) { return __builtin_shufflevector(a, b, 1, 3); }

	// One tile. z: its texels in Z-order. l: its first texel in the linear image.
	template <std::uint32_t Size, bool ToLinear, std::uint32_t Swap, typename Z, typename L>
	inline void convert_tile(Z* z, L* l, std::size_t pitch)
	{
		if constexpr (Size == 4)
		{
			// 4x4: two rows out of every two vectors
			for (int half = 0; half < 2; ++half, z += 32, l += pitch * 2)
			{
				if constexpr (ToLinear)
				{
					const auto a = swap_bytes<Swap>(load<u64x2>(z)), b = swap_bytes<Swap>(load<u64x2>(z + 16));
					store(l, low_halves(a, b));
					store(l + pitch, high_halves(a, b));
				}
				else
				{
					const auto a = swap_bytes<Swap>(load<u64x2>(l)), b = swap_bytes<Swap>(load<u64x2>(l + pitch));
					store(z, low_halves(a, b));
					store(z + 16, high_halves(a, b));
				}
			}
		}
		else if constexpr (Size == 2)
		{
			// 8x8: four rows out of every four vectors, which hold two 4x4 blocks standing side by side
			for (int half = 0; half < 2; ++half, z += 64, l += pitch * 4)
			{
				if constexpr (ToLinear)
				{
					const auto a = swap_bytes<Swap>(load<u32x4>(z)), b = swap_bytes<Swap>(load<u32x4>(z + 16));
					const auto c = swap_bytes<Swap>(load<u32x4>(z + 32)), d = swap_bytes<Swap>(load<u32x4>(z + 48));
					const auto ab02 = std::bit_cast<u64x2>(__builtin_shufflevector(a, b, 0, 2, 4, 6)), ab13 = std::bit_cast<u64x2>(__builtin_shufflevector(a, b, 1, 3, 5, 7));
					const auto cd02 = std::bit_cast<u64x2>(__builtin_shufflevector(c, d, 0, 2, 4, 6)), cd13 = std::bit_cast<u64x2>(__builtin_shufflevector(c, d, 1, 3, 5, 7));
					store(l, low_halves(ab02, cd02));
					store(l + pitch, low_halves(ab13, cd13));
					store(l + pitch * 2, high_halves(ab02, cd02));
					store(l + pitch * 3, high_halves(ab13, cd13));
				}
				else
				{
					const auto r0 = swap_bytes<Swap>(load<u64x2>(l)), r1 = swap_bytes<Swap>(load<u64x2>(l + pitch));
					const auto r2 = swap_bytes<Swap>(load<u64x2>(l + pitch * 2)), r3 = swap_bytes<Swap>(load<u64x2>(l + pitch * 3));
					const auto ab02 = std::bit_cast<u32x4>(low_halves(r0, r2)), ab13 = std::bit_cast<u32x4>(low_halves(r1, r3));
					const auto cd02 = std::bit_cast<u32x4>(high_halves(r0, r2)), cd13 = std::bit_cast<u32x4>(high_halves(r1, r3));
					store(z, __builtin_shufflevector(ab02, ab13, 0, 4, 1, 5));
					store(z + 16, __builtin_shufflevector(ab02, ab13, 2, 6, 3, 7));
					store(z + 32, __builtin_shufflevector(cd02, cd13, 0, 4, 1, 5));
					store(z + 48, __builtin_shufflevector(cd02, cd13, 2, 6, 3, 7));
				}
			}
		}
		else
		{
			// 8x8: every vector is a 4x4 block, and two of them standing side by side make four half rows.
			// The order of pairs within a block is its own inverse.
			const auto rows = [](u8x16 v)
			{
				const auto p = std::bit_cast<u16x8>(v);
				return std::bit_cast<u32x4>(__builtin_shufflevector(p, p, 0, 2, 1, 3, 4, 6, 5, 7));
			};

			for (int half = 0; half < 2; ++half, z += 32, l += pitch * 4)
			{
				if constexpr (ToLinear)
				{
					const auto a = rows(load<u8x16>(z)), b = rows(load<u8x16>(z + 16));
					const auto r01 = std::bit_cast<u64x2>(__builtin_shufflevector(a, b, 0, 4, 1, 5)), r23 = std::bit_cast<u64x2>(__builtin_shufflevector(a, b, 2, 6, 3, 7));
					store_half<0>(l, r01);
					store_half<1>(l + pitch, r01);
					store_half<0>(l + pitch * 2, r23);
					store_half<1>(l + pitch * 3, r23);
				}
				else
				{
					const auto r01 = std::bit_cast<u32x4>(load_halves(l, l + pitch)), r23 = std::bit_cast<u32x4>(load_halves(l + pitch * 2, l + pitch * 3));
					store(z, rows(std::bit_cast<u8x16>(__builtin_shufflevector(r01, r23, 0, 2, 4, 6))));
					store(z + 16, rows(std::bit_cast<u8x16>(__builtin_shufflevector(r01, r23, 1, 3, 5, 7))));
				}
			}
		}
	}

	// Convert a whole image of Size-byte texels, reversing the bytes of every Swap-byte unit (0: none). Returns
	// false, with nothing done, when the size is not a power of two or the image is smaller than a tile.
	template <std::uint32_t Size, bool ToLinear, std::uint32_t Swap = 0>
	bool convert(const void* input, void* output, std::uint32_t width, std::uint32_t height, std::size_t pitch)
	{
		static_assert((Size == 1 || Size == 2 || Size == 4) && Swap <= Size && Swap != 1 && Swap != 3);

		constexpr std::uint32_t tile_log2 = Size == 4 ? 2 : 3;
		constexpr std::uint32_t tile = 1u << tile_log2;

		if (width < tile || height < tile || !std::has_single_bit(width) || !std::has_single_bit(height))
		{
			return false;
		}

		// The bits of x and y alternate up to the smaller dimension; the rest of the larger one goes above them
		const std::uint32_t limit = 1u << (2 * std::countr_zero(width < height ? width : height));
		constexpr std::uint32_t in_tile = tile * tile - 1;
		const std::uint32_t x_mask = (0x55555555u | ~(limit - 1)) & ~in_tile;
		const std::uint32_t y_mask = 0xAAAAAAAAu & (limit - 1) & ~in_tile;

		const auto in = static_cast<const std::uint8_t*>(input);
		const auto out = static_cast<std::uint8_t*>(output);

		std::uint32_t offs_y = 0, offs_x0 = 0;
		for (std::uint32_t y = 0; y < height; y += tile)
		{
			std::uint32_t offs_x = offs_x0;
			for (std::uint32_t x = 0; x < width; x += tile)
			{
				const std::size_t z = std::size_t{offs_y + offs_x} * Size;
				const std::size_t l = y * pitch + std::size_t{x} * Size;

				if constexpr (ToLinear)
					convert_tile<Size, true, Swap>(in + z, out + l, pitch);
				else
					convert_tile<Size, false, Swap>(out + z, in + l, pitch);

				offs_x = (offs_x - x_mask) & x_mask;
			}

			offs_y = (offs_y - y_mask) & y_mask;
			if (offs_y == 0)
			{
				offs_x0 += limit;
			}
		}

		return true;
	}
}
