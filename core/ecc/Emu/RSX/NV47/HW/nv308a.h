// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

// NV47 Format Conversion
#pragma once

#include "context.h"

namespace rsx
{
	namespace nv308a
	{
		struct color
		{
			static void impl(context* ctx, u32 reg, u32 arg);
		};
	}
}
