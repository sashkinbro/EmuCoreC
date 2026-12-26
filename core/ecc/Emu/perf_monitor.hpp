// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <string_view>
using namespace std::literals;

struct perf_monitor
{
	void operator()();
	~perf_monitor();

	static constexpr auto thread_name = "Performance Sensor"sv;
};
