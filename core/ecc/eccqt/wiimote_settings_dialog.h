// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QDialog>
#include "ui_wiimote_settings_dialog.h"

class wiimote_settings_dialog : public QDialog
{
	Q_OBJECT
public:
	explicit wiimote_settings_dialog(QWidget* parent = nullptr);
	~wiimote_settings_dialog() = default;

private:
	std::unique_ptr<Ui::wiimote_settings_dialog> ui;
	std::vector<QComboBox*> m_boxes;

	void update_list();
	void update_state();
	void populate_mappings();
	void apply_mappings();
	void restore_defaults();
};
