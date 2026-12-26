// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <string>
#include <string_view>

static constexpr usz max_midi_devices = 3;

enum class midi_device_type
{
	keyboard,
	guitar,
	guitar_22fret,
	drums,
};

struct midi_device
{
	midi_device_type type{};
	std::string name;

	static midi_device from_string(std::string_view str);
};
