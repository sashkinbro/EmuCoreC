// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <algorithm>
#include <iterator>

// Order of the report queue, apart from the unit that owns it. An entry has a sink once a report
// claimed it, and is_label if it is a label the FIFO released behind the reports before it.
namespace rsx::reports
{
	// Where a new label goes. Queries at the end of the queue may have no report yet: the report that
	// claims them comes after the label.
	template <typename Queue>
	auto label_position(Queue& queue)
	{
		auto position = queue.end();

		while (position != queue.begin() && !std::prev(position)->sink)
		{
			--position;
		}

		return position;
	}

	// The oldest entry that holds a query. Labels hold none, so waiting for one frees nothing.
	template <typename Queue>
	auto oldest_report(Queue& queue)
	{
		return std::find_if(queue.begin(), queue.end(), [](const auto& entry) { return !entry.is_label; });
	}

	// Whether anything in the queue has to reach the guest before a label written now
	template <typename Queue>
	bool has_claimed(const Queue& queue)
	{
		return !queue.empty() && queue.front().sink;
	}
}
