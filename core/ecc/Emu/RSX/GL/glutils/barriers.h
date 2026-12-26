// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "common.h"

namespace gl
{
	static inline void insert_texture_barrier()
	{
		const auto& caps = gl::get_driver_caps();

		if (caps.ARB_texture_barrier_supported)
			glTextureBarrier();
		else if (caps.NV_texture_barrier_supported)
			glTextureBarrierNV();
	}
}
