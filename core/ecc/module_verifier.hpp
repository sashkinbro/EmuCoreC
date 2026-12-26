// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once
#ifdef _WIN32

#include <util/types.hpp>

// Validates that system modules are properly installed
// Only relevant for WIN32
class WIN32_module_verifier
{
	void run_module_verification();

	WIN32_module_verifier() = default;

public:
	static void run();
};

#endif // _WIN32
