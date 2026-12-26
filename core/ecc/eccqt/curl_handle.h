// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <array>

#include <curl/curl.h>

namespace ecc::curl
{
inline bool g_curl_verbose = false;

class curl_handle
{
public:
	explicit curl_handle();
	~curl_handle();

	CURL* get_curl() const;

	operator CURL*() const
	{
		return get_curl();
	}

	void reset_error_buffer();
	std::string get_verbose_error(CURLcode code) const;

private:
	CURL* m_curl = nullptr;
	bool m_uses_error_buffer = false;
	std::array<char, CURL_ERROR_SIZE> m_error_buffer {};
};

}
