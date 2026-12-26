// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/asm.hpp"
#include "util/debug_tools.hpp"
#include "util/sysinfo.hpp"

#include <thread>

#ifdef __ANDROID__
#include <sys/prctl.h>
#include <time.h>
#endif

namespace utils
{
	// One step (50 us) of a wait that has gone on for longer than that.
	//
	// A core parked in WFE counts as running, the same as one in sched_yield. The scheduler charges the
	// thread for the whole wait and, when it has work again, gives the core to the others first: up to
	// 140 ms at a time. In a fight of Spider-Man 3 (Snapdragon 8 Elite) that was 22 to 40 frames of more
	// than 60 ms out of about 420, in three runs. With a sleep here it was 1 and 4 out of 490, in two.
	inline void idle_wait()
	{
#ifdef __ANDROID__
		static const long s_sleep_us = []
		{
			const char* v = ecc::debug_env("ECC_IDLE_SLEEP");
			return v ? std::atol(v) : 50;
		}();

		if (s_sleep_us > 0)
		{
			// The kernel adds up to 50 us to every sleep unless told otherwise
			static thread_local const int s_slack = prctl(PR_SET_TIMERSLACK, 1000, 0, 0, 0);
			static_cast<void>(s_slack);

			const timespec time{0, s_sleep_us * 1000};
			clock_nanosleep(CLOCK_MONOTONIC, 0, &time, nullptr);
			return;
		}
#endif
		if (has_wfe_event_stream())
		{
			wait_for_event();
		}
		else
		{
			std::this_thread::yield();
		}
	}
}
