// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

enum DivxDecError : u32
{
	DIVX_DEC_ERROR_ARG = 0x80615502,
};

struct DivxDecParams
{
	be_t<u32> profile_level;
	be_t<u32> max_decoded_frame_width;
	be_t<u32> max_decoded_frame_height;
	be_t<u32> number_of_decoded_frame_buffer;
};

error_code divxDecQueryAttr(ppu_thread& ppu, vm::cptr<DivxDecParams> params, vm::ptr<u32> memSize, vm::ptr<u32> version);
