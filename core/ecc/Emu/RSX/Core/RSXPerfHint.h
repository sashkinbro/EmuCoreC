// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

namespace rsx
{
#ifdef __ANDROID__
	// Called by the RSX thread after every flip. busy_us is what this thread worked since the last one,
	// 0 when that is not known. Tells the system which threads a frame depends on, how long it may take
	// and how long it took, so that the governor raises the clocks for a late frame and not a second later.
	void report_frame_to_system(u64 wall_us, u64 busy_us);
#endif
}
