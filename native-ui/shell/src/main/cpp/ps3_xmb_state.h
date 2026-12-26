// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace ps3xmb {

struct XmbSettings {
    int theme_style = 0;       // 0=Original (Silk 3.00+), 1=Classic (Lines), 2=Air Paint (01.p3t)
    int color_index = 0;       // 0=Original (Monthly Auto), 1..12=Jan..Dec
    int bg_mode = 0;           // 0=Original (Time-of-day), 1=Classic (Bright), 2=Dark
    int wave_mode = 0;         // 0=Normal, 1=Slow, 2=Static, 3=Off
    bool sparkles = true;
    bool key_tone = true;
    bool coldboot_sound = true;
    bool game_bgm = true;
    int date_format = 0;       // 0=DD/MM/YYYY, 1=MM/DD/YYYY, 2=YYYY/MM/DD
    bool time_24h = true;
    bool swap_confirm = false; // false=X Confirm / O Back, true=O Confirm / X Back
    int power_save_dim = 0;    // 0=Off, 1=2min, 2=5min, 3=10min
    int aspect_mode = 0;       // 0=Full Screen, 1=16:9, 2=4:3
    bool touch_controls = true;
    int language_index = 0;    // 0=Auto (System), 1..18=app languages
    int safe_area_pct = 100;   // 90..100
};

struct GameEntry {
    std::string title_id;
    std::string title;
    std::string version;
    std::string subtitle;
    std::string icon_path;
    std::string pic0_path;
    std::string pic1_path;
    std::string size_str;
    std::string updated_str;
    int parental_level = 0;
};

struct TrophyEntry {
    std::string name;
    std::string detail;
    std::string icon_path;
    std::string unlocked_str;
    int grade = 3; // 0=Plat, 1=Gold, 2=Silver, 3=Bronze
    bool hidden = false;
    bool unlocked = false;
};

struct TrophyGameEntry {
    std::string comm_id;
    std::string title;
    std::string icon_path;
    int plat = 0, gold = 0, silver = 0, bronze = 0;
    int unlocked = 0, total = 0;
    std::vector<TrophyEntry> trophies;
};

struct SaveDataEntry {
    std::string save_id;
    std::string title;
    std::string icon_path;
    std::string size_str;
    std::string date_str;
};

struct SaveStateEntry {
    std::string title_id;
    std::string game_title;
    std::string slot_label;
    std::string thumb_path;
    std::string size_str;
    std::string date_str;
    int slot = 0;
};

// Sound IDs mapped to system_plugin.rco WAVs + coldboot/gameboot in Kotlin Ps3XmbAudio
enum class SoundId : int {
    Cursor = 0,
    Decide = 1,
    Cancel = 2,
    Category = 3,
    Option = 4,
    Error = 5,
    SystemOk = 6,
    SystemNg = 7,
    Trophy = 8,
    Gameboot = 9,
};

enum class KeyCode : int {
    Up = 0,
    Down = 1,
    Left = 2,
    Right = 3,
    Confirm = 4,
    Back = 5,
    Options = 6,
    Power = 7,
};

}  // namespace ps3xmb
