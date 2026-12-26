// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "Emu/Cell/PPUModule.h"

LOG_CHANNEL(cellVpost2);

error_code cellVpost2Close()
{
	UNIMPLEMENTED_FUNC(cellVpost2);
	return CELL_OK;
}

error_code cellVpost2Exec()
{
	UNIMPLEMENTED_FUNC(cellVpost2);
	return CELL_OK;
}

error_code cellVpost2GetResult()
{
	UNIMPLEMENTED_FUNC(cellVpost2);
	return CELL_OK;
}

error_code cellVpost2Open()
{
	UNIMPLEMENTED_FUNC(cellVpost2);
	return CELL_OK;
}

error_code cellVpost2QueryAttr()
{
	UNIMPLEMENTED_FUNC(cellVpost2);
	return CELL_OK;
}

DECLARE(ppu_module_manager::cellVpost2)("cellVpost2", []()
{
	REG_FUNC(cellVpost2, cellVpost2Close);
	REG_FUNC(cellVpost2, cellVpost2Exec);
	REG_FUNC(cellVpost2, cellVpost2GetResult);
	REG_FUNC(cellVpost2, cellVpost2Open);
	REG_FUNC(cellVpost2, cellVpost2QueryAttr);
});
