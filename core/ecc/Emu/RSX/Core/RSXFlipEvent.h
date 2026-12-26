// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

namespace rsx
{
	// Notification of a flip from the command buffer that the guest has not been sent yet.
	//
	// The console flips at the next vertical blank, long after it has run the commands that follow the
	// flip, and games rely on it: the event may overtake neither the label behind the flip nor the jump
	// to the next command buffer. Labels may themselves be waiting for the GPU, see ZCULL_control::defer_label.
	struct flip_event_t
	{
		// Counted in commands and not in time: the RSX thread may lose its core right after the flip
		static constexpr u32 max_packets = 32;

		u64 count = 0;
		u32 packets = 0;     // Commands run since the flip
		bool jumped = false; // The command buffer moved on to another place
		u32 context_id = 0;
		u32 buffer = 0;

		void post(u64 flips, u32 context, u32 display_buffer)
		{
			*this = {flips, 0, false, context, display_buffer};
		}

		bool pending() const
		{
			return count != 0;
		}

		// The guest has everything that comes before the event
		bool can_send(bool labels_pending) const
		{
			return pending() && !labels_pending;
		}

		// A command was run. Returns true if the event has waited for enough of them.
		bool on_packet()
		{
			return pending() && (jumped || ++packets > max_packets);
		}
	};
}
