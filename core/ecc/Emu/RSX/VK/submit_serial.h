// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "util/atomic.hpp"

namespace vk
{
	// Tells whether the GPU has been given the commands recorded at some moment.
	// Work is tagged with recording(); once submitted() was called after that, is_submitted(tag) holds.
	class submit_serial
	{
		atomic_t<u64> m_count{0};

	public:
		u64 recording() const
		{
			return m_count.load();
		}

		void submitted()
		{
			m_count++;
		}

		bool is_submitted(u64 tag) const
		{
			return tag < m_count.load();
		}
	};

	// Submits of the primary command buffer
	inline submit_serial g_primary_submits;
}
