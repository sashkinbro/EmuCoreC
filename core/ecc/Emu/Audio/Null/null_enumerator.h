// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "Emu/Audio/audio_device_enumerator.h"

class null_enumerator final : public audio_device_enumerator
{
public:

	null_enumerator() {};
	~null_enumerator() override {};

	std::vector<audio_device> get_output_devices() override { return {}; }
};
