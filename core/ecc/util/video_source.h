// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "types.hpp"
#include <functional>

class video_source
{
public:
	video_source() {};
	virtual ~video_source() {};
	virtual void set_iso_path(const std::string& iso_path) = 0;
	virtual void set_video_path(const std::string& video_path, bool video_in_archive) = 0;
	virtual void set_audio_path(const std::string& audio_path, bool audio_in_archive) = 0;
	virtual void set_active(bool active) = 0;
	virtual bool get_active() const = 0;
	virtual bool has_new() const = 0;
	virtual void get_image(std::vector<u8>& data, int& w, int& h, int& ch, int& bpp) = 0;

	void set_update_callback(std::function<void()> callback)
	{
		m_update_callback = callback;
	}

protected:
	void notify_update()
	{
		if (m_update_callback)
		{
			m_update_callback();
		}
	}

private:
	std::function<void()> m_update_callback;
};
