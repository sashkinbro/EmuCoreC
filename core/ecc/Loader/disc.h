// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

namespace disc
{
	enum class disc_type
	{
		invalid,
		unknown,
		ps1,
		ps2,
		ps3
	};

	disc_type get_disc_type(const std::string& path, std::string& disc_root, std::string& ps3_game_dir);
}
