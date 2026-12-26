// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#ifndef HAVE_FAUDIO
#error "FAudio support disabled but still being built."
#endif

#include "Emu/Audio/audio_device_enumerator.h"
#include "FAudio.h"

class faudio_enumerator final : public audio_device_enumerator
{
public:

	faudio_enumerator();
	~faudio_enumerator() override;

	std::vector<audio_device> get_output_devices() override;

private:

	FAudio* instance{};
};
