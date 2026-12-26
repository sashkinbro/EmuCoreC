// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once
#include "rsx_replay.h"

namespace rsx
{
	class thread;
	namespace capture
	{
		void capture_draw_memory(thread* rsx);
		void capture_image_in(thread* rsx, frame_capture_data::replay_command& replay_command);
		void capture_buffer_notify(thread* rsx, frame_capture_data::replay_command& replay_command);
		void capture_display_tile_state(thread* rsx, frame_capture_data::replay_command& replay_command);
	}
}
