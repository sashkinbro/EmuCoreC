// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "util/atomic.hpp"

namespace rsx
{
	namespace overlays
	{
		void show_shader_compile_notification();
		void show_spu_compile_notification();
		std::shared_ptr<atomic_t<u32>> show_ppu_compile_notification();
	}
}
