// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QDialog>

class sky_ipc_settings_dialog : public QDialog
{
	Q_OBJECT
public:
	sky_ipc_settings_dialog(QWidget* parent = nullptr);
};
