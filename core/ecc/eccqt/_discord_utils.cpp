// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#ifdef WITH_DISCORD_RPC
#include "_discord_utils.h"
#include "discord_rpc.h"

#include <string>
#include <ctime>

namespace discord
{
	void initialize(const std::string& application_id)
	{
		DiscordEventHandlers handlers = {};
		Discord_Initialize(application_id.c_str(), &handlers, 1, nullptr);
	}

	void shutdown()
	{
		Discord_Shutdown();
	}

	void update_presence(const std::string& state, const std::string& details, bool reset_timer)
	{
		DiscordRichPresence discordPresence = {};
		discordPresence.details = details.c_str();
		discordPresence.state = state.c_str();
		discordPresence.largeImageKey = "ecc_logo";
		discordPresence.largeImageText = "ECC is the world's first PlayStation 3 emulator.";

		if (reset_timer)
		{
			discordPresence.startTimestamp = std::time(nullptr);
		}

		Discord_UpdatePresence(&discordPresence);
	}
}
#endif
