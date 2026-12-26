// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

#include <QString>
#include <QStringList>
#include <QObject>

#include <array>
#include <string>

class microphone_creator : public QObject
{
	Q_OBJECT

public:
	microphone_creator();
	QString get_none() const;
	std::string set_device(u32 num, const QString& text);
	static std::array<std::string, 4> parse_device_selection(std::string_view list);
	void update_device_selection(std::string_view list);
	void refresh_list();
	const QStringList& get_microphone_list() const;
	const std::array<std::string, 4>& get_selection_list() const;

private:
	QStringList m_microphone_list;
	std::array<std::string, 4> m_sel_list;
};
