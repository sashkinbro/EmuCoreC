// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QDialog>

class gui_settings;

namespace Ui
{
	class shortcut_dialog;
}

class shortcut_dialog : public QDialog
{
	Q_OBJECT

public:
	explicit shortcut_dialog(const std::shared_ptr<gui_settings> gui_settings, QWidget* parent = nullptr);
	~shortcut_dialog();

Q_SIGNALS:
	void saved();

private:
	void save();

	Ui::shortcut_dialog* ui;
	std::shared_ptr<gui_settings> m_gui_settings;
	std::map<QString, QString> m_values;

private Q_SLOTS:
	void handle_change(const QKeySequence& keySequence);
};
