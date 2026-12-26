// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "localized_string.h"
#include "emu_callbacks.h"

std::string get_localized_string(localized_string_id id, const char* args)
{
	return g_emu_callbacks.get_localized_string(id, args);
}

std::u32string get_localized_u32string(localized_string_id id, const char* args)
{
	return g_emu_callbacks.get_localized_u32string(id, args);
}
