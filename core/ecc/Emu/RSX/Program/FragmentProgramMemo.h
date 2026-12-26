// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

#include <cstring>
#include <vector>

namespace program_hash_util
{
	// The microcode of a fragment program as it was at some moment, without its constants.
	//
	// Games keep constants inside the program and patch them before every draw, so the memory of a
	// program changes all the time while the program itself does not. This tells the two apart in one
	// short pass, in place of analysing, hashing and comparing the program for each draw.
	class ucode_snapshot
	{
	public:
		static constexpr u32 slot_size = 16;

		// is_literal(slot) tells whether a slot of the program holds a constant
		template <typename F>
		void assign(const void* ptr, u32 size, F&& is_literal)
		{
			m_code.resize(size / slot_size * 2);
			m_mask.assign(m_code.size(), ~0ull);
			std::memcpy(m_code.data(), ptr, m_code.size() * sizeof(u64));

			for (u32 slot = 0; slot < m_code.size() / 2; slot++)
			{
				if (is_literal(slot))
				{
					m_code[slot * 2] = m_code[slot * 2 + 1] = 0;
					m_mask[slot * 2] = m_mask[slot * 2 + 1] = 0;
				}
			}
		}

		// Whether the memory still holds this program. Never reads beyond the first difference: a
		// shorter program may be the last thing in mapped memory.
		bool matches(const void* ptr) const
		{
			const auto* bytes = static_cast<const char*>(ptr);
			const u64* code = m_code.data();
			const u64* mask = m_mask.data();

			for (usz i = 0, count = m_code.size(); i < count; i += 2, bytes += slot_size)
			{
				u64 word[2];
				std::memcpy(word, bytes, sizeof(word));

				if (((word[0] & mask[i]) ^ code[i]) | ((word[1] & mask[i + 1]) ^ code[i + 1]))
				{
					return false;
				}
			}

			return !m_code.empty();
		}

	private:
		std::vector<u64> m_code; // Constants are zero
		std::vector<u64> m_mask; // Zero for constants
	};
}
