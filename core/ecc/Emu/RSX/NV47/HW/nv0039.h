// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

// NV47 Buffer Management
#pragma once

#include "context.h"

namespace rsx
{
	namespace nv0039
	{
		void buffer_notify(context* ctx, u32 reg, u32 arg);
	}
}
