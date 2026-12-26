// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "cellFont.h"

#include "Emu/Memory/vm_ptr.h"

struct CellFontLibraryConfigFT
{
	vm::bptr<void> library;
	CellFontMemoryInterface MemoryIF;
};

using CellFontRendererConfigFT = CellFontRendererConfig;
