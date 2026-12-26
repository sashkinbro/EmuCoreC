// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "unique_resource.h"
#include <util/atomic.hpp>

namespace vk
{
	static atomic_t<u64> s_resource_uid;

	u64 gen_uid()
	{
		return s_resource_uid++;
	}
}
