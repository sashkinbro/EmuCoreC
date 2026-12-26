// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <type_traits>

namespace utils
{
	template <typename T1, typename T2>
		requires std::is_trivially_copyable_v<T1> && std::is_trivially_destructible_v<T1> &&
		         std::is_trivially_copyable_v<T2> && std::is_trivially_destructible_v<T2>
	struct pair
	{
		T1 first {};
		T2 second {};
	};
}
