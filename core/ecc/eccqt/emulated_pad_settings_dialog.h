// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QComboBox>
#include <QDialog>
#include <QGroupBox>
#include <QTabWidget>

#include <vector>

class emulated_pad_settings_dialog : public QDialog
{
	Q_OBJECT

public:
	enum class pad_type
	{
		buzz,
		turntable,
		ghltar,
		usio,
		gem,
		ds3gem,
		mousegem,
		guncon3,
		topshotelite,
		topshotfearmaster,
	};

	emulated_pad_settings_dialog(pad_type type, QWidget* parent = nullptr);

private:
	template <typename T>
	void add_tabs(QTabWidget* tabs);

	void load_config();
	void save_config();
	void reset_config();

	pad_type m_type;

	std::vector<std::vector<std::pair<QComboBox*, QGroupBox*>>> m_combos;
};
