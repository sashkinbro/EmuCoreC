// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "overlay_animated_icon.h"

namespace rsx
{
	namespace overlays
	{
		class loading_icon24 : public animated_icon
		{
		public:
			loading_icon24()
				: animated_icon("spinner-24.png")
			{
				init_params();
			}

			loading_icon24(const std::vector<u8>& icon_data)
				: animated_icon(icon_data)
			{
				init_params();
			}

		private:
			void init_params()
			{
				m_frame_width = m_frame_height = 24;
				m_spacing_x = m_spacing_y = 6;

				set_size(24, 24);
				set_padding(4, 0, 4, 0);
			}
		};
	}
}

