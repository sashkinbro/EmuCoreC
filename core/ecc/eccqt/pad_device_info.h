// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <string>
#include <QObject>

struct pad_device_info
{
	std::string name;
	QString localized_name;
	bool is_connected{false};
};

Q_DECLARE_METATYPE(pad_device_info)
