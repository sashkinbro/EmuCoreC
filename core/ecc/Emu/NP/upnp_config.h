// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "Utilities/Config.h"

struct cfg_upnp : cfg::node
{
	cfg::string device_url{this, "DeviceUrl", ""};

	void load();
	void save() const;

	std::string get_device_url() const;

	void set_device_url(std::string_view url);

private:
	static std::string get_path();
};
