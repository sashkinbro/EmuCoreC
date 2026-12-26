// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#ifdef __APPLE__
#include <TargetConditionals.h>
#endif

enum class pad_handler
{
	null,
	keyboard,
	ds3,
	ds4,
	dualsense,
	skateboard,
	move,
#ifdef HAVE_OPENXR
	openxr,
#endif
#ifdef _WIN32
	xinput,
	mm,
#endif
#ifdef HAVE_SDL3
	sdl,
#endif
#ifdef HAVE_LIBEVDEV
	evdev,
#endif
#if defined(__ANDROID__) || defined(__APPLE__)
	virtual_pad,
#endif
};

enum class mouse_movement_mode : s32
{
	relative = 0,
	absolute = 1
};

struct PadInfo
{
	u32 now_connect = 0;
	u32 system_info = 0;
	bool ignore_input = false;
};
