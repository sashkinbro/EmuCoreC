// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "util/debug_tools.hpp"

#include <cstdlib>

// ECC: skips RSX work that repeats the state already set. On by default.
// driver_env.txt: ECC_RSX_REPLAY=0 turns it off, ECC_RSX_REPLAY=2 also logs statistics.
//
// Most draws repeat the method sequence of an earlier draw with different values, and a good part
// of those values are the same ones the registers already hold. The register file is already the
// cache of the last decoded values (decode() leaves the previous one in the latch), and the core
// and backends already re-decode only the groups whose registers changed. What is still paid for
// a value that did not change:
//   1. the method handler call, for handlers that are proven to do nothing when the value equals
//      the latch (rsx::unchanged_write_skip, built next to the method table);
//   2. the per-draw Vulkan dynamic state calls, which are re-issued for every draw even when the
//      command buffer already holds the same values (VKDraw.cpp, set_extended_dynamic_state and
//      update_draw_state).
// Both are skipped only on an exact match; anything else takes the normal path.
//
// The counters are plain integers owned by the RSX thread and logged every few seconds.
namespace rsx::replay
{
	// Read the environment on first use, after driver_env.txt has been applied. Callers cache the
	// result in a function-local static so the hot paths do not re-read it.
	inline bool read_switch()
	{
		const char* v = ecc::debug_env("ECC_RSX_REPLAY");
		return !v || *v != '0';
	}

	inline bool read_stats_switch()
	{
		const char* v = ecc::debug_env("ECC_RSX_REPLAY");
		return v && *v == '2';
	}

	struct counters_t
	{
		u64 commands = 0;          // Methods dispatched through the FIFO loop
		u64 handler_calls = 0;     // Method handlers called
		u64 handler_skips = 0;     // Method handlers skipped: same value, handler proven to do nothing
		u64 draws = 0;             // SET_BEGIN_END(0)
		u64 template_hits = 0;     // Draws whose method sequence matched a recent draw's (diagnostic only)
		u64 template_misses = 0;
		u64 dyn_calls = 0;         // Vulkan dynamic state calls issued by the draw path
		u64 dyn_skips = 0;         // Vulkan dynamic state calls skipped: command buffer already holds the value
	};

	inline counters_t g_counters{};
}
