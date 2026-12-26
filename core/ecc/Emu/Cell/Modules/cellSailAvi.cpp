// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "Emu/Cell/PPUModule.h"

LOG_CHANNEL(cellSailAvi);

void cellSailAviInitializeFuncTable(vm::ptr<u32> table)
{
	cellSailAvi.todo("cellSailAviInitializeFuncTable(table=*0x%x)", table);
}

DECLARE(ppu_module_manager::cellSailAvi)("cellSailAvi", []()
{
	REG_FUNC(cellSailAvi, cellSailAviInitializeFuncTable);
});
