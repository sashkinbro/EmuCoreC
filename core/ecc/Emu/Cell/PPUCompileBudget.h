// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

// How many PPU modules may be compiled at once with the memory the system still has to give.
// All sizes are in bytes; an available size of 0 means that the system did not say.
namespace ppu_compile_budget
{
	// Left to the system and to the emulator itself
	constexpr u64 reserve = 768ull << 20;

	// Below this only one module compiles at a time. The budget below already narrows the queue gradually, so this
	// is for the end of the road only: at 2 GiB, where it once was, a tablet with 7.5 GiB that never has more than
	// that to spare compiled a whole game on one core out of six.
	constexpr u64 one_at_a_time = 1280ull << 20;

	// Below this not even one more module starts for a while
	constexpr u64 critical = 1024ull << 20;

	constexpr bool must_go_alone(u64 available)
	{
		return available && available < one_at_a_time;
	}

	constexpr bool must_wait(u64 available)
	{
		return available && available < critical;
	}

	// May a module start that is expected to take this much, next to the ones being compiled. What they were
	// promised is counted in full, although a part of it is already missing from the available memory: the
	// module that has just started has not taken its share yet.
	constexpr bool may_start(u64 available, u64 promised, u64 bytes)
	{
		return !promised || available > reserve + promised + bytes;
	}
}
