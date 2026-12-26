// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "movie_item_base.h"

#include <QTableWidgetItem>

class movie_item : public QTableWidgetItem, public movie_item_base
{
public:
	movie_item();
	movie_item(const QString& text, int type = Type);
	movie_item(const QIcon& icon, const QString& text, int type = Type);
};
