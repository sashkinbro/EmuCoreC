// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <string>

namespace ecc
{
	struct title_format_data
	{
		std::string format;
		std::string title;
		std::string title_id;
		std::string renderer;
		std::string vulkan_adapter;
		double fps = 0.0;
	};

	std::string get_formatted_title(const title_format_data& title_data);
}
