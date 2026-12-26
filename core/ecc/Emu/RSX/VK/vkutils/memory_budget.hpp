// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

namespace vk
{
	template <typename Budgets>
	float maximum_budget_usage(const Budgets& budgets)
	{
		float max_usage = 0.f;
		for (const auto& info : budgets)
		{
			if (!info.budget) continue;
			const float usage = (info.usage * 100.f) / info.budget;
			if (usage > max_usage) max_usage = usage;
		}
		return max_usage;
	}
}
