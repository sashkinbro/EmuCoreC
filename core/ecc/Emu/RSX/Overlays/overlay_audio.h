// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/video_source.h"

namespace rsx
{
	namespace overlays
	{
		class audio_player
		{
		public:
			audio_player(const std::string& audio_path, bool audio_in_archive, const std::string& iso_path);
			~audio_player() = default;

			void set_active(bool active);

		private:
			void init_audio(const std::string& audio_path, bool audio_in_archive, const std::string& iso_path);

			std::unique_ptr<video_source> m_video_source;
		};
	}
}
