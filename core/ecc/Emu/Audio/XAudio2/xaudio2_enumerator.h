// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#ifndef _WIN32
#error "XAudio2 can only be built on Windows."
#endif

#include "Emu/Audio/audio_device_enumerator.h"

class xaudio2_enumerator final : public audio_device_enumerator
{
public:

	xaudio2_enumerator();
	~xaudio2_enumerator() override;

	std::vector<audio_device> get_output_devices() override;
};
