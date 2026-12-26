// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <string>
#include <array>
#include <vector>
#include "util/types.hpp"
#include "Emu/RSX/rsx_methods.h"

namespace rsx
{
struct frame_trace_data
{
	struct draw_state
	{
		std::string name;
		std::pair<std::string, std::string> programs;
		rsx::rsx_state state;
		std::array<std::vector<std::byte>, 4> color_buffer;
		std::array<std::vector<std::byte>, 2> depth_stencil;
		std::vector<std::byte> index;
		u32 vertex_count;
	};

	std::vector<std::pair<u32, u32>> command_queue;
	std::vector<draw_state> draw_calls;

	void reset()
	{
		command_queue.clear();
		draw_calls.clear();
	}
};
}
