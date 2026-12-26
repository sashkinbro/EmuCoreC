// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "VKDataHeapManager.h"

#include "vkutils/data_heap.h"
#include <unordered_set>

namespace vk::data_heap_manager
{
	std::unordered_set<vk::data_heap*> g_managed_heaps;

	rsx::simple_array<vk::data_heap*> to_list()
	{
		rsx::simple_array<vk::data_heap*> result;
		result.resize(::size32(g_managed_heaps));
		std::copy(g_managed_heaps.begin(), g_managed_heaps.end(), result.begin());
		return result;
	}

	void register_ring_buffer(vk::data_heap& heap)
	{
		g_managed_heaps.insert(&heap);
	}

	void register_ring_buffers(std::initializer_list<std::reference_wrapper<vk::data_heap>> heaps)
	{
		for (auto&& heap : heaps)
		{
			register_ring_buffer(heap);
		}
	}

	managed_heap_snapshot_t get_heap_snapshot()
	{
		managed_heap_snapshot_t result{};
		for (auto& heap : g_managed_heaps)
		{
			result[heap] = { static_cast<s64>(heap->get_current_put_pos_minus_one()), heap->generation() };
		}
		return result;
	}

	static atomic_t<u64> g_snapshot_counter{0};
	static atomic_t<u64> g_last_applied_snapshot{0};

	u64 next_snapshot_id()
	{
		return ++g_snapshot_counter;
	}

	u64 upcoming_snapshot_id()
	{
		return g_snapshot_counter + 1;
	}

	u64 last_applied_snapshot_id()
	{
		return g_last_applied_snapshot;
	}

	void restore_snapshot(const managed_heap_snapshot_t& snapshot, u64 id)
	{
		// Ignore anything not newer than what has already been applied.
		if (!id || id <= g_last_applied_snapshot)
		{
			return;
		}

		g_last_applied_snapshot = id;

		for (auto& heap : g_managed_heaps)
		{
			const auto found = snapshot.find(heap);
			if (found == snapshot.end())
			{
				continue;
			}

			// The heap has moved to a new buffer since. A position in the old one says nothing about it:
			// it would mark memory still in flight as free, or a nearly empty heap as full.
			if (found->second.generation != heap->generation())
			{
				continue;
			}

			heap->set_get_pos(found->second.position);
			heap->notify();
		}
	}

	void reset_heap_allocations()
	{
		for (auto& heap : g_managed_heaps)
		{
			heap->reset_allocation_stats();
		}
	}

	void reset()
	{
		for (auto& heap : g_managed_heaps)
		{
			heap->destroy();
		}

		g_managed_heaps.clear();
	}
}
