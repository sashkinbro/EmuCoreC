// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

// Written by CMake from the ECC_DEBUG_TOOLS option, see core/CMakeLists.txt
#include "ecc_build_config.h"

#include <cstdlib>

namespace ecc
{
	// Profilers, traces, statistics and the ECC_* switches exist in debug builds only. In a release
	// build this is a constant false and the code behind it is not compiled in.
	inline constexpr bool debug_tools = ECC_DEBUG_TOOLS != 0;

	// A switch from driver_env.txt. Always "not set" in a release build.
	inline const char* debug_env([[maybe_unused]] const char* name)
	{
		if constexpr (debug_tools)
		{
			return std::getenv(name);
		}
		else
		{
			return nullptr;
		}
	}
}
