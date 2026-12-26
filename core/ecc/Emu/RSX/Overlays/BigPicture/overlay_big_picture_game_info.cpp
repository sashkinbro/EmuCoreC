// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "overlay_big_picture_game_info.h"
#include "Emu/RSX/Overlays/overlay_controls.h"

namespace rsx
{
	namespace overlays
	{
		std::unique_ptr<image_info> big_picture_game_info::load_icon(const std::string& icon_path, bool in_archive) const
		{
			return image_info::load_icon(icon_path, in_archive ? path : "");
		}

		std::unique_ptr<image_info> big_picture_game_info::load_icon() const
		{
			return image_info::load_icon(icon_path, icon_in_archive ? path : "");
		}
	}
}
