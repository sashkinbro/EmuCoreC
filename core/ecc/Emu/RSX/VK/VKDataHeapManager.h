// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <util/types.hpp>
#include "Emu/RSX/Common/simple_array.hpp"

#include <unordered_map>

namespace vk
{
	class data_heap;

	namespace data_heap_manager
	{
		struct heap_position_t
		{
			s64 position = 0;
			u64 generation = 0; // The buffer the position belongs to, see data_heap::generation()
		};

		using managed_heap_snapshot_t = std::unordered_map<const vk::data_heap*, heap_position_t>;

		// Submit ring buffer for management
		void register_ring_buffer(vk::data_heap& heap);

		// Bulk registration
		void register_ring_buffers(std::initializer_list<std::reference_wrapper<vk::data_heap>> heaps);

		// Capture managed ring buffers snapshot at current time
		managed_heap_snapshot_t get_heap_snapshot();

		// Synchronize heap with snapshot
		// Monotonic ticket for a snapshot. Completions can be observed out of order, and
		// set_get_pos is a plain assignment, so an older snapshot applied after a newer one
		// would hand back memory that has since been reused.
		u64 next_snapshot_id();

		// The lowest id a snapshot taken from now on can get
		u64 upcoming_snapshot_id();

		// Memory allocated before the snapshot with this id was taken is free for reuse
		u64 last_applied_snapshot_id();

		void restore_snapshot(const managed_heap_snapshot_t& snapshot, u64 id);

		// Reset all managed heap allocations
		void reset_heap_allocations();

		// Cleanup
		void reset();

		// Retrieve as list
		rsx::simple_array<vk::data_heap*> to_list();
	}
}
