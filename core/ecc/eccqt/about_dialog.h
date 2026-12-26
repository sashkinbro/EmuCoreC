// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QDialog>

namespace Ui
{
	class about_dialog;
}

class about_dialog : public QDialog
{
	Q_OBJECT

public:
	explicit about_dialog(QWidget* parent = nullptr);
	~about_dialog();

private:
	std::unique_ptr<Ui::about_dialog> ui;
};
