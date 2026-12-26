// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "Emu/Audio/audio_device_enumerator.h"

#include "cubeb/cubeb.h"

class cubeb_enumerator final : public audio_device_enumerator
{
public:

	cubeb_enumerator();
	~cubeb_enumerator() override;

	std::vector<audio_device> get_output_devices() override;

private:

	cubeb* ctx{};
#ifdef _WIN32
	bool com_init_success = false;
#endif
};
