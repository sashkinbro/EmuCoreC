// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "overlays.h"

namespace rsx
{
	namespace overlays
	{
		class debug_overlay : public user_interface
		{
			label text_display;
			text_guard_t text_guard{};

		public:
			debug_overlay();

			compiled_resource get_compiled() override;

			void set_text(std::string&& text);
		};

		void reset_debug_overlay();
		void set_debug_overlay_text(std::string&& text);
	}
}
