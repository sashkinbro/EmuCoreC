// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "util/atomic.hpp"

#include <array>

// A game has the GPU draw a picture, lets the SPUs read it, and they write something else over a part of it for the GPU
// to read. The Last of Us does so with its lights: the SPUs get the depth of the scene and put the light of a few
// blocks of 16x16 pixels in its place. The render target still holds the depth, and nothing but three samples of
// memory told whether it was out of date. Those blocks missed the samples, so depth was read as light, and a white
// spot as large as a window came out.
//
// So a picture that was copied out for the CPU stays write protected. The first write to it takes the protection away
// and is noted here, by the page the picture begins in.
namespace rsx
{
	class guest_write_log
	{
		static constexpr u32 count = 1024;
		static constexpr u32 page_shift = 12;
		static constexpr u32 tag_bits = 44;

		// The page in the high bits, the time in the low ones. A page that takes the place of another is no harm, the
		// samples are still there for that one.
		std::array<atomic_t<u64>, count> m_entries{};

		static constexpr u32 slot(u64 page)
		{
			return static_cast<u32>((page ^ (page >> 10)) % count);
		}

	public:
		// tag: rsx::get_shared_tag()
		void add(u32 address, u64 tag)
		{
			const u64 page = address >> page_shift;
			m_entries[slot(page)].release((page << tag_bits) | (tag & ((1ull << tag_bits) - 1)));
		}

		// The time of the last write to the picture that begins there, 0 for none
		u64 last(u32 address) const
		{
			const u64 page = address >> page_shift;
			const u64 entry = m_entries[slot(page)].load();
			return (entry >> tag_bits) == page ? entry & ((1ull << tag_bits) - 1) : 0;
		}
	};

	inline guest_write_log g_guest_writes;

	// Whether guest memory has something newer than a render target.
	// copied: when the target was last copied out, 0 for never. drawn: when the GPU last wrote to the target.
	constexpr bool is_guest_memory_newer(u64 written, u64 copied, u64 drawn)
	{
		return copied && written > copied && drawn < copied;
	}
}
