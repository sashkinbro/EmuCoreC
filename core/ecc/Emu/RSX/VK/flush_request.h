// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "util/atomic.hpp"
#include "util/asm.hpp"

namespace vk
{
	// A guest thread that wants to read a picture of the GPU asks the RSX thread to submit it and waits for the answer.
	// The RSX thread in turn waits until every such thread has its copy, that is, for the GPU: milliseconds. Both used
	// to spin all that time, each on a core of its own, while threads with work to do waited for one. In The Last of Us
	// that was a third of the time of the RSX thread. So they sleep, after a look around for the answers that come at once.
	struct flush_request_task
	{
		atomic_t<u32> pending_state{0}; // Flush request status; not 0 if rsx::thread is yet to service this request
		atomic_t<u32> num_waiters{0};   // Number of threads waiting for this request to be serviced
		bool hard_sync = false;

		flush_request_task() = default;

		void post(bool _hard_sync)
		{
			hard_sync = (hard_sync || _hard_sync);
			num_waiters++;
			pending_state = 1;
		}

		void remove_one()
		{
			if (!--num_waiters)
			{
				num_waiters.notify_all();
			}
		}

		void clear_pending_flag()
		{
			hard_sync = false;
			if (pending_state.exchange(0))
			{
				pending_state.notify_all();
			}
		}

		bool pending() const
		{
			return pending_state.load() != 0;
		}

		void consumer_wait() const
		{
			wait_for_zero(num_waiters);
		}

		void producer_wait() const
		{
			wait_for_zero(pending_state);
		}

	private:
		static void wait_for_zero(const atomic_t<u32>& var)
		{
			for (u32 i = 0; i < 256; i++)
			{
				if (!var.load())
				{
					return;
				}

				utils::pause();
			}

			while (const u32 value = var.load())
			{
				var.wait(value);
			}
		}
	};
}
