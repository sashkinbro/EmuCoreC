// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "util/asm.hpp"
#include "util/debug_tools.hpp"

#include <atomic>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>
#if defined(__ANDROID__) || defined(__linux__)
#include <unistd.h>
#endif

// What the threads did to guest memory during a frame that is being dumped (rsx_frame_dump.h): who read, wrote,
// read back and uploaded which addresses, and when. Debug builds only, and nothing is stored outside of a dump.
namespace ecc::event_trace
{
	enum class kind : u32
	{
		spu_get, spu_put, fault, readback, flush, flush_done, upload, blit, label, acquire, acquire_done, bind, protect, defer, inline_write, reload, step, watch
	};

	struct event
	{
		u64 tsc;
		u32 what, thread, address, size, a, b;
	};

	inline std::atomic<bool> g_on{false};
	inline std::atomic<u32> g_count{0};
	inline std::vector<event> g_events;

	// ECC_EVENT_RANGE=<first>,<end> (hex): transfers of the SPUs outside of it are not stored, there are 100 000 a frame
	inline u32 g_first = 0, g_end = umax;

	// ECC_DUMP_MEMORY=<first>,<end> (hex): a dump saves this part of guest memory as it is at the end of the frame
	// (memory.bin), and as the last read-backs from the GPU had put it there (flushed.bin)
	inline u32 g_memory_first = 0, g_memory_end = 0;
	inline std::vector<char> g_flushed;

	// The same part as the last loads of render targets from guest memory found it (loaded.bin)
	inline std::vector<char> g_loaded;

	inline void copy_part(std::vector<char>& to, u32 address, u32 size, const char* data)
	{
		if constexpr (debug_tools)
		{
			const u32 first = address > g_memory_first ? address : g_memory_first;
			const u32 end = address + size < g_memory_end ? address + size : g_memory_end;

			if (g_on && first < end)
			{
				std::memcpy(to.data() + (first - g_memory_first), data + (first - address), end - first);
			}
		}
	}

	inline void flushed(u32 address, u32 size, const char* data)
	{
		copy_part(g_flushed, address, size, data);
	}

	inline void loaded(u32 address, u32 size, const char* data)
	{
		copy_part(g_loaded, address, size, data);
	}

	// Goes on until the game is closed. Each dump gets the last million of events, so what led to its frame as well.
	inline void start()
	{
		if (g_on)
		{
			return;
		}

		if (const char* range = debug_env("ECC_EVENT_RANGE"))
		{
			char* next = nullptr;
			g_first = static_cast<u32>(std::strtoul(range, &next, 16));
			g_end = *next == ',' ? static_cast<u32>(std::strtoul(next + 1, nullptr, 16)) : umax;
		}

		if (const char* range = debug_env("ECC_DUMP_MEMORY"))
		{
			char* next = nullptr;
			g_memory_first = static_cast<u32>(std::strtoul(range, &next, 16));
			g_memory_end = *next == ',' ? static_cast<u32>(std::strtoul(next + 1, nullptr, 16)) : g_memory_first;
			g_flushed.resize(g_memory_end - g_memory_first);
			g_loaded.resize(g_memory_end - g_memory_first);
		}

		g_events.resize(1u << 20);
		g_count = 0;
		g_on = true;
	}

	inline void add([[maybe_unused]] kind what, [[maybe_unused]] u32 address, [[maybe_unused]] u32 size, [[maybe_unused]] u32 a = 0, [[maybe_unused]] u32 b = 0)
	{
		if constexpr (debug_tools)
		{
			if (!g_on.load(std::memory_order_acquire)) [[likely]]
			{
				return;
			}

			if (what <= kind::spu_put && (address < g_first || address >= g_end))
			{
				return;
			}

			{
				const usz at = g_count.fetch_add(1) % g_events.size();
				u32 thread = 0;
#if defined(__ANDROID__) || defined(__linux__)
				thread = static_cast<u32>(gettid());
#endif
				g_events[at] = { utils::get_tsc(), static_cast<u32>(what), thread, address, size, a, b };
			}
		}
	}

	// The bytes of the file, 32 for each event
	inline std::string stop()
	{
		const usz count = g_count, size = g_events.size();
		const auto* data = reinterpret_cast<const char*>(g_events.data());

		if (count <= size)
		{
			return std::string(data, count * sizeof(event));
		}

		const usz oldest = count % size;
		return std::string(data + oldest * sizeof(event), (size - oldest) * sizeof(event)) + std::string(data, oldest * sizeof(event));
	}
}
