// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "GSFrameBase.h"
#include "Emu/system_config.h"

atomic_t<bool> g_game_window_focused = false;

bool is_input_allowed()
{
	return g_game_window_focused || g_cfg.io.background_input_enabled;
}
