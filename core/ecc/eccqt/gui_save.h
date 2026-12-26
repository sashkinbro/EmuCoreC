// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <QString>
#include <QVariant>

struct gui_save
{
	QString key;
	QString name;
	QVariant def;

	gui_save()
	{
	}

	gui_save(const QString& k, const QString& n, const QVariant& d)
		: key(k), name(n), def(d)
	{
	}

	bool operator==(const gui_save& rhs) const noexcept
	{
		return key == rhs.key && name == rhs.name && def == rhs.def;
	}
};
