// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

namespace gui
{
	namespace utils
	{
		void check_microphone_permission();
		bool check_camera_permission(void* obj, std::function<void()> repeat_callback, std::function<void()> denied_callback);
	}
}
