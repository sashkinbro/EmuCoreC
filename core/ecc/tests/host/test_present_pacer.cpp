// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/RSX/VK/vkutils/present_pacer.h"

#include <deque>
#include <vector>

namespace
{
	constexpr u64 ms = 1'000'000;
	constexpr u64 refresh = 16'666'667;
	constexpr u64 origin = 5'000 * ms;

	// A screen that takes a frame at the first refresh after it is both ready and due
	struct screen
	{
		vk::present_pacer pacer;
		std::deque<std::array<u64, 4>> reports;
		std::vector<u64> shown;
		std::vector<u64> desired;
		bool paced = true;

		void frame(u64 submit, u64 render_time)
		{
			// Reports come back a few frames late
			while (reports.size() > 4)
			{
				const auto [id, want, actual, spare] = reports.front();
				reports.pop_front();
				pacer.on_shown(static_cast<u32>(id), want, actual, spare);
			}

			const auto req = pacer.on_present(submit);
			const u64 want = paced ? req.desired : 0;
			const u64 ready = submit + render_time;
			u64 at = std::max(ready, want);
			at = origin + (at - origin + refresh - 1) / refresh * refresh;

			if (!shown.empty() && at <= shown.back())
			{
				at = shown.back() + refresh;
			}

			shown.push_back(at);
			desired.push_back(req.desired);
			reports.push_back({req.id, want, at, at - ready});
		}

		// Frames that stayed on the screen for another time than most, after the start
		u32 uneven(u32 refreshes, u32 skip) const
		{
			u32 result = 0;

			for (usz i = skip; i < shown.size(); i++)
			{
				result += (shown[i] - shown[i - 1] + refresh / 2) / refresh != refreshes;
			}

			return result;
		}
	};

	// 30 fps with frames that end right around a refresh
	void play(screen& s, u32 frames, u64 jitter = 6 * ms)
	{
		u32 seed = 1;

		for (u32 i = 0; i < frames; i++)
		{
			seed = seed * 1103515245 + 12345;
			s.frame(origin + 10 * ms + i * 2 * refresh, 4 * ms + (seed >> 8) % jitter);
		}
	}
}

TEST(PresentPacer, HoldsEveryFrameForTheSameTime)
{
	screen direct;
	direct.pacer.set_refresh(refresh);
	direct.paced = false;
	play(direct, 600);

	screen paced;
	paced.pacer.set_refresh(refresh);
	play(paced, 600);

	EXPECT_GT(direct.uneven(2, 100), 100u) << "the test no longer has the problem it is about";
	EXPECT_LE(paced.uneven(2, 100), 4u);
}

// 28 fps on average: a game at 30 fps with a long frame now and then
TEST(PresentPacer, ALongFrameDoesNotStopThePacing)
{
	screen direct, paced;
	direct.paced = false;

	for (screen* s : {&direct, &paced})
	{
		s->pacer.set_refresh(refresh);
		u64 now = origin + 10 * ms;
		u32 seed = 1;

		for (u32 i = 0; i < 600; i++, now += (i % 20 ? 2 : 4) * refresh)
		{
			seed = seed * 1103515245 + 12345;
			s->frame(now, 4 * ms + (seed >> 8) % (6 * ms));
		}
	}

	// The long frames themselves are 30, with one after each to catch up at most
	EXPECT_GT(direct.uneven(2, 100), 150u);
	EXPECT_LE(paced.uneven(2, 100), 60u);
}

TEST(PresentPacer, NeverQueuesMoreThanOneFrame)
{
	screen s;
	s.pacer.set_refresh(refresh);
	play(s, 600, 20 * ms);

	for (usz i = 0; i < s.desired.size(); i++)
	{
		const u64 submit = origin + 10 * ms + i * 2 * refresh;
		EXPECT_LE(s.desired[i], submit + 2 * refresh + refresh / 2) << i;
	}
}

TEST(PresentPacer, LeavesAnUnsteadyGameAlone)
{
	screen s;
	s.pacer.set_refresh(refresh);

	// 40 fps on a 60 Hz screen
	for (u32 i = 0; i < 200; i++)
	{
		s.frame(origin + i * 25 * ms, 5 * ms);
	}

	for (u64 want : s.desired)
	{
		EXPECT_EQ(want, 0u);
	}
}

TEST(PresentPacer, LeavesAFullRateGameAlone)
{
	screen s;
	s.pacer.set_refresh(refresh);

	for (u32 i = 0; i < 200; i++)
	{
		s.frame(origin + i * refresh, 5 * ms);
	}

	for (u64 want : s.desired)
	{
		EXPECT_EQ(want, 0u);
	}
}

TEST(PresentPacer, StartsOverAfterAPause)
{
	vk::present_pacer pacer;
	pacer.set_refresh(refresh);
	u64 now = origin;
	u64 want = 0;

	for (u32 i = 0; i < 100; i++, now += 2 * refresh)
	{
		const auto req = pacer.on_present(now);
		pacer.on_shown(req.id, req.desired, origin + (now - origin) / refresh * refresh, 0);
		want = req.desired;
	}

	EXPECT_NE(want, 0u);
	EXPECT_EQ(pacer.on_present(now + 2'000 * ms).desired, 0u);
}

// Half of the frames had no request because of this
TEST(PresentPacer, TheMeasuredRefreshIsNeverTheSame)
{
	screen s;
	s.pacer.set_refresh(refresh);

	for (u32 i = 0; i < 300; i++)
	{
		if (i % 10 == 0)
		{
			s.pacer.set_refresh(refresh - 2'000 + i * 10);
		}

		s.frame(origin + 10 * ms + i * 2 * refresh, 5 * ms);
	}

	for (usz i = 50; i < s.desired.size(); i++)
	{
		EXPECT_NE(s.desired[i], 0u) << i;
	}

	// Another screen
	s.pacer.set_refresh(refresh / 2);
	EXPECT_EQ(s.pacer.on_present(origin + 700 * refresh).desired, 0u);
}

TEST(PresentPacer, UnknownRefreshRateMeansNoRequests)
{
	vk::present_pacer pacer;

	for (u32 i = 0; i < 100; i++)
	{
		const auto req = pacer.on_present(origin + i * 2 * refresh);
		EXPECT_EQ(req.desired, 0u);
		pacer.on_shown(req.id, 0, origin + i * 2 * refresh, 0);
	}
}
