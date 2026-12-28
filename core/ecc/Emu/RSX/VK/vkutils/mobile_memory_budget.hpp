// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <algorithm>
#include <cassert>
#include <cstdint>

namespace vk
{
	// Aggregate VkDeviceMemory admission on unified-memory devices. The caller serializes
	// reservations with allocation/free, so concurrent heaps cannot spend the same headroom.
	class mobile_memory_budget
	{
		using bytes = std::uint64_t;
		static constexpr bytes quantum = 256ull * 1024 * 1024;
		static constexpr bytes small_request = 32ull * 1024 * 1024;
		bytes m_limit;
		bytes m_reserve;
		bytes m_capacity;
		bytes m_used = 0;

		bytes rounded_capacity(bytes value) const
		{
			const bytes remainder = value % quantum;
			const bytes addition = remainder ? quantum - remainder : 0;
			return addition > m_limit - value ? m_limit : value + addition;
		}

	public:
		static bytes limit_for_device(bytes configured_limit, bytes total)
		{
			return std::min(configured_limit, total ? total / 4 : quantum);
		}

		static bytes system_reserve(bytes total)
		{
			return std::clamp<bytes>(total / 8, 512ull << 20, 1536ull << 20);
		}

		mobile_memory_budget(bytes limit, bytes reserve)
			: m_limit(limit), m_reserve(reserve), m_capacity(std::min(limit, quantum)) {}

		// What has to stay available after a request. The allocator starts with a large block and comes down to the
		// size it needs. A large one is a convenience and leaves the whole reserve alone. Without a small one the
		// RSX thread ends, so it may use half of the reserve: GTA V stopped on 576 KiB with 922 MiB available.
		bytes reserve_for(bytes size) const
		{
			return size <= small_request ? m_reserve / 2 : m_reserve;
		}

		bool try_reserve(bytes size, bytes available)
		{
			const bytes reserve = reserve_for(size);

			if (size > m_limit - m_used || available <= reserve || size > available - reserve)
			{
				return false;
			}

			m_used += size;
			m_capacity = std::max(m_capacity, rounded_capacity(m_used));
			return true;
		}

		void release(bytes size)
		{
			assert(size <= m_used);
			m_used -= size;
			m_capacity = std::max(std::min(m_limit, quantum), rounded_capacity(m_used));
		}

		float pressure(bytes available) const
		{
			if (!m_used) return 0.f;
			const bytes spare = available > m_reserve ? available - m_reserve : 0;
			const bytes budget = m_used + std::min(spare, m_limit - m_used);
			return static_cast<float>(m_used) * 100.f / static_cast<float>(budget);
		}

		bytes used() const { return m_used; }
		bytes capacity() const { return m_capacity; }
		bytes limit() const { return m_limit; }
		bytes reserve() const { return m_reserve; }
	};
}
