// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QDialog>
#include <QPlainTextEdit>
#include <QLineEdit>
#include <QLabel>

class find_dialog : public QDialog
{
	Q_OBJECT

public:
	find_dialog(QPlainTextEdit* edit, QWidget *parent = Q_NULLPTR, Qt::WindowFlags f = Qt::WindowFlags());

private:
	enum class find_type
	{
		first,
		last,
		next,
		prev
	};

	void find(find_type type);
	void show_count() const;

	int m_count_lines = 0;
	int m_count_total = 0;
	int m_current_line = 0;
	int m_current_index = 0;

	bool m_case_sensitive = false;

	QLabel* m_label_count_lines;
	QLabel* m_label_count_total;
	QPlainTextEdit* m_text_edit;
	QLineEdit* m_find_bar;
};
