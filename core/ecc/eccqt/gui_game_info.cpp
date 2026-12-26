// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "gui_game_info.h"
#include "localized.h"

std::string gui_game_info::GetGameVersion() const
{
	if (app_ver == Localized().category.unknown.toStdString())
	{
		// Fall back to Disc/Pkg Revision
		return version;
	}

	return app_ver;
}
