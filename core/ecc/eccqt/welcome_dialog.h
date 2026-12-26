// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QDialog>

namespace Ui
{
	class welcome_dialog;
}

class gui_settings;

class welcome_dialog : public QDialog
{
	Q_OBJECT

public:
	explicit welcome_dialog(std::shared_ptr<gui_settings> gui_settings, bool is_manual_show, QWidget* parent = nullptr);
	~welcome_dialog();

	void init_stylesheet();

private:
	std::unique_ptr<Ui::welcome_dialog> ui;
	std::shared_ptr<gui_settings> m_gui_settings;
	QString m_initial_stylesheet;

Q_SIGNALS:
	void request_stylesheet_change();
};
