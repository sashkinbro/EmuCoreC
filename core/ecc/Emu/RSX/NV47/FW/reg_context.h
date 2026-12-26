// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <util/types.hpp>

namespace rsx
{
	// TODO: Basically replaces parts of the current "rsx_state" object
	struct reg_context
	{
		u32 registers[1];
	};
}
