// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "Emu/Cell/PPUModule.h"

LOG_CHANNEL(cellStorageData);

error_code cellStorageDataExportDirectory()
{
	UNIMPLEMENTED_FUNC(cellStorageData);
	return CELL_OK;
}

DECLARE(ppu_module_manager::cellStorageData)("cellStorageData", []()
{
	REG_FUNC(cellStorageData, cellStorageDataExportDirectory);
});
