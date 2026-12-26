// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "movie_item.h"

movie_item::movie_item() : QTableWidgetItem(), movie_item_base()
{
}

movie_item::movie_item(const QString& text, int type) : QTableWidgetItem(text, type), movie_item_base()
{
}

movie_item::movie_item(const QIcon& icon, const QString& text, int type) : QTableWidgetItem(icon, text, type), movie_item_base()
{
}
