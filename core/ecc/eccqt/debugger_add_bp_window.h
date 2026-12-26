// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "breakpoint_list.h"

#include <QDialog>

class debugger_add_bp_window : public QDialog
{
	Q_OBJECT

public:
	explicit debugger_add_bp_window(breakpoint_list* bp_list, QWidget* parent = nullptr);
};
