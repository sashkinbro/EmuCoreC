// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/debug_tools.hpp"

#include <string>
#include <string_view>

namespace vk
{
	class command_buffer;

	// ECC_GPU_TRAIL=1: the GPU writes a number to memory at the start and at the end of each pass and dispatch.
	// Some drivers report a lost device without a word about the reason. The numbers name the work that began and
	// did not end, and unlike ECC_GPU_STEP they do not make the GPU wait. Debug builds only.
	namespace gpu_trail
	{
		bool enabled_slow();

		inline bool enabled()
		{
			if constexpr (ecc::debug_tools)
			{
				return enabled_slow();
			}
			else
			{
				return false;
			}
		}

		// Outside of a render pass
		void begin(const vk::command_buffer& cmd, std::string what);
		void end(const vk::command_buffer& cmd);

		// Adds a line to the work that is open
		void note(std::string_view text);

		// Keeps the source of a shader that notes name. The report saves those of the unfinished work.
		void keep_source(const std::string& name, const std::string& source);

		// Logs what was not finished. Does it once.
		void report();

		void destroy();
	}
}
