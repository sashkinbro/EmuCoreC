// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

// NV47 Sync Objects
#pragma once

#include "context.h"

namespace rsx
{
	namespace nv406e
	{
		void set_reference(context* ctx, u32 reg, u32 arg);

		void semaphore_acquire(context* ctx, u32 reg, u32 arg);

		void semaphore_release(context* ctx, u32 reg, u32 arg);
	}
}
