// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

#include <numeric>

// The state and constants a draw gives its shaders. Each draw binds exactly its own entry, so a shader reads them
// at addresses known when it is compiled, and the driver loads them into registers once per draw. An index that
// comes with every vertex or pixel makes it load all of them from memory each time: in a fight of Spider-Man 3 on
// a Mali-G57 that was more than half of the GPU time.
namespace vk::draw_env
{
	// How many entries of this size a draw takes, for the next draw to start at an offset the device can bind
	constexpr u32 entries_per_draw(u32 entry_size, u32 count, u64 offset_alignment)
	{
		const u32 step = static_cast<u32>(std::lcm<u64>(entry_size, offset_alignment) / entry_size);
		return (count + step - 1) / step * step;
	}

	// ECC_FS_DIRECT=0 and ECC_VS_DIRECT=0 in driver_env.txt bind a wide window with an index in it, for a comparison
	bool exact_fragment();
	bool exact_vertex();
}
