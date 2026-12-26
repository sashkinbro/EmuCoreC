// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "ecc_version.h"
#include "git-version.h"
#include "Utilities/StrUtil.h"

namespace ecc
{
	std::string_view get_branch()
	{
		return ECC_GIT_BRANCH;
	}

	std::string_view get_full_branch()
	{
		return ECC_GIT_FULL_BRANCH;
	}

	std::pair<std::string, std::string> get_commit_and_hash()
	{
		auto commit_and_hash = fmt::split(ECC_GIT_VERSION, {"-"});
		if (commit_and_hash.size() != 2)
			return std::make_pair("0", "00000000");

		return std::make_pair(std::move(commit_and_hash[0]), std::move(commit_and_hash[1]));
	}

	const utils::version& get_version()
	{
		// ECC has its own version line, started at 0.3
		static constexpr utils::version version{ 0, 3, 0, utils::version_type::release, 1, ECC_GIT_VERSION };
		return version;
	}

	std::string get_version_and_branch()
	{
		// Add branch and commit hash to version on frame unless it's master.
		if (ecc::get_branch() != "master"sv && ecc::get_branch() != "HEAD"sv)
		{
			return get_verbose_version();
		}

		// Get version by substringing VersionNumber-buildnumber-commithash to get just the part before the dash
		std::string version = ecc::get_version().to_string();

		const auto last_minus = version.find_last_of('-');
		version = version.substr(0, last_minus);

		return version;
	}

	std::string get_verbose_version()
	{
		std::string version = fmt::format("%s | %s", ecc::get_version().to_string(), get_branch());
		if (is_local_build())
		{
			fmt::append(version, " | local_build");
		}
		return version;
	}

	bool is_release_build()
	{
		static constexpr bool is_release_build = std::string_view(ECC_GIT_FULL_BRANCH) == "sashkinbro/EmuCoreC/master"sv;
		return is_release_build;
	}

	bool is_local_build()
	{
		static constexpr bool is_local_build = std::string_view(ECC_GIT_FULL_BRANCH) == "local_build"sv;
		return is_local_build;
	}
}
