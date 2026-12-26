// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

enum
{
	SCE_NP_UTIL_BANDWIDTH_TEST_STATUS_NONE = 0,
	SCE_NP_UTIL_BANDWIDTH_TEST_STATUS_RUNNING = 1,
	SCE_NP_UTIL_BANDWIDTH_TEST_STATUS_FINISHED = 2
};

struct SceNpUtilBandwidthTestResult
{
	be_t<f64> upload_bps;
	be_t<f64> download_bps;
	be_t<s32> result;
	s8 padding[4];
};
