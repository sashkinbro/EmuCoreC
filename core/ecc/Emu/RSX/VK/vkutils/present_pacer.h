// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

#include <algorithm>
#include <array>
#include <string>

namespace vk
{
	// Gives every frame of a steady game the same time on the screen.
	//
	// A 30 fps game on a 60 Hz screen has to hold each frame for two refreshes. Shown as soon as it is
	// ready, a frame that ends near a refresh lands before or after it by chance, and the frames take
	// one, two or three refreshes each. Asking for a particular refresh hides that much variance.
	//
	// All times are nanoseconds of the monotonic clock.
	class present_pacer
	{
	public:
		static constexpr u32 history = 32;       // Frames the rate is measured over
		static constexpr u32 slack_frames = 120; // Frames that must all be early to show them sooner

		struct request
		{
			u32 id = 0;
			u64 desired = 0; // 0: as soon as possible
		};

		void set_refresh(u64 ns)
		{
			// It is measured by the system and never the same twice
			const u64 change = ns > m_refresh ? ns - m_refresh : m_refresh - ns;

			if (change > m_refresh / 50)
			{
				*this = {};
				m_refresh = ns;
			}
		}

		// A frame is handed to the screen
		request on_present(u64 now)
		{
			const request asap{++m_id, 0};
			const u32 refreshes = m_refreshes = measure(now);

			// One refresh per frame leaves nothing to choose, and without a known refresh there is nothing to aim at
			if (refreshes < 2 || !m_phase)
			{
				m_target = 0;
				return asap;
			}

			const u64 earliest = align(now + m_refresh);
			const u64 latest = now + refreshes * m_refresh + m_refresh / 2;

			u64 target = m_target ? align(m_target + refreshes * m_refresh) : earliest;

			if (target < now + m_refresh / 2)
			{
				target = earliest;
			}

			// Never more than one frame waiting, or the renderer runs out of images
			while (target > latest)
			{
				target -= m_refresh;
			}

			m_target = target;

			// In the middle between two refreshes, away from the rounding of both
			return {m_id, target - m_refresh / 2};
		}

		// What became of an earlier frame. "spare" is how long it had been ready before the screen took it.
		void on_shown(u32 id, u64 desired, u64 actual, u64 spare)
		{
			if (!m_refresh)
			{
				return;
			}

			m_phase = actual;

			// Frames sent before the last correction say nothing about it
			if (!desired || !m_target || id <= m_corrected_at)
			{
				return;
			}

			if (actual > desired + m_refresh)
			{
				m_late++;
				correct(m_target + m_refresh);
				return;
			}

			m_min_spare = m_early_frames ? std::min(m_min_spare, spare) : spare;

			if (++m_early_frames >= slack_frames)
			{
				const bool can_be_sooner = m_min_spare > m_refresh + m_refresh / 2;
				m_early_frames = 0;

				if (can_be_sooner)
				{
					m_sooner++;
					correct(m_target - m_refresh);
				}
			}
		}

		std::string describe() const
		{
			return "refresh " + std::to_string(m_refresh / 1000) + " us, " + std::to_string(m_refreshes) + " per frame, " + std::to_string(m_late) + " late, " + std::to_string(m_sooner) + " sooner";
		}

	private:
		// Refreshes per frame, 0 if the rate is not steady
		u32 measure(u64 now)
		{
			const u64 interval = now - m_last_time;
			m_last_time = now;

			// A pause, a loading screen
			if (interval > 250'000'000)
			{
				m_count = 0;
				return 0;
			}

			m_intervals[m_count % history] = static_cast<u32>(interval);
			m_count = m_count == history * 2 - 1 ? history : m_count + 1;

			if (m_count < history || !m_refresh)
			{
				return 0;
			}

			// The middle half alone: one long frame must not hide the rate of all the others
			auto sorted = m_intervals;
			std::sort(sorted.begin(), sorted.end());

			u64 sum = 0;

			for (u32 i = history / 4; i < history * 3 / 4; i++)
			{
				sum += sorted[i];
			}

			const u64 period = sum / (history / 2);
			const u64 refreshes = (period + m_refresh / 2) / m_refresh;
			const u64 exact = refreshes * m_refresh;
			const u64 error = period > exact ? period - exact : exact - period;

			return refreshes && error * 10 < exact ? static_cast<u32>(refreshes) : 0;
		}

		// The refresh closest to this time
		u64 align(u64 time) const
		{
			const s64 distance = static_cast<s64>(time - m_phase);
			const s64 refresh = static_cast<s64>(m_refresh);
			const s64 half = distance < 0 ? -refresh / 2 : refresh / 2;
			return m_phase + static_cast<u64>((distance + half) / refresh * refresh);
		}

		void correct(u64 target)
		{
			m_target = target;
			m_corrected_at = m_id;
			m_early_frames = 0;
		}

		u64 m_refresh = 0;
		u32 m_refreshes = 0;
		u32 m_late = 0;
		u32 m_sooner = 0;
		u64 m_phase = 0;  // Any refresh that has happened
		u64 m_target = 0; // Refresh asked for by the last frame
		u32 m_id = 0;
		u32 m_corrected_at = 0;
		u32 m_early_frames = 0;
		u64 m_min_spare = 0;
		u32 m_count = 0;
		u64 m_last_time = 0;
		std::array<u32, history> m_intervals{};
	};
}
