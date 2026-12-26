// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "Emu/GameInfo.h"

namespace rsx
{
	namespace overlays
	{
		struct image_info;

		struct big_picture_game_info : public GameInfo
		{
			std::unique_ptr<image_info> load_icon(const std::string& icon_path, bool in_archive) const;
			std::unique_ptr<image_info> load_icon() const;
		};
}
}
