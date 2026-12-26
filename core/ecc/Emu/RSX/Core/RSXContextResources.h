// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

namespace rsx
{
	// Per-context host resources (texture, surface and vertex caches) of a render backend.
	class context_resources
	{
	public:
		virtual ~context_resources() = default;
	};
}
