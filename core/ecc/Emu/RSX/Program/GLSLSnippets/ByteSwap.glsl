// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

// Goes into the middle of another snippet. A macro because the arguments are uint in some shaders
// and uvec2 in others.
//
// Two masks, not one per byte: the Adreno 750 (driver 512.762) fails to link any pipeline that has the
// 16-bit swap written as four masked shifts joined by ORs, and it was twice the work besides.
R"(
#define bswap_u16_u32(bits) (((bits) << 16u) | ((bits) >> 16u))
#define bswap_u16(bits)     ((((bits) & 0x00FF00FFu) << 8u) | (((bits) >> 8u) & 0x00FF00FFu))
#define bswap_u32(bits)     bswap_u16_u32(bswap_u16(bits))
)"
