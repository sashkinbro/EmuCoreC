// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "Emu/Io/midi_config_types.h"

#include <mutex>
#include <thread>

#include <QObject>
#include <QStringList>

class midi_creator : public QObject
{
	Q_OBJECT

public:
	midi_creator();
	virtual ~midi_creator();

	QString get_none() const;
	std::string set_device(u32 num, const midi_device& device);
	static std::array<midi_device, max_midi_devices> parse_device_selection(std::string_view list);
	void update_device_selection(std::string_view list);
	void refresh_list();
	const QStringList& get_midi_list() const;
	const std::array<midi_device, max_midi_devices>& get_selection_list() const;
	static void wait_for_init();

private:
	QStringList m_midi_list;
	std::array<midi_device, max_midi_devices> m_sel_list;
};
