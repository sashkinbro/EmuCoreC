// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <util/types.hpp>
#include "../RSXThread.h"

namespace rsx
{
	class eng_lock
	{
		rsx::thread* pthr;

	public:
		eng_lock(rsx::thread* target)
			:pthr(target)
		{
			if (pthr->is_current_thread())
				pthr = nullptr;

			lock();
		}

		~eng_lock()
		{
			unlock();
		}

		void lock()
		{
			if (pthr) pthr->pause();
		}

		void unlock()
		{
			if (pthr) pthr->unpause();
		}
	};
}
