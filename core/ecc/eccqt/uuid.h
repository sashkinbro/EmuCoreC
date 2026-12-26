// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

namespace gui
{
	namespace utils
	{
		std::string get_uuid_path();
		std::string make_uuid();
		std::string load_uuid();

		bool validate_uuid(const std::string& uuid);
		bool save_uuid(const std::string& uuid);
		bool create_new_uuid(std::string& uuid);

		void log_uuid();
	}
}
