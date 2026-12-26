// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include <string>

namespace rsx
{
	std::pair<std::string_view, std::string_view> get_method_name(u32 id, std::string& result_str);

	std::add_pointer_t<void(std::string&, u32, u32)> get_pretty_printing_function(u32 id);
}
