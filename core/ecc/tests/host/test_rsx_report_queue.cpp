// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/RSX/RSXReportQueue.h"

#include <random>
#include <vector>

// Labels wait in the queue for the occlusion reports before them instead of the RSX thread waiting
// for the GPU. The guest must still see a label only after those reports, and labels in order.
namespace
{
	struct entry
	{
		unsigned sink = 0; // 0: a query without a report yet
		bool is_label = false;
	};

	using queue = std::vector<entry>;

	void add_label(queue& q, unsigned id)
	{
		q.insert(rsx::reports::label_position(q), entry{id, true});
	}
}

TEST(RSXReportQueue, LabelFollowsClaimedReports)
{
	queue q{{1}, {2}};
	add_label(q, 3);

	ASSERT_EQ(q.size(), 3u);
	EXPECT_TRUE(q[2].is_label);
}

TEST(RSXReportQueue, LabelGoesBeforeUnclaimedQueries)
{
	// The writer stops at the first entry without a sink: a label behind it would never be released
	queue q{{1}, {0}, {0}};
	add_label(q, 2);

	ASSERT_EQ(q.size(), 4u);
	EXPECT_TRUE(q[1].is_label);
	EXPECT_EQ(q[2].sink, 0u);
}

TEST(RSXReportQueue, OldestReportSkipsLabels)
{
	// Waiting for a label when the query pool is empty frees no query
	queue q{{1, true}, {2, true}, {3}, {4}};
	EXPECT_EQ(rsx::reports::oldest_report(q)->sink, 3u);

	queue labels{{1, true}};
	EXPECT_EQ(rsx::reports::oldest_report(labels), labels.end());
}

TEST(RSXReportQueue, NothingClaimedMeansNoWait)
{
	EXPECT_FALSE(rsx::reports::has_claimed(queue{}));
	EXPECT_FALSE(rsx::reports::has_claimed(queue{{0}, {0}}));
	EXPECT_TRUE(rsx::reports::has_claimed(queue{{1}, {0}}));
}

TEST(RSXReportQueue, GuestSeesTheOrderOfTheFifo)
{
	std::mt19937 random(1);

	for (int round = 0; round < 2000; round++)
	{
		queue q;
		std::vector<unsigned> issued, seen;
		unsigned id = 0;

		const auto release = [&](std::size_t count)
		{
			while (count-- && !q.empty() && q.front().sink)
			{
				seen.push_back(q.front().sink);
				q.erase(q.begin());
			}
		};

		for (int step = 0; step < 40; step++)
		{
			switch (random() % 4)
			{
			case 0: // The query is cut by a flush: no report yet
				q.push_back({});
				break;
			case 1: // A report claims the open queries
				issued.push_back(++id);
				q.erase(std::remove_if(q.begin(), q.end(), [](const entry& e) { return !e.sink; }), q.end());
				q.push_back({id});
				break;
			case 2:
				issued.push_back(++id);
				add_label(q, id);
				break;
			default:
				release(random() % 3);
				break;
			}
		}

		release(q.size());
		ASSERT_EQ(seen, issued);
	}
}
