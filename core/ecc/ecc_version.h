// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once
#include <string>
#include <Utilities/version.h>

namespace ecc
{
	std::string_view get_branch();
	std::string_view get_full_branch();
	std::pair<std::string, std::string> get_commit_and_hash();
	const ::utils::version& get_version();
	std::string get_version_and_branch();
	std::string get_verbose_version();
	bool is_release_build();
	bool is_local_build();
}
