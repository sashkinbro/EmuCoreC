// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "static_pass.hpp"

namespace gl
{
	using bilinear_upscale_pass = static_upscale_pass<gl::filter::linear>;
}
