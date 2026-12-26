// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QMessageBox>

#include <string_view>

class fatal_error_dialog : public QMessageBox
{
	Q_OBJECT

public:
	explicit fatal_error_dialog(std::string_view text, bool is_html, bool include_help_text);
};
