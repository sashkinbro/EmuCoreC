// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QDialog>
#include <QKeyEvent>

class custom_dialog : public QDialog
{
	Q_OBJECT

public:
	explicit custom_dialog(bool disableCancel, QWidget* parent = nullptr);
	bool m_disable_cancel;

private:
	void keyPressEvent(QKeyEvent* event) override;
	void closeEvent(QCloseEvent* event) override;
};
