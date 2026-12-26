// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "ps3_xmb_renderer.h"

#include <android/log.h>
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <ctime>
#include <filesystem>
#include <future>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "Ps3Xmb", __VA_ARGS__)

namespace fs = std::filesystem;

namespace ps3xmb {

namespace {

constexpr float kPI = 3.14159265f;
constexpr float kRefW = 1494.0f;
constexpr float kRefH = 840.0f;
constexpr size_t kMaxExtTextures = 48;

// Setting IDs
enum SettingId {
    SET_THEME_STYLE = 1,
    SET_COLOR = 2,
    SET_BG_MODE = 3,
    SET_WAVE_MODE = 4,
    SET_SPARKLES = 5,
    SET_KEY_TONE = 6,
    SET_COLDBOOT_SND = 7,
    SET_GAME_BGM = 8,
    SET_DATE_FMT = 9,
    SET_TIME_24H = 10,
    SET_CONFIRM_BTN = 11,
    SET_POWER_DIM = 12,
    SET_ASPECT = 13,
    SET_TOUCH_CTRL = 14,
    SET_LANGUAGE = 15,
    SET_SAFE_AREA = 16,
    SET_SYS_INFO = 100,
    SET_RESTORE = 101,
    SET_FW_UPDATE = 102,
};

// Settings groups
enum SettingGroup {
    GRP_SYSTEM = 0,
    GRP_THEME = 1,
    GRP_SOUND = 2,
    GRP_DISPLAY = 3,
    GRP_DATETIME = 4,
    GRP_POWERSAVE = 5,
    GRP_VIDEO = 6,
    GRP_GAME = 7,
};

static const char* kLangNames[19] = {
    "Auto (System)", "English", "Русский", "Українська", "Español", "Français",
    "Deutsch", "Português", "中文 (简体)", "हिन्दी", "Italiano", "Türkçe",
    "العربية", "Čeština", "Polski", "日本語", "한국어", "Bahasa Indonesia", "فارسی"
};

float ease_exp(float cur, float target, float dt, float tau = 0.055f) {
    float a = 1.0f - std::exp(-dt / tau);
    float v = cur + (target - cur) * a;
    return (std::fabs(v - target) < 0.0005f) ? target : v;
}

float smoothstep(float a, float b, float x) {
    float t = std::clamp((x - a) / (b - a), 0.0f, 1.0f);
    return t * t * (3.0f - 2.0f * t);
}

}  // namespace

std::string Ps3XmbRenderer::tr(const std::string& key, const std::string& fallback) const {
    auto it = strings_.find(key);
    if (it != strings_.end() && !it->second.empty()) return it->second;
    return fallback;
}

bool Ps3XmbRenderer::init(const std::string& resource_root) {
    std::lock_guard<std::mutex> lock(mutex_);
    resource_root_ = resource_root;
    if (!batch_.init()) return false;
    if (!wave_.init(resource_root)) return false;
    if (!text_.init(resource_root)) return false;
    load_textures();
    rebuild_categories();
    initialized_ = true;
    LOGI("Ps3XmbRenderer initialized with %zu textures", pack_tex_.size());
    return true;
}

void Ps3XmbRenderer::shutdown() {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& kv : pack_tex_) destroy_texture(kv.second);
    pack_tex_.clear();
    for (auto& kv : ext_tex_) destroy_texture(kv.second);
    ext_tex_.clear();
    ext_lru_.clear();
    text_.shutdown();
    wave_.shutdown();
    batch_.shutdown();
    initialized_ = false;
}

void Ps3XmbRenderer::load_textures() {
    struct TexSpec { std::string key; std::string rel; };
    std::vector<TexSpec> specs;

    // 70 crisp normal-mapped icons from icontex.qrc
    for (int i = 1; i <= 70; ++i) {
        std::string n = std::to_string(i) + "n";
        specs.push_back({"icontex/" + n, "images/icontex/" + n + ".png"});
    }
    // Air Paint (01.p3t) category/setting icons
    const char* theme_icons[] = {
        "icon_user", "icon_setting", "icon_photo", "icon_music", "icon_video",
        "icon_game", "icon_network", "icon_friend", "icon_trophy", "icon_savedata",
        "icon_theme_setting", "icon_sound_setting", "icon_display_setting",
        "icon_datetime_setting", "icon_powersave_setting", "icon_system_setting",
        "icon_update", "icon_game_setting", "icon_music_setting", "icon_gamedata",
        "icon_poweroff", "icon_browser", "icon_inet_search", "icon_onlinemanual",
        "icon_newuser", "icon_setting_item", "icon_security_setting", "icon_network_setting",
    };
    for (const char* nm : theme_icons) {
        specs.push_back({std::string("theme/") + nm, std::string("images/theme/") + nm + ".png"});
    }
    // System / Chrome / Trophy / Buttons / Battery
    const char* extra[][2] = {
        {"psn", "images/xmb_plugin_normal/tex_psn.png"},
        {"busy", "images/system_plugin/tex_busy.png"},
        {"battery", "images/impose_plugin/tex_battery.png"},
        {"charge", "images/impose_plugin/tex_charge_arrow.png"},
        {"cross", "images/system_plugin/tex_cross.png"},
        {"circle", "images/system_plugin/tex_circle.png"},
        {"triangle", "images/system_plugin/tex_triangle.png"},
        {"square", "images/system_plugin/tex_rectangle.png"},
        {"arrow_left", "images/system_plugin/tex_arrow_left.png"},
        {"arrow_right", "images/system_plugin/tex_arrow_right.png"},
        {"arrow_up", "images/system_plugin/tex_arrow_up.png"},
        {"arrow_down", "images/system_plugin/tex_arrow_down.png"},
        {"trophy_default", "images/explore_plugin_full/trophy_tex_default.png"},
        {"trophy_plat", "images/explore_plugin_full/trophy128_tex_grade_platinum.png"},
        {"trophy_gold", "images/explore_plugin_full/trophy128_tex_grade_gold.png"},
        {"trophy_silver", "images/explore_plugin_full/trophy128_tex_grade_silver.png"},
        {"trophy_bronze", "images/explore_plugin_full/trophy128_tex_grade_bronze.png"},
        {"trophy_hidden", "images/explore_plugin_full/trophy128_tex_grade_hidden.png"},
        {"trophy_lock", "images/explore_plugin_full/trophy128_tex_grade_lock.png"},
        {"game_default", "images/explore_plugin_full/game_tex_default_ps3.png"},
        {"ps3_logo", "images/explore_category_game/item_tex_ps3logo.png"},
        {"savedata_default", "images/explore_plugin_full/ps3sd_tex_default.png"},
        {"folder", "images/explore_category_game/item_tex_plain_folder.png"},
        {"opt_bg", "images/system_plugin/tex_optionmenu_bg.png"},
        {"opt_line", "images/system_plugin/tex_optionmenu_line.png"},
        {"infobar", "images/system_plugin/tex_infobar.png"},
        {"dialog_bg", "images/system_plugin/tex_common_dialog.png"},
        {"msg_bar", "images/system_plugin/tex_msgdialog_bar.png"},
        {"line", "images/system_plugin/tex_line.png"},
        {"notif_bg", "images/system_plugin/tex_notification.png"},
        {"notif_info", "images/system_plugin/tex_notification_info.png"},
        {"texenv", "effects/texenv.png"},
        {"sysconf_datetime", "images/explore_category_sysconf/tex_datetime.png"},
        {"item_trophy", "images/explore_plugin_full/item_tex_trophy.png"},
        {"item_ps3util", "images/explore_category_game/item_tex_ps3util.png"},
        {"user_power_off", "images/explore_category_user/tex_power_off.png"},
    };
    for (auto& e : extra) {
        specs.push_back({e[0], e[1]});
    }

    // Parallel CPU decode, sequential GL upload (fast startup on multi-core phones!)
    struct Decoded { std::string key; int w = 0, h = 0; std::vector<uint8_t> rgba; };
    std::vector<std::future<Decoded>> futs;
    futs.reserve(specs.size());
    for (const auto& s : specs) {
        std::string full = resource_root_ + "/" + s.rel;
        std::string key = s.key;
        futs.push_back(std::async(std::launch::async, [full, key]() {
            Decoded d;
            d.key = key;
            load_png_rgba(full, d.w, d.h, d.rgba);
            return d;
        }));
    }
    for (auto& f : futs) {
        Decoded d = f.get();
        if (d.w > 0 && d.h > 0 && !d.rgba.empty()) {
            const bool use_mips = (d.key != "texenv");
            pack_tex_[d.key] = upload_rgba_texture(d.w, d.h, d.rgba.data(), true, use_mips);
        }
    }
    const auto& env = get_icon_tex("texenv");
    batch_.set_icon_env_tex(env.valid() ? env.id : 0);
}

const Texture& Ps3XmbRenderer::get_icon_tex(const std::string& name) {
    static const Texture kEmpty{};
    auto it = pack_tex_.find(name);
    return (it != pack_tex_.end()) ? it->second : kEmpty;
}

const Texture& Ps3XmbRenderer::get_ext_tex(const std::string& path) {
    static const Texture kEmpty{};
    if (path.empty()) return kEmpty;
    auto it = ext_tex_.find(path);
    if (it != ext_tex_.end()) return it->second;

    int w = 0, h = 0;
    std::vector<uint8_t> rgba;
    if (!load_png_rgba(path, w, h, rgba)) {
        ext_tex_[path] = kEmpty;
        return kEmpty;
    }
    if (ext_lru_.size() >= kMaxExtTextures) {
        std::string old = ext_lru_.front();
        ext_lru_.erase(ext_lru_.begin());
        auto oit = ext_tex_.find(old);
        if (oit != ext_tex_.end()) {
            destroy_texture(oit->second);
            ext_tex_.erase(oit);
        }
    }
    Texture tex = upload_rgba_texture(w, h, rgba.data(), true, true);
    ext_lru_.push_back(path);
    return ext_tex_.emplace(path, tex).first->second;
}

void Ps3XmbRenderer::apply_viewport() {
    float surf_aspect = static_cast<float>(surf_w_) / static_cast<float>(std::max(1, surf_h_));
    if (settings_.aspect_mode == 1) {
        // 16:9
        float target = 16.0f / 9.0f;
        if (surf_aspect > target) {
            vp_h_ = surf_h_;
            vp_w_ = static_cast<int>(std::lround(surf_h_ * target));
        } else {
            vp_w_ = surf_w_;
            vp_h_ = static_cast<int>(std::lround(surf_w_ / target));
        }
    } else if (settings_.aspect_mode == 2) {
        // 4:3
        float target = 4.0f / 3.0f;
        if (surf_aspect > target) {
            vp_h_ = surf_h_;
            vp_w_ = static_cast<int>(std::lround(surf_h_ * target));
        } else {
            vp_w_ = surf_w_;
            vp_h_ = static_cast<int>(std::lround(surf_w_ / target));
        }
    } else {
        vp_w_ = surf_w_;
        vp_h_ = surf_h_;
    }
    vp_x_ = (surf_w_ - vp_w_) / 2;
    vp_y_ = (surf_h_ - vp_h_) / 2;
    float aspect = static_cast<float>(vp_w_) / static_cast<float>(std::max(1, vp_h_));
    if (aspect >= kRefW / kRefH) {
        // Widescreen phones & handhelds (16:9, 19.5:9, 20:9, 21:9): bold readable 840p scale, wider horizontal canvas
        logical_h_ = kRefH;
        logical_w_ = std::clamp(kRefH * aspect, kRefW, 1980.0f);
    } else {
        // Narrower tablets (16:10, 3:2, 4:3): preserve horizontal category room and expand vertically
        logical_w_ = kRefW;
        logical_h_ = std::clamp(kRefW / aspect, kRefH, 1140.0f);
    }
    float sx = (vp_w_ > 0) ? (logical_w_ / static_cast<float>(vp_w_)) : 1.0f;
    float sy = (vp_h_ > 0) ? (logical_h_ / static_cast<float>(vp_h_)) : 1.0f;
    safe_l_ = std::max(0.0f, safe_l_px_ - static_cast<float>(vp_x_)) * sx;
    safe_t_ = std::max(0.0f, safe_t_px_ - static_cast<float>(vp_y_)) * sy;
    safe_r_ = std::max(0.0f, safe_r_px_ - static_cast<float>(surf_w_ - vp_x_ - vp_w_)) * sx;
    safe_b_ = std::max(0.0f, safe_b_px_ - static_cast<float>(surf_h_ - vp_y_ - vp_h_)) * sy;
    vp_dirty_ = false;
}

void Ps3XmbRenderer::resize(int width, int height) {
    std::lock_guard<std::mutex> lock(mutex_);
    surf_w_ = std::max(1, width);
    surf_h_ = std::max(1, height);
    apply_viewport();
    glViewport(vp_x_, vp_y_, vp_w_, vp_h_);
}

void Ps3XmbRenderer::set_safe_area(float left_px, float top_px, float right_px, float bottom_px) {
    std::lock_guard<std::mutex> lock(mutex_);
    safe_l_px_ = left_px;
    safe_t_px_ = top_px;
    safe_r_px_ = right_px;
    safe_b_px_ = bottom_px;
    vp_dirty_ = true;
}

void Ps3XmbRenderer::rebuild_categories() {
    categories_.clear();

    // 1. Users
    {
        Category c;
        c.key = "users"; c.label = tr("cat_users", "Users");
        c.icontex = "icontex/1n"; c.theme_icon = "theme/icon_user";
        c.items.push_back({"exit_ps3", tr("exit_ps3_mode", "Exit PS3 Mode"), tr("exit_ps3_sub", "Return to EmuCoreC Library"), "icontex/55n", "theme/icon_poweroff", "", 3, 1});
        c.items.push_back({"user_active", user_name_, tr("user_active_sub", "Active User"), "icontex/45n", "theme/icon_user", "", 3, 2});
        categories_.push_back(std::move(c));
    }

    // 2. Settings
    {
        Category c;
        c.key = "settings"; c.label = tr("cat_settings", "Settings");
        c.icontex = "icontex/2n"; c.theme_icon = "theme/icon_setting";
        c.items.push_back({"set_update", tr("set_update", "System Update"), "", "icontex/9n", "theme/icon_update", "", 3, 10});
        c.items.push_back({"set_game", tr("set_game", "Game Settings"), "", "icontex/14n", "theme/icon_game_setting", "", 2, GRP_GAME});
        c.items.push_back({"set_video", tr("set_video", "Video Settings"), "", "icontex/10n", "theme/icon_bdvd_setting", "", 2, GRP_VIDEO});
        c.items.push_back({"set_music", tr("set_music", "Music Settings"), "", "icontex/12n", "theme/icon_music_setting", "", 2, GRP_SOUND});
        c.items.push_back({"set_theme", tr("set_theme", "Theme Settings"), "", "icontex/24n", "theme/icon_theme_setting", "", 2, GRP_THEME});
        c.items.push_back({"set_datetime", tr("set_datetime", "Date and Time Settings"), "", "icontex/15n", "theme/icon_datetime_setting", "", 2, GRP_DATETIME});
        c.items.push_back({"set_power", tr("set_power", "Power Save Settings"), "", "icontex/57n", "theme/icon_powersave_setting", "", 2, GRP_POWERSAVE});
        c.items.push_back({"set_display", tr("set_display", "Display Settings"), "", "icontex/17n", "theme/icon_display_setting", "", 2, GRP_DISPLAY});
        c.items.push_back({"set_sound", tr("set_sound", "Sound Settings"), "", "icontex/18n", "theme/icon_sound_setting", "", 2, GRP_SOUND});
        c.items.push_back({"set_system", tr("set_system", "System Settings"), "", "icontex/13n", "theme/icon_system_setting", "", 2, GRP_SYSTEM});
        categories_.push_back(std::move(c));
    }

    // 3. Photo
    {
        Category c;
        c.key = "photo"; c.label = tr("cat_photo", "Photo");
        c.icontex = "icontex/3n"; c.theme_icon = "theme/icon_photo";
        c.items.push_back({"photo_empty", tr("no_images", "There are no images."), "", "icontex/3n", "theme/icon_photo", "", 3, 20});
        categories_.push_back(std::move(c));
    }

    // 4. Music
    {
        Category c;
        c.key = "music"; c.label = tr("cat_music", "Music");
        c.icontex = "icontex/4n"; c.theme_icon = "theme/icon_music";
        c.items.push_back({"music_empty", tr("no_tracks", "There are no tracks."), "", "icontex/4n", "theme/icon_music", "", 3, 21});
        categories_.push_back(std::move(c));
    }

    // 5. Video
    {
        Category c;
        c.key = "video"; c.label = tr("cat_video", "Video");
        c.icontex = "icontex/5n"; c.theme_icon = "theme/icon_video";
        c.items.push_back({"video_empty", tr("no_videos", "There are no videos."), "", "icontex/5n", "theme/icon_video", "", 3, 22});
        categories_.push_back(std::move(c));
    }

    // 6. Game (default focused category on PS3!)
    {
        Category c;
        c.key = "game"; c.label = tr("cat_game", "Game");
        c.icontex = "icontex/6n"; c.theme_icon = "theme/icon_game";
        c.items.push_back({"game_data", tr("game_data_util", "Game Data Utility"), "", "icontex/50n", "theme/icon_gamedata", "", 3, 30});
        c.items.push_back({"savedata", tr("savedata_util", "Saved Data Utility (PS3)"), "", "icontex/49n", "theme/icon_savedata", "", 3, 31});
        c.items.push_back({"savestates", tr("quick_saves", "Quick Saves"), "", "icontex/65n", "theme/icon_savedata", "", 3, 32});
        c.items.push_back({"trophies", tr("trophy_collection", "Trophy Collection"), "", "icontex/40n", "theme/icon_trophy", "", 3, 33});
        c.items.push_back({"pkg_mgr", tr("package_manager", "Package Manager"), "", "icontex/62n", "theme/icon_gamedata", "", 3, 34});
        for (size_t i = 0; i < games_.size(); ++i) {
            const auto& g = games_[i];
            c.items.push_back({g.title_id, g.title, g.subtitle, "game_default", "theme/icon_game", g.icon_path, 1, static_cast<int>(i)});
        }
        categories_.push_back(std::move(c));
    }

    // 7. Network
    {
        Category c;
        c.key = "network"; c.label = tr("cat_network", "Network");
        c.icontex = "icontex/7n"; c.theme_icon = "theme/icon_network";
        c.items.push_back({"net_manual", tr("online_manuals", "Online Instruction Manuals"), "", "icontex/48n", "theme/icon_onlinemanual", "", 3, 40});
        c.items.push_back({"net_browser", tr("internet_browser", "Internet Browser"), "", "icontex/7n", "theme/icon_browser", "", 3, 41});
        c.items.push_back({"net_search", tr("internet_search", "Internet Search"), "", "icontex/56n", "theme/icon_inet_search", "", 3, 42});
        categories_.push_back(std::move(c));
    }

    // 8. PlayStation™Network
    {
        Category c;
        c.key = "psn"; c.label = tr("cat_psn", "PSN");
        c.icontex = "psn"; c.theme_icon = "psn";
        c.items.push_back({"psn_info", tr("psn_notice", "Account Status"), "", "psn", "psn", "", 3, 50});
        categories_.push_back(std::move(c));
    }

    // 9. Friends
    {
        Category c;
        c.key = "friends"; c.label = tr("cat_friends", "Friends");
        c.icontex = "icontex/8n"; c.theme_icon = "theme/icon_friend";
        c.items.push_back({"friends_info", tr("friends_notice", "Community"), "", "icontex/60n", "theme/icon_friend", "", 3, 60});
        categories_.push_back(std::move(c));
    }

    if (cat_item_idx_.size() != categories_.size()) {
        cat_item_idx_.assign(categories_.size(), 0);
        // Default Game column lands on first game if installed
        if (categories_.size() > 5 && !games_.empty()) {
            cat_item_idx_[5] = 5;
        }
    }
    for (size_t i = 0; i < categories_.size(); ++i) {
        if (categories_[i].items.empty()) cat_item_idx_[i] = 0;
        else cat_item_idx_[i] = std::clamp(cat_item_idx_[i], 0, static_cast<int>(categories_[i].items.size()) - 1);
    }
    cur_cat_ = std::clamp(cur_cat_, 0, static_cast<int>(categories_.size()) - 1);
}

void Ps3XmbRenderer::build_settings_sub(int group_id) {
    sub_group_ = group_id;
    sub_rows_.clear();
    sub_idx_ = 0;
    anim_sub_ = 0.0f;

    std::string on = tr("opt_on", "On");
    std::string off = tr("opt_off", "Off");

    if (group_id == GRP_THEME) {
        sub_rows_.push_back({SET_THEME_STYLE, tr("set_theme_style", "Theme"),
            {tr("theme_original", "Original"), tr("theme_classic", "Classic"), tr("theme_airpaint", "Air Paint")},
            settings_.theme_style});
        sub_rows_.push_back({SET_COLOR, tr("set_color", "Color"),
            {tr("color_auto", "Original (Month)"),
             tr("month_jan", "January"), tr("month_feb", "February"), tr("month_mar", "March"),
             tr("month_apr", "April"), tr("month_may", "May"), tr("month_jun", "June"),
             tr("month_jul", "July"), tr("month_aug", "August"), tr("month_sep", "September"),
             tr("month_oct", "October"), tr("month_nov", "November"), tr("month_dec", "December")},
            settings_.color_index});
        sub_rows_.push_back({SET_BG_MODE, tr("set_background", "Background"),
            {tr("bg_original", "Original"), tr("bg_classic", "Classic"), tr("bg_dark", "Dark")},
            settings_.bg_mode});
        sub_rows_.push_back({SET_WAVE_MODE, tr("set_wave", "Wave Animation"),
            {tr("wave_normal", "Normal"), tr("wave_slow", "Slow"), tr("wave_static", "Static"), off},
            settings_.wave_mode});
        sub_rows_.push_back({SET_SPARKLES, tr("set_sparkles", "Sparkles"), {off, on}, settings_.sparkles ? 1 : 0});
    } else if (group_id == GRP_SOUND) {
        sub_rows_.push_back({SET_KEY_TONE, tr("set_key_tone", "Key Tone"), {off, on}, settings_.key_tone ? 1 : 0});
        sub_rows_.push_back({SET_COLDBOOT_SND, tr("set_coldboot_sound", "Startup Sound"), {off, on}, settings_.coldboot_sound ? 1 : 0});
        sub_rows_.push_back({SET_GAME_BGM, tr("set_game_bgm", "Game Music Preview"), {off, on}, settings_.game_bgm ? 1 : 0});
    } else if (group_id == GRP_DISPLAY || group_id == GRP_VIDEO) {
        sub_rows_.push_back({SET_ASPECT, tr("set_aspect", "Aspect Ratio"),
            {tr("opt_full", "Full Screen"), "16:9", "4:3"}, settings_.aspect_mode});
        sub_rows_.push_back({SET_TOUCH_CTRL, tr("set_touch_controls", "Touch Controls"), {off, on}, settings_.touch_controls ? 1 : 0});
        sub_rows_.push_back({SET_SAFE_AREA, tr("set_safe_area", "Display Area"),
            {"90%", "92%", "94%", "96%", "98%", "100%"}, (std::clamp(settings_.safe_area_pct, 90, 100) - 90) / 2});
    } else if (group_id == GRP_DATETIME) {
        sub_rows_.push_back({SET_DATE_FMT, tr("set_date_fmt", "Date Format"),
            {"DD/MM/YYYY", "MM/DD/YYYY", "YYYY/MM/DD"}, settings_.date_format});
        sub_rows_.push_back({SET_TIME_24H, tr("set_time_fmt", "Time Format"),
            {"12-Hour", "24-Hour"}, settings_.time_24h ? 1 : 0});
    } else if (group_id == GRP_POWERSAVE) {
        sub_rows_.push_back({SET_POWER_DIM, tr("set_auto_dim", "Auto-Dim Screen"),
            {off, "2 min", "5 min", "10 min"}, settings_.power_save_dim});
    } else {
        // System Settings (and Game Settings)
        std::vector<std::string> langs(kLangNames, kLangNames + 19);
        langs[0] = tr("lang_auto", "Auto (System)");
        sub_rows_.push_back({SET_LANGUAGE, tr("set_language", "System Language"), langs, std::clamp(settings_.language_index, 0, 18)});
        sub_rows_.push_back({SET_CONFIRM_BTN, tr("set_confirm_btn", "Confirm Button"),
            {tr("btn_cross", "Cross (X)"), tr("btn_circle", "Circle (O)")}, settings_.swap_confirm ? 1 : 0});
        sub_rows_.push_back({SET_SYS_INFO, tr("set_sys_info", "System Information"), {}, 0, true});
        sub_rows_.push_back({SET_FW_UPDATE, tr("set_update", "System Update"), {}, 0, true});
        sub_rows_.push_back({SET_RESTORE, tr("set_restore", "Restore Default Settings"), {}, 0, true});
    }
}

void Ps3XmbRenderer::apply_setting_value(int id, int v) {
    switch (id) {
        case SET_THEME_STYLE:  settings_.theme_style = std::clamp(v, 0, 2); break;
        case SET_COLOR:        settings_.color_index = std::clamp(v, 0, 12); break;
        case SET_BG_MODE:      settings_.bg_mode = std::clamp(v, 0, 2); break;
        case SET_WAVE_MODE:    settings_.wave_mode = std::clamp(v, 0, 3); break;
        case SET_SPARKLES:     settings_.sparkles = (v != 0); break;
        case SET_KEY_TONE:     settings_.key_tone = (v != 0); break;
        case SET_COLDBOOT_SND: settings_.coldboot_sound = (v != 0); break;
        case SET_GAME_BGM:     settings_.game_bgm = (v != 0); break;
        case SET_DATE_FMT:     settings_.date_format = std::clamp(v, 0, 2); break;
        case SET_TIME_24H:     settings_.time_24h = (v != 0); break;
        case SET_CONFIRM_BTN:  settings_.swap_confirm = (v != 0); break;
        case SET_POWER_DIM:    settings_.power_save_dim = std::clamp(v, 0, 3); idle_sec_ = 0.0f; break;
        case SET_ASPECT:       settings_.aspect_mode = std::clamp(v, 0, 2); vp_dirty_ = true; break;
        case SET_TOUCH_CTRL:   settings_.touch_controls = (v != 0); break;
        case SET_LANGUAGE:     settings_.language_index = std::clamp(v, 0, 18); break;
        case SET_SAFE_AREA:    settings_.safe_area_pct = 90 + std::clamp(v, 0, 5) * 2; break;
        default: return;
    }
    for (auto& r : sub_rows_) {
        if (r.id == id) r.current = v;
    }
    host_settings_changed(settings_);
}

int Ps3XmbRenderer::get_setting_value(int id) const {
    for (const auto& r : sub_rows_) {
        if (r.id == id) return r.current;
    }
    return 0;
}

void Ps3XmbRenderer::notify_game_focus() {
    if (screen_ != Screen::Xmb || cur_cat_ < 0 || cur_cat_ >= static_cast<int>(categories_.size())) {
        if (last_focused_game_ != -1) {
            last_focused_game_ = -1;
            pending_pic1_path_.clear();
            active_pic0_path_.clear();
            host_game_focused(-1);
        }
        return;
    }
    const auto& cat = categories_[cur_cat_];
    int idx = cat_item_idx_[cur_cat_];
    if (idx >= 0 && idx < static_cast<int>(cat.items.size()) && cat.items[idx].kind == 1) {
        int gi = cat.items[idx].payload;
        if (gi != last_focused_game_) {
            last_focused_game_ = gi;
            if (gi >= 0 && gi < static_cast<int>(games_.size())) {
                pending_pic1_path_ = games_[gi].pic1_path;
                active_pic0_path_ = games_[gi].pic0_path;
                pic_settle_timer_ = 0.28f;
                host_game_focused(gi);
            }
        }
    } else if (last_focused_game_ != -1) {
        last_focused_game_ = -1;
        pending_pic1_path_.clear();
        active_pic0_path_.clear();
        host_game_focused(-1);
    }
}

void Ps3XmbRenderer::open_options_for_current() {
    opt_labels_.clear();
    opt_idx_ = 0;

    if (screen_ == Screen::Xmb && cur_cat_ >= 0 && cur_cat_ < static_cast<int>(categories_.size())) {
        const auto& cat = categories_[cur_cat_];
        int ii = cat_item_idx_[cur_cat_];
        if (ii >= 0 && ii < static_cast<int>(cat.items.size()) && cat.items[ii].kind == 1) {
            opt_context_ = 0;
            opt_labels_ = {
                tr("opt_start", "Start"),
                tr("opt_info", "Information"),
                tr("opt_delete", "Delete"),
            };
            opt_open_ = true;
            host_play_sound(SoundId::Option);
        }
    } else if (screen_ == Screen::SaveDataList && !save_data_.empty()) {
        opt_context_ = 1;
        opt_labels_ = {tr("opt_info", "Information"), tr("opt_delete", "Delete")};
        opt_open_ = true;
        host_play_sound(SoundId::Option);
    } else if (screen_ == Screen::SaveStateList && !save_states_.empty()) {
        opt_context_ = 2;
        opt_labels_ = {tr("opt_load", "Load"), tr("opt_delete", "Delete")};
        opt_open_ = true;
        host_play_sound(SoundId::Option);
    }
}

void Ps3XmbRenderer::exec_option(int idx) {
    opt_open_ = false;
    if (opt_context_ == 3) {
        apply_setting_value(picker_setting_id_, idx);
        host_play_sound(SoundId::Decide);
        return;
    }
    if (opt_context_ == 0 && last_focused_game_ >= 0 && last_focused_game_ < static_cast<int>(games_.size())) {
        const auto& g = games_[last_focused_game_];
        if (idx == 0) {
            host_game_focused(-1);
            launch_game_idx_ = last_focused_game_;
            launch_state_idx_ = -1;
            launch_fired_ = false;
            trans_kind_ = 2;
            trans_time_ = 0.0f;
            host_play_sound(SoundId::Gameboot);
        } else if (idx == 1) {
            dlg_kind_ = DialogKind::GameInfo;
            dlg_title_ = g.title;
            dlg_rows_ = {
                {tr("info_title_id", "Title ID"), g.title_id},
                {tr("info_version", "Version"), g.version.empty() ? "01.00" : g.version},
                {tr("info_size", "Size"), g.size_str.empty() ? "-" : g.size_str},
                {tr("info_updated", "Updated"), g.updated_str.empty() ? "-" : g.updated_str},
            };
            dlg_btn_ = 0;
            host_play_sound(SoundId::Decide);
        } else if (idx == 2) {
            dlg_kind_ = DialogKind::DeleteGameConfirm;
            dlg_title_ = tr("opt_delete", "Delete");
            dlg_body_ = g.title + "\n" + tr("delete_game_confirm", "Do you want to delete this game?");
            dlg_btn_ = 1;
            host_play_sound(SoundId::Option);
        }
    } else if (opt_context_ == 1 && list_idx_ >= 0 && list_idx_ < static_cast<int>(save_data_.size())) {
        const auto& sd = save_data_[list_idx_];
        if (idx == 0) {
            dlg_kind_ = DialogKind::GameInfo;
            dlg_title_ = sd.title;
            dlg_rows_ = {
                {tr("info_save_id", "Save ID"), sd.save_id},
                {tr("info_size", "Size"), sd.size_str},
                {tr("info_updated", "Updated"), sd.date_str},
            };
            dlg_btn_ = 0;
            host_play_sound(SoundId::Decide);
        } else if (idx == 1) {
            dlg_kind_ = DialogKind::DeleteSaveConfirm;
            dlg_title_ = tr("opt_delete", "Delete");
            dlg_body_ = sd.title + "\n" + tr("delete_save_confirm", "Do you want to delete this saved data?");
            dlg_btn_ = 1;
            host_play_sound(SoundId::Option);
        }
    } else if (opt_context_ == 2 && list_idx_ >= 0 && list_idx_ < static_cast<int>(save_states_.size())) {
        if (idx == 0) {
            launch_state_idx_ = list_idx_;
            launch_game_idx_ = -1;
            launch_fired_ = false;
            trans_kind_ = 2;
            trans_time_ = 0.0f;
            host_play_sound(SoundId::Gameboot);
        } else if (idx == 1) {
            dlg_kind_ = DialogKind::DeleteStateConfirm;
            dlg_title_ = tr("opt_delete", "Delete");
            dlg_body_ = save_states_[list_idx_].game_title + " — " + save_states_[list_idx_].slot_label;
            dlg_btn_ = 1;
            host_play_sound(SoundId::Option);
        }
    }
}

void Ps3XmbRenderer::exec_confirm() {
    if (dlg_kind_ != DialogKind::None) {
        DialogKind k = dlg_kind_;
        int btn = dlg_btn_;
        dlg_kind_ = DialogKind::None;
        if (k == DialogKind::ExitConfirm && btn == 0) {
            host_play_sound(SoundId::Decide);
            host_game_focused(-1);
            opt_open_ = false;
            anim_dlg_ = 0.0f;
            trans_kind_ = 3;
            trans_time_ = 0.0f;
            exit_fired_ = false;
        } else if (k == DialogKind::DeleteGameConfirm && btn == 0 && last_focused_game_ >= 0) {
            host_play_sound(SoundId::SystemOk);
            host_delete_game(last_focused_game_);
        } else if (k == DialogKind::DeleteSaveConfirm && btn == 0 && list_idx_ >= 0) {
            host_play_sound(SoundId::SystemOk);
            host_delete_save_data(list_idx_);
        } else if (k == DialogKind::DeleteStateConfirm && btn == 0 && list_idx_ >= 0) {
            host_play_sound(SoundId::SystemOk);
            host_delete_save_state(list_idx_);
        } else if (k == DialogKind::RestoreConfirm && btn == 0) {
            settings_ = XmbSettings{};
            host_settings_changed(settings_);
            build_settings_sub(sub_group_);
            host_play_sound(SoundId::SystemOk);
            show_toast(tr("defaults_restored", "Default settings restored."));
        } else if (k == DialogKind::BrowserConfirm && btn == 0 && !pending_browser_url_.empty()) {
            host_play_sound(SoundId::Decide);
            host_open_browser(pending_browser_url_);
        } else {
            host_play_sound(btn == 0 ? SoundId::Decide : SoundId::Cancel);
        }
        return;
    }

    if (opt_open_) {
        exec_option(opt_idx_);
        return;
    }

    if (screen_ == Screen::SettingsSub && sub_idx_ >= 0 && sub_idx_ < static_cast<int>(sub_rows_.size())) {
        const auto& row = sub_rows_[sub_idx_];
        if (row.is_action) {
            if (row.id == SET_SYS_INFO) {
                dlg_kind_ = DialogKind::SystemInfo;
                dlg_title_ = tr("set_sys_info", "System Information");
                dlg_rows_ = {
                    {"App", "EmuCoreC " + app_ver_},
                    {tr("info_fw", "System Software"), fw_ver_},
                    {tr("info_storage", "Free Space"), free_space_},
                    {tr("info_device", "Device"), device_info_},
                };
                dlg_btn_ = 0;
                host_play_sound(SoundId::Decide);
            } else if (row.id == SET_FW_UPDATE) {
                host_play_sound(SoundId::Decide);
                host_open_firmware_update();
            } else if (row.id == SET_RESTORE) {
                dlg_kind_ = DialogKind::RestoreConfirm;
                dlg_title_ = tr("set_restore", "Restore Default Settings");
                dlg_body_ = tr("restore_confirm", "Do you want to restore default settings?");
                dlg_btn_ = 1;
                host_play_sound(SoundId::Option);
            }
        } else {
            picker_setting_id_ = row.id;
            opt_context_ = 3;
            opt_labels_ = row.options;
            opt_idx_ = std::clamp(row.current, 0, std::max(0, static_cast<int>(opt_labels_.size()) - 1));
            opt_open_ = true;
            host_play_sound(SoundId::Option);
        }
        return;
    }

    if (screen_ == Screen::TrophyGames) {
        if (!trophy_games_.empty() && list_idx_ >= 0 && list_idx_ < static_cast<int>(trophy_games_.size())) {
            trophy_game_idx_ = list_idx_;
            trophy_item_idx_ = 0;
            screen_ = Screen::TrophyItems;
            anim_sub_ = 0.0f;
            host_play_sound(SoundId::Decide);
        }
        return;
    }

    if (screen_ == Screen::SaveStateList) {
        if (!save_states_.empty() && list_idx_ >= 0 && list_idx_ < static_cast<int>(save_states_.size())) {
            host_game_focused(-1);
            launch_state_idx_ = list_idx_;
            launch_game_idx_ = -1;
            launch_fired_ = false;
            trans_kind_ = 2;
            trans_time_ = 0.0f;
            host_play_sound(SoundId::Gameboot);
        }
        return;
    }

    if (screen_ == Screen::SaveDataList || screen_ == Screen::TrophyItems ||
        screen_ == Screen::GameDataList || screen_ == Screen::EmptyMedia) {
        open_options_for_current();
        return;
    }

    // Main XMB
    const auto& cat = categories_[cur_cat_];
    int ii = cat_item_idx_[cur_cat_];
    if (ii < 0 || ii >= static_cast<int>(cat.items.size())) return;
    const auto& item = cat.items[ii];
    if (item.kind == 1) {
        host_game_focused(-1);
        launch_game_idx_ = item.payload;
        launch_state_idx_ = -1;
        launch_fired_ = false;
        trans_kind_ = 2;
        trans_time_ = 0.0f;
        host_play_sound(SoundId::Gameboot);
    } else if (item.kind == 2) {
        build_settings_sub(item.payload);
        screen_ = Screen::SettingsSub;
        host_play_sound(SoundId::Decide);
    } else if (item.kind == 3) {
        host_play_sound(SoundId::Decide);
        switch (item.payload) {
            case 1:  // Exit PS3 Mode
                dlg_kind_ = DialogKind::ExitConfirm;
                dlg_title_ = tr("exit_title", "Exit PS3 mode?");
                dlg_body_ = tr("exit_body", "Return to EmuCoreC Library?");
                dlg_btn_ = 0;
                break;
            case 10: // System Update
                host_open_firmware_update();
                break;
            case 20: empty_media_kind_ = 1; screen_ = Screen::EmptyMedia; break;
            case 21: empty_media_kind_ = 2; screen_ = Screen::EmptyMedia; break;
            case 22: empty_media_kind_ = 3; screen_ = Screen::EmptyMedia; break;
            case 30: list_idx_ = 0; screen_ = Screen::GameDataList; break;
            case 31: list_idx_ = 0; screen_ = Screen::SaveDataList; break;
            case 32: list_idx_ = 0; screen_ = Screen::SaveStateList; break;
            case 33: list_idx_ = 0; screen_ = Screen::TrophyGames; break;
            case 34: host_open_installer(); break;
            case 40:
                dlg_kind_ = DialogKind::TouchTutorial;
                dlg_title_ = tr("touch_guide_title", "Touch & Controls Guide");
                dlg_body_ = tr("touch_guide_body",
                    "Swipe Left/Right: Switch category\nSwipe Up/Down: Scroll items\nTap: Select or confirm\nLong press: Options menu\nTwo-finger tap: Back");
                dlg_btn_ = 0;
                break;
            case 41:
            case 42:
                pending_browser_url_ = (item.payload == 41) ? "https://www.google.com" : "https://rpcs3.net/compatibility";
                dlg_kind_ = DialogKind::BrowserConfirm;
                dlg_title_ = item.label;
                dlg_body_ = tr("browser_confirm", "Open in the device browser?");
                dlg_btn_ = 0;
                break;
            default:
                dlg_kind_ = DialogKind::Notice;
                dlg_title_ = item.label;
                dlg_body_ = tr("feature_unavailable", "This feature is not available in EmuCoreC.");
                dlg_btn_ = 0;
                break;
        }
    }
}

void Ps3XmbRenderer::exec_back() {
    if (dlg_kind_ != DialogKind::None) {
        dlg_kind_ = DialogKind::None;
        host_play_sound(SoundId::Cancel);
        return;
    }
    if (opt_open_) {
        opt_open_ = false;
        host_play_sound(SoundId::Cancel);
        return;
    }
    if (screen_ == Screen::TrophyItems) {
        screen_ = Screen::TrophyGames;
        list_idx_ = trophy_game_idx_;
        host_play_sound(SoundId::Cancel);
        return;
    }
    if (screen_ != Screen::Xmb) {
        screen_ = Screen::Xmb;
        host_play_sound(SoundId::Cancel);
        return;
    }
    dlg_kind_ = DialogKind::ExitConfirm;
    dlg_title_ = tr("exit_title", "Exit PS3 mode?");
    dlg_body_ = tr("exit_body", "Return to EmuCoreC Library?");
    dlg_btn_ = 0;
    host_play_sound(SoundId::Option);
}

void Ps3XmbRenderer::key_pressed(KeyCode key) {
    std::lock_guard<std::mutex> lock(mutex_);
    idle_sec_ = 0.0f;
    if (loading_mode_) return;
    // Skip coldboot on any button
    if (trans_kind_ == 0) {
        trans_kind_ = -1;
        anim_col_fade_ = 0.0f;
        anim_xmb_enter_ = 0.0f;
        notify_game_focus();
        return;
    }
    if (trans_kind_ == 2 || trans_kind_ == 3) return;

    if (dlg_kind_ != DialogKind::None) {
        if (key == KeyCode::Left || key == KeyCode::Right) {
            dlg_btn_ = (dlg_btn_ == 0) ? 1 : 0;
            host_play_sound(SoundId::Cursor);
        } else if (key == KeyCode::Confirm) {
            exec_confirm();
        } else if (key == KeyCode::Back) {
            exec_back();
        }
        return;
    }

    if (opt_open_) {
        int n = static_cast<int>(opt_labels_.size());
        if (key == KeyCode::Up && n > 0) {
            opt_idx_ = (opt_idx_ - 1 + n) % n;
            host_play_sound(SoundId::Cursor);
        } else if (key == KeyCode::Down && n > 0) {
            opt_idx_ = (opt_idx_ + 1) % n;
            host_play_sound(SoundId::Cursor);
        } else if (key == KeyCode::Confirm) {
            exec_option(opt_idx_);
        } else if (key == KeyCode::Back || key == KeyCode::Left || key == KeyCode::Options) {
            opt_open_ = false;
            host_play_sound(SoundId::Cancel);
        }
        return;
    }

    if (key == KeyCode::Power) {
        dlg_kind_ = DialogKind::ExitConfirm;
        dlg_title_ = tr("exit_title", "Exit PS3 mode?");
        dlg_body_ = tr("exit_body", "Return to EmuCoreC Library?");
        dlg_btn_ = 0;
        host_play_sound(SoundId::Option);
        return;
    }

    if (key == KeyCode::Confirm) { exec_confirm(); return; }
    if (key == KeyCode::Back)    { exec_back();    return; }
    if (key == KeyCode::Options) { open_options_for_current(); return; }

    if (screen_ == Screen::SettingsSub) {
        int n = static_cast<int>(sub_rows_.size());
        if (key == KeyCode::Up && n > 0 && sub_idx_ > 0) {
            --sub_idx_;
            host_play_sound(SoundId::Cursor);
        } else if (key == KeyCode::Down && n > 0 && sub_idx_ + 1 < n) {
            ++sub_idx_;
            host_play_sound(SoundId::Cursor);
        } else if (key == KeyCode::Left) {
            exec_back();
        } else if (key == KeyCode::Right) {
            exec_confirm();
        }
        return;
    }

    if (screen_ == Screen::TrophyGames || screen_ == Screen::TrophyItems ||
        screen_ == Screen::SaveDataList || screen_ == Screen::SaveStateList ||
        screen_ == Screen::GameDataList) {
        int n = 0;
        if (screen_ == Screen::TrophyGames) n = static_cast<int>(trophy_games_.size());
        else if (screen_ == Screen::TrophyItems && trophy_game_idx_ < static_cast<int>(trophy_games_.size()))
            n = static_cast<int>(trophy_games_[trophy_game_idx_].trophies.size());
        else if (screen_ == Screen::SaveDataList) n = static_cast<int>(save_data_.size());
        else if (screen_ == Screen::SaveStateList) n = static_cast<int>(save_states_.size());
        else if (screen_ == Screen::GameDataList) n = static_cast<int>(games_.size());

        int& idx = (screen_ == Screen::TrophyItems) ? trophy_item_idx_ : list_idx_;
        if (key == KeyCode::Up && idx > 0) { --idx; host_play_sound(SoundId::Cursor); }
        else if (key == KeyCode::Down && idx + 1 < n) { ++idx; host_play_sound(SoundId::Cursor); }
        else if (key == KeyCode::Left) { exec_back(); }
        else if (key == KeyCode::Right) { exec_confirm(); }
        return;
    }

    if (screen_ == Screen::EmptyMedia) {
        if (key == KeyCode::Left) exec_back();
        return;
    }

    // Main XMB navigation
    if (key == KeyCode::Left && cur_cat_ > 0) {
        prev_cat_ = cur_cat_;
        prev_item_ = anim_item_;
        --cur_cat_;
        anim_item_ = static_cast<float>(cat_item_idx_[cur_cat_]);
        anim_col_fade_ = 0.0f;
        host_play_sound(SoundId::Category);
        notify_game_focus();
    } else if (key == KeyCode::Right && cur_cat_ + 1 < static_cast<int>(categories_.size())) {
        prev_cat_ = cur_cat_;
        prev_item_ = anim_item_;
        ++cur_cat_;
        anim_item_ = static_cast<float>(cat_item_idx_[cur_cat_]);
        anim_col_fade_ = 0.0f;
        host_play_sound(SoundId::Category);
        notify_game_focus();
    } else if (key == KeyCode::Up) {
        int& ii = cat_item_idx_[cur_cat_];
        if (ii > 0) {
            --ii;
            host_play_sound(SoundId::Cursor);
            notify_game_focus();
        }
    } else if (key == KeyCode::Down) {
        int& ii = cat_item_idx_[cur_cat_];
        if (ii + 1 < static_cast<int>(categories_[cur_cat_].items.size())) {
            ++ii;
            host_play_sound(SoundId::Cursor);
            notify_game_focus();
        }
    }
}

void Ps3XmbRenderer::touch_tap(float norm_x, float norm_y) {
    std::lock_guard<std::mutex> lock(mutex_);
    idle_sec_ = 0.0f;
    if (loading_mode_) return;
    if (trans_kind_ == 0) {
        trans_kind_ = -1;
        anim_col_fade_ = 0.0f;
        anim_xmb_enter_ = 0.0f;
        notify_game_focus();
        return;
    }
    if (trans_kind_ == 2 || trans_kind_ == 3) return;

    // Map full-surface normalized touch coords into the active aspect-ratio viewport
    float px = norm_x * static_cast<float>(surf_w_);
    float py = norm_y * static_cast<float>(surf_h_);
    float vx = static_cast<float>(vp_x_);
    float vy = static_cast<float>(vp_y_);
    float tx = (vp_w_ > 0) ? ((px - vx) / static_cast<float>(vp_w_)) * logical_w_ : norm_x * logical_w_;
    float ty = (vp_h_ > 0) ? ((py - vy) / static_cast<float>(vp_h_)) * logical_h_ : norm_y * logical_h_;

    // Check recorded hit rects in reverse draw order (top-most first)
    for (int i = static_cast<int>(hits_.size()) - 1; i >= 0; --i) {
        const auto& h = hits_[i];
        if (tx >= h.x && tx <= h.x + h.w && ty >= h.y && ty <= h.y + h.h) {
            if (h.kind == 5) { dlg_btn_ = 0; exec_confirm(); return; }
            if (h.kind == 6) { dlg_btn_ = 1; exec_confirm(); return; }
            if (h.kind == 4) { opt_idx_ = h.index; exec_option(h.index); return; }
            if (h.kind == 7 || h.kind == 8) { exec_back(); return; }
            if (h.kind == 9) { open_options_for_current(); return; }
            if (h.kind == 10) {
                dlg_kind_ = DialogKind::ExitConfirm;
                dlg_title_ = tr("exit_title", "Exit PS3 mode?");
                dlg_body_ = tr("exit_body", "Return to EmuCoreC Library?");
                dlg_btn_ = 0;
                host_play_sound(SoundId::Option);
                return;
            }
            if (h.kind == 1 && !opt_open_ && dlg_kind_ == DialogKind::None && screen_ == Screen::Xmb) {
                if (h.index != cur_cat_) {
                    prev_cat_ = cur_cat_;
                    prev_item_ = anim_item_;
                    cur_cat_ = h.index;
                    anim_item_ = static_cast<float>(cat_item_idx_[cur_cat_]);
                    anim_col_fade_ = 0.0f;
                    host_play_sound(SoundId::Category);
                    notify_game_focus();
                }
                return;
            }
            if (h.kind == 2 && !opt_open_ && dlg_kind_ == DialogKind::None && screen_ == Screen::Xmb) {
                if (h.index == cat_item_idx_[cur_cat_]) {
                    exec_confirm();
                } else {
                    cat_item_idx_[cur_cat_] = h.index;
                    host_play_sound(SoundId::Cursor);
                    notify_game_focus();
                }
                return;
            }
            if (h.kind == 3 && !opt_open_ && dlg_kind_ == DialogKind::None) {
                int& idx = (screen_ == Screen::SettingsSub) ? sub_idx_
                         : (screen_ == Screen::TrophyItems ? trophy_item_idx_ : list_idx_);
                if (h.index == idx) {
                    exec_confirm();
                } else {
                    idx = h.index;
                    host_play_sound(SoundId::Cursor);
                }
                return;
            }
        }
    }

    // Fallback: tapping outside options/dialog closes them; otherwise confirm
    if (opt_open_) {
        opt_open_ = false;
        host_play_sound(SoundId::Cancel);
    } else if (dlg_kind_ == DialogKind::None && screen_ == Screen::Xmb) {
        exec_confirm();
    }
}

void Ps3XmbRenderer::touch_swipe(int direction) {
    // Swipe moves content naturally with finger (same as EmuCoreA PSP XMB)
    if (direction == 0) key_pressed(KeyCode::Down);       // swipe up -> next item
    else if (direction == 1) key_pressed(KeyCode::Up);    // swipe down -> prev item
    else if (direction == 2) key_pressed(KeyCode::Right); // swipe left -> next category
    else if (direction == 3) key_pressed(KeyCode::Left);  // swipe right -> prev category
}

void Ps3XmbRenderer::get_clock_and_date(
    int& out_month, float& out_hour_f, std::string& out_date, std::string& out_time) {
    std::time_t now = std::time(nullptr);
    if (now != cached_clock_sec_ || cached_date_fmt_ != settings_.date_format ||
        cached_time_24h_ != settings_.time_24h) {
        cached_clock_sec_ = now;
        cached_date_fmt_ = settings_.date_format;
        cached_time_24h_ = settings_.time_24h;
        std::tm lt{};
        localtime_r(&now, &lt);
        cached_month_ = lt.tm_mon + 1;
        cached_hour_f_ = lt.tm_hour + lt.tm_min / 60.0f;

        char dbuf[32];
        if (settings_.date_format == 1) {
            std::snprintf(dbuf, sizeof(dbuf), "%d/%d", lt.tm_mon + 1, lt.tm_mday);
        } else if (settings_.date_format == 2) {
            std::snprintf(dbuf, sizeof(dbuf), "%d/%02d/%02d", lt.tm_year + 1900, lt.tm_mon + 1, lt.tm_mday);
        } else {
            std::snprintf(dbuf, sizeof(dbuf), "%d/%d", lt.tm_mday, lt.tm_mon + 1);
        }
        cached_date_s_ = dbuf;

        char tbuf[32];
        if (settings_.time_24h) {
            std::snprintf(tbuf, sizeof(tbuf), "%02d:%02d", lt.tm_hour, lt.tm_min);
        } else {
            int h = lt.tm_hour % 12;
            if (h == 0) h = 12;
            std::snprintf(tbuf, sizeof(tbuf), "%d:%02d %s", h, lt.tm_min, lt.tm_hour >= 12 ? "PM" : "AM");
        }
        cached_time_s_ = tbuf;
    }
    out_month = cached_month_;
    out_hour_f = cached_hour_f_;
    out_date = cached_date_s_;
    out_time = cached_time_s_;
}

void Ps3XmbRenderer::update_pic_backdrop(float dt) {
    if (pic_settle_timer_ > 0.0f) {
        pic_settle_timer_ -= dt;
        if (pic_settle_timer_ <= 0.0f && pending_pic1_path_ != active_pic1_path_) {
            if (!active_pic1_path_.empty() && pic_alpha_ > 0.02f) {
                prev_pic1_path_ = active_pic1_path_;
                prev_pic1_alpha_ = pic_alpha_;
            }
            active_pic1_path_ = pending_pic1_path_;
            pic_alpha_ = 0.0f;
        }
    }
    float target = (!active_pic1_path_.empty() && screen_ == Screen::Xmb && last_focused_game_ >= 0) ? 1.0f : 0.0f;
    pic_alpha_ = ease_exp(pic_alpha_, target, dt, 0.16f);
    if (prev_pic1_alpha_ > 0.0f) {
        prev_pic1_alpha_ = ease_exp(prev_pic1_alpha_, 0.0f, dt, 0.16f);
        if (prev_pic1_alpha_ <= 0.005f) {
            prev_pic1_alpha_ = 0.0f;
            prev_pic1_path_.clear();
        }
    }
}

bool Ps3XmbRenderer::current_supports_options() const {
    if (screen_ == Screen::Xmb && cur_cat_ >= 0 && cur_cat_ < static_cast<int>(categories_.size())) {
        const auto& cat = categories_[cur_cat_];
        int ii = cat_item_idx_[cur_cat_];
        return (ii >= 0 && ii < static_cast<int>(cat.items.size()) && cat.items[ii].kind == 1);
    }
    if (screen_ == Screen::SaveDataList) return !save_data_.empty();
    if (screen_ == Screen::SaveStateList) return !save_states_.empty();
    return false;
}

void Ps3XmbRenderer::draw_xmb_icon(
    const std::string& icontex, const std::string& theme_icon,
    float cx, float cy, float size, const Color& tint, float focus_glow, float t) {
    if (settings_.theme_style == 2 && !theme_icon.empty()) {
        const auto& ti = get_icon_tex(theme_icon);
        if (ti.valid()) {
            if (focus_glow > 0.05f) {
                batch_.set_blend_additive(true);
                batch_.draw_circle_glow(cx, cy, size * 0.78f, Color::rgba(1.0f, 1.0f, 1.0f, focus_glow * 0.24f));
                batch_.set_blend_additive(false);
            }
            batch_.draw_tex(ti, cx - size * 0.5f + 3.0f, cy - size * 0.5f + 5.0f, size, size,
                            Color::rgba(0, 0, 0, tint.a * 0.34f));
            batch_.draw_tex(ti, cx - size * 0.5f, cy - size * 0.5f, size, size, tint);
            return;
        }
    }
    if (icontex.rfind("icontex/", 0) == 0) {
        const auto& nt = get_icon_tex(icontex);
        if (nt.valid()) {
            if (focus_glow > 0.05f) {
                batch_.set_blend_additive(true);
                batch_.draw_circle_glow(cx, cy, size * 0.80f, Color::rgba(0.92f, 0.96f, 1.0f, focus_glow * 0.22f));
                batch_.set_blend_additive(false);
            }
            // Soft PS3 drop shadow (shifted down-right matching ICONS.mnu SHADOW X/Y)
            batch_.draw_ps3_normal_icon(nt, cx - size * 0.5f + 4.0f, cy - size * 0.5f + 6.0f, size, size,
                                        Color::rgba(0, 0, 0, tint.a * 0.40f), 0.0f, t);
            batch_.draw_ps3_normal_icon(nt, cx - size * 0.5f, cy - size * 0.5f, size, size,
                                        tint, focus_glow, t);
            return;
        }
    }
    const auto& tx = get_icon_tex(icontex);
    if (tx.valid()) {
        if (focus_glow > 0.05f) {
            batch_.set_blend_additive(true);
            batch_.draw_circle_glow(cx, cy, size * 0.74f, Color::rgba(0.9f, 0.95f, 1.0f, focus_glow * 0.24f));
            batch_.set_blend_additive(false);
        }
        batch_.draw_tex(tx, cx - size * 0.5f + 4.0f, cy - size * 0.5f + 6.0f, size, size,
                        Color::rgba(0, 0, 0, tint.a * 0.36f));
        batch_.draw_tex(tx, cx - size * 0.5f, cy - size * 0.5f, size, size, tint);
    }
}

void Ps3XmbRenderer::draw(float time_sec) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!initialized_) return;
    if (last_time_ < 0.0f) last_time_ = time_sec;
    float dt = std::clamp(time_sec - last_time_, 0.001f, 0.1f);
    last_time_ = time_sec;
    cur_time_ = time_sec;
    hits_.clear();

    if (vp_dirty_) apply_viewport();
    if (vp_w_ < surf_w_ || vp_h_ < surf_h_) {
        glViewport(0, 0, surf_w_, surf_h_);
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);
    }
    glViewport(vp_x_, vp_y_, vp_w_, vp_h_);

    if (loading_mode_) {
        draw_loading_screen(time_sec);
        return;
    }

    int month = 8;
    float hour_f = 12.0f;
    std::string date_s, time_s;
    get_clock_and_date(month, hour_f, date_s, time_s);

    // Advance active transition timer once before wave pass so curves stay frame-locked
    if (trans_kind_ >= 0 && trans_kind_ <= 3) {
        trans_time_ += dt;
    }

    // Drive real PS3 lines.qrc override/{coldboot1..2, gameboot1..3, black} wave & camera curves
    WaveTransitionParams wtp;
    if (trans_kind_ == 0) {
        // Coldboot: dramatic obsidian velvet calm silk -> luminous monthly sky ribbon reveal
        wtp.sky_black_blend = 1.0f - smoothstep(1.05f, 2.55f, trans_time_);
        wtp.wave_perturb = smoothstep(0.55f, 2.25f, trans_time_);
        wtp.wave_bright = 0.62f * smoothstep(0.05f, 0.72f, trans_time_)
                        + 0.38f * smoothstep(1.25f, 2.45f, trans_time_);
        wtp.wave_z_offset = -0.42f * (1.0f - smoothstep(0.55f, 2.40f, trans_time_));
        wtp.wave_surge = (1.0f - smoothstep(0.0f, 2.30f, trans_time_)) * 0.72f;
    } else if (trans_kind_ == 1) {
        // Return from game: override/black -> smooth emergence back into monthly sky
        wtp.sky_black_blend = 1.0f - smoothstep(0.05f, 0.65f, trans_time_);
        wtp.wave_bright = 0.35f + 0.65f * smoothstep(0.08f, 0.68f, trans_time_);
        wtp.wave_z_offset = 0.55f * (1.0f - smoothstep(0.05f, 0.72f, trans_time_));
    } else if (trans_kind_ == 2) {
        // Gameboot: gameboot1 bright surge -> gameboot2/3 dramatic Z fly-through to black
        wtp.sky_black_blend = smoothstep(0.05f, 0.48f, trans_time_) * 0.94f;
        wtp.wave_bright = 1.0f + 0.28f * smoothstep(0.0f, 0.38f, trans_time_)
                        - 1.28f * smoothstep(0.78f, 1.28f, trans_time_);
        wtp.wave_z_offset = smoothstep(0.28f, 1.25f, trans_time_) * 1.65f;
        wtp.wave_speed_mul = 1.0f + smoothstep(0.0f, 0.35f, trans_time_) * 1.2f;
        wtp.wave_surge = smoothstep(0.0f, 1.15f, trans_time_) * 1.15f;
    } else if (trans_kind_ == 3) {
        // Shutdown (Turn Off): override/black damping & recede into velvet black
        wtp.sky_black_blend = smoothstep(0.0f, 0.42f, trans_time_);
        wtp.wave_bright = (1.0f - 0.48f * smoothstep(0.0f, 0.38f, trans_time_))
                        * (1.0f - smoothstep(0.40f, 0.78f, trans_time_));
        wtp.wave_speed_mul = 1.0f - 0.80f * smoothstep(0.0f, 0.65f, trans_time_);
        wtp.wave_z_offset = -0.50f * smoothstep(0.05f, 0.78f, trans_time_);
    }

    // Skip quarter-res bloom FBO when opaque PIC1 backdrop fully covers the steady XMB wave
    if (trans_kind_ == -1 && pic_alpha_ > 0.02f && !active_pic1_path_.empty()) {
        wtp.skip_bloom_factor = std::clamp(pic_alpha_ * (1.0f - anim_drill_ * 0.65f), 0.0f, 1.0f);
    }

    // 1. Always render live PS3 3D silk wave background + lightweight HDR chromatic bloom
    wave_.draw(
        logical_w_, logical_h_,
        vp_x_, vp_y_, vp_w_, vp_h_,
        time_sec,
        month, hour_f,
        settings_.theme_style,
        settings_.color_index,
        settings_.bg_mode,
        settings_.wave_mode,
        settings_.sparkles,
        wtp);

    batch_.begin(logical_w_, logical_h_);

    float xmb_exit_a = 1.0f;
    float xmb_exit_zoom = 1.0f;
    if (trans_kind_ == 2) {
        xmb_exit_a = 1.0f - smoothstep(0.0f, 0.36f, trans_time_);
        xmb_exit_zoom = 1.0f + smoothstep(0.0f, 0.36f, trans_time_) * 0.06f;
    } else if (trans_kind_ == 3) {
        xmb_exit_a = 1.0f - smoothstep(0.0f, 0.34f, trans_time_);
        xmb_exit_zoom = 1.0f - smoothstep(0.0f, 0.34f, trans_time_) * 0.03f;
    }

    // 2. Game PIC1 backdrop dual-texture cross-fade with gentle PS3 zoom-settle (1.03 -> 1.00)
    update_pic_backdrop(dt);
    auto draw_pic1 = [&](const std::string& path, float raw_a, float zoom_extra) {
        if (raw_a <= 0.005f || path.empty()) return;
        const auto& pic = get_ext_tex(path);
        if (!pic.valid()) return;
        float pa = raw_a * (1.0f - anim_drill_ * 0.65f) * xmb_exit_a;
        float zoom = (1.0f + zoom_extra) * xmb_exit_zoom;
        float img_aspect = static_cast<float>(pic.width) / std::max(1, pic.height);
        float scr_aspect = logical_w_ / logical_h_;
        float dw = logical_w_, dh = logical_h_;
        if (img_aspect > scr_aspect) {
            dw = logical_h_ * img_aspect;
        } else {
            dh = logical_w_ / img_aspect;
        }
        dw *= zoom;
        dh *= zoom;
        float dx = (logical_w_ - dw) * 0.5f;
        float dy = (logical_h_ - dh) * 0.5f;
        batch_.draw_tex(pic, dx, dy, dw, dh, Color::rgba(1, 1, 1, pa * 0.88f));
        batch_.draw_vgrad(0, 0, logical_w_, logical_h_,
                          Color::rgba(0.01f, 0.02f, 0.05f, pa * 0.36f),
                          Color::rgba(0.01f, 0.02f, 0.04f, pa * 0.58f));
    };
    if (xmb_exit_a > 0.005f && trans_kind_ != 0) {
        draw_pic1(prev_pic1_path_, prev_pic1_alpha_, 0.0f);
        draw_pic1(active_pic1_path_, pic_alpha_, (1.0f - pic_alpha_) * 0.035f);
    }

    // Coldboot sequence
    if (trans_kind_ == 0) {
        draw_coldboot(trans_time_);
        if (trans_time_ >= 3.15f) {
            trans_kind_ = -1;
            anim_col_fade_ = 0.0f;
            anim_xmb_enter_ = 0.0f;
            notify_game_focus();
        }
        batch_.flush();
        return;
    }

    // Smooth animation updates
    anim_cat_ = ease_exp(anim_cat_, static_cast<float>(cur_cat_), dt, 0.062f);
    float target_item = static_cast<float>(categories_.empty() ? 0 : cat_item_idx_[cur_cat_]);
    anim_item_ = ease_exp(anim_item_, target_item, dt, 0.068f);
    float target_sub = static_cast<float>(screen_ == Screen::SettingsSub ? sub_idx_
                        : (screen_ == Screen::TrophyItems ? trophy_item_idx_ : list_idx_));
    anim_sub_ = ease_exp(anim_sub_, target_sub, dt, 0.055f);
    anim_drill_ = ease_exp(anim_drill_, screen_ == Screen::Xmb ? 0.0f : 1.0f, dt, 0.068f);
    anim_col_fade_ = ease_exp(anim_col_fade_, 1.0f, dt, 0.065f);
    if (anim_col_fade_ >= 0.995f) prev_cat_ = -1;
    anim_xmb_enter_ = ease_exp(anim_xmb_enter_, 1.0f, dt, 0.14f);
    anim_opt_ = ease_exp(anim_opt_, opt_open_ ? 1.0f : 0.0f, dt, 0.052f);
    if (dlg_kind_ != DialogKind::None) dlg_render_kind_ = dlg_kind_;
    anim_dlg_ = ease_exp(anim_dlg_, dlg_kind_ != DialogKind::None ? 1.0f : 0.0f, dt, 0.050f);
    if (dlg_kind_ == DialogKind::None && anim_dlg_ <= 0.01f) dlg_render_kind_ = DialogKind::None;

    if (toast_timer_ > 0.0f) toast_timer_ = std::max(0.0f, toast_timer_ - dt);

    // 3. Draw XMB or Sub-screen
    if (xmb_exit_a > 0.005f) {
        if (anim_drill_ < 0.99f) {
            draw_xmb(time_sec, dt, xmb_exit_a, xmb_exit_zoom);
        }
        if (anim_drill_ > 0.01f) {
            draw_sub_screen(time_sec, dt, xmb_exit_a);
        }
    }

    // 4. Top-Right PS3 Info Bar (smoothly fades when Options panel opens so they never collide)
    draw_info_bar(time_sec, date_s, time_s, (1.0f - anim_opt_ * 0.88f) * xmb_exit_a);

    // 5. Floating PS3 Bottom Operation Guide (hidden during modal dialog which shows its own prompts)
    if (touch_mode_ && settings_.touch_controls && dlg_kind_ == DialogKind::None && anim_opt_ < 0.4f && xmb_exit_a > 0.02f) {
        draw_touch_hints(xmb_exit_a);
    }

    // 6. Options panel (right-hand frosted glass)
    if (anim_opt_ > 0.01f && xmb_exit_a > 0.02f) {
        draw_options_panel(time_sec, dt);
    }

    // 7. Frameless PS3 Modal Dialog / Full-screen Information
    if (anim_dlg_ > 0.01f && xmb_exit_a > 0.02f) {
        draw_dialog(time_sec);
    }

    // 8. Notification toast
    if (toast_timer_ > 0.0f && xmb_exit_a > 0.02f) {
        draw_toast(time_sec);
    }

    // 9. Return-from-game emergence / Gameboot / Shutdown transitions
    if (trans_kind_ == 1) {
        float a = 1.0f - smoothstep(0.0f, 0.42f, trans_time_);
        if (a > 0.005f) batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0, 0, 0, a));
        // Subtle PS3 busy spinner in bottom-right as XMB settles back from game
        float busy_a = smoothstep(0.04f, 0.20f, trans_time_) * (1.0f - smoothstep(0.55f, 0.82f, trans_time_));
        if (busy_a > 0.01f) {
            const auto& busy = get_icon_tex("busy");
            if (busy.valid()) {
                batch_.draw_tex_rotated(busy, logical_w_ - safe_r_ - 48.0f, logical_h_ - safe_b_ - 46.0f,
                                        34.0f, 34.0f, time_sec * 4.2f, Color::rgba(0.95f, 0.98f, 1.0f, busy_a * 0.88f));
            }
        }
        if (trans_time_ >= 0.88f) trans_kind_ = -1;
    } else if (trans_kind_ == 2) {
        draw_gameboot_overlay(trans_time_);
        if (trans_time_ >= 1.35f && !launch_fired_) {
            launch_fired_ = true;
            if (launch_game_idx_ >= 0) host_game_selected(launch_game_idx_);
            else if (launch_state_idx_ >= 0) host_save_state_selected(launch_state_idx_);
        }
    } else if (trans_kind_ == 3) {
        draw_shutdown_overlay(trans_time_);
        if (trans_time_ >= 0.80f && !exit_fired_) {
            exit_fired_ = true;
            host_exit_requested();
        }
    }

    // 10. Auto-dim power save overlay (0=Off, 1=2m, 2=5m, 3=10m)
    float dim_timeout = (settings_.power_save_dim == 1) ? 120.0f
                      : (settings_.power_save_dim == 2) ? 300.0f
                      : (settings_.power_save_dim == 3) ? 600.0f : 0.0f;
    if (dim_timeout > 0.0f) idle_sec_ += dt;
    else idle_sec_ = 0.0f;
    float dim_target = (dim_timeout > 0.0f && idle_sec_ >= dim_timeout) ? 1.0f : 0.0f;
    dim_alpha_ = ease_exp(dim_alpha_, dim_target, dt, 0.45f);
    if (dim_alpha_ > 0.005f) {
        batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0, 0, 0, 0.62f * dim_alpha_));
    }

    batch_.flush();

    if (!logged_gl_error_) {
        GLenum err = glGetError();
        if (err != GL_NO_ERROR) {
            LOGI("GL error detected: 0x%x", err);
            logged_gl_error_ = true;
        }
    }
}

void Ps3XmbRenderer::draw_loading_screen(float t) {
    batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0.02f, 0.04f, 0.08f, 1.0f));
    const auto& busy = get_icon_tex("busy");
    float cx = logical_w_ * 0.5f, cy = logical_h_ * 0.46f;
    if (busy.valid()) {
        batch_.draw_tex_rotated(busy, cx, cy, 88.0f, 88.0f, t * 4.5f, Color::rgba(0.9f, 0.96f, 1.0f, 0.95f));
    }
    text_.draw_text(batch_, loading_label_.empty() ? "Preparing PS3 interface..." : loading_label_,
                    cx, cy + 84.0f, 30.0f, Color::rgba(1, 1, 1, 0.92f), false, 1);
    float bw = 460.0f, bh = 8.0f;
    batch_.draw_rounded_rect(cx - bw * 0.5f, cy + 128.0f, bw, bh, 4.0f, Color::rgba(1, 1, 1, 0.18f));
    batch_.draw_rounded_rect(cx - bw * 0.5f, cy + 128.0f, bw * std::clamp(loading_progress_, 0.02f, 1.0f), bh, 4.0f,
                             Color::rgba(0.45f, 0.78f, 1.0f, 0.95f));
    batch_.flush();
}

void Ps3XmbRenderer::draw_coldboot(float t) {
    // Authentic PS3 3.00+ coldboot.raf right-side reveal over calm->sweeping silk ribbon
    if (t < 0.55f) {
        batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0, 0, 0, 1.0f - smoothstep(0.0f, 0.55f, t)));
    }
    float fade_in = smoothstep(0.45f, 1.18f, t);
    float fade_out = 1.0f - smoothstep(2.25f, 2.95f, t);
    float title_a = fade_in * fade_out;
    if (title_a <= 0.004f) return;

    float tx = logical_w_ * 0.70f + (1.0f - fade_in) * 16.0f;
    float ty = logical_h_ * 0.49f;
    float settle = 0.96f + 0.04f * fade_in;
    float blur_spread = 6.0f + smoothstep(2.05f, 2.95f, t) * 14.0f;
    float blur_a = title_a * (0.48f + 0.35f * (1.0f - fade_out));
    float sheen_pos = (t - 0.95f) / 1.20f;
    float sheen_a = (t > 0.90f && t < 2.25f) ? title_a * 0.72f : 0.0f;

    batch_.set_blend_additive(true);
    batch_.draw_circle_glow(tx, ty, 360.0f * (0.85f + 0.15f * fade_in),
                            Color::rgba(0.82f, 0.91f, 1.0f, 0.14f * title_a));
    batch_.set_blend_additive(false);

    float word_w = text_.draw_tracked_wordmark(
        batch_, "EMUCOREC", tx, ty - 12.0f, 56.0f * settle, 12.0f * settle,
        Color::rgba(0.96f, 0.98f, 1.0f, title_a), blur_spread, blur_a, sheen_pos, sheen_a);

    float sub_right = (word_w > 0.0f) ? (tx + word_w * 0.5f) : (tx + 190.0f * settle);
    text_.draw_text(batch_, tr("coldboot_sub", "PlayStation 3 Native Interface"),
                    sub_right, ty + 42.0f, 20.0f,
                    Color::rgba(0.90f, 0.94f, 1.0f, title_a * 0.86f), false, 2, 460.0f);
}

void Ps3XmbRenderer::draw_gameboot_overlay(float t) {
    // Authentic custom_render_plugin.rco + override/gameboot1..3 luminous center wordmark -> black
    float sweep = smoothstep(0.0f, 0.65f, t);
    float fade_to_black = smoothstep(0.92f, 1.32f, t);
    float word_in = smoothstep(0.22f, 0.50f, t);
    float word_out = 1.0f - smoothstep(0.90f, 1.18f, t);
    float word_a = word_in * word_out;
    float scale = 0.93f + 0.10f * smoothstep(0.18f, 1.18f, t);
    float cx = logical_w_ * 0.5f;
    float cy = logical_h_ * 0.5f;

    batch_.set_blend_additive(true);
    batch_.draw_circle_glow(cx, cy, 660.0f * (0.55f + 0.75f * sweep),
                            Color::rgba(0.90f, 0.95f, 1.0f, 0.24f * (1.0f - fade_to_black)));
    batch_.set_blend_additive(false);

    if (word_a > 0.004f) {
        float blur_spread = 7.0f + smoothstep(0.85f, 1.18f, t) * 18.0f;
        float sheen_pos = (t - 0.32f) / 0.56f;
        text_.draw_tracked_wordmark(
            batch_, "EMUCOREC", cx, cy, 62.0f * scale, 15.0f * scale,
            Color::rgba(1, 1, 1, word_a), blur_spread, word_a * 0.62f, sheen_pos, word_a * 0.85f);
    }

    if (fade_to_black > 0.004f) {
        batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0, 0, 0, fade_to_black));
    }
}

void Ps3XmbRenderer::draw_shutdown_overlay(float t) {
    float fade = smoothstep(0.45f, 0.78f, t);
    if (fade > 0.004f) {
        batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0, 0, 0, fade));
    }
}

void Ps3XmbRenderer::draw_xmb_column(
    int cat_idx, float col_x, float item_scroll, float bar_y,
    float item_step, float selected_item_y, float col_a, float t,
    bool record_hits, bool& has_above, bool& has_below) {
    if (col_a <= 0.008f || cat_idx < 0 || cat_idx >= static_cast<int>(categories_.size())) return;
    const auto& cat = categories_[cat_idx];
    float above_y = bar_y - 118.0f;

    // Unified vertical text rail: EVERY item in a category aligns on ONE razor-straight vertical line
    bool cat_has_games = false;
    for (const auto& it : cat.items) {
        if (it.kind == 1) { cat_has_games = true; break; }
    }
    float col_text_x = col_x + (cat_has_games ? 138.0f : 102.0f);
    float max_tw = std::max(260.0f, logical_w_ - col_text_x - safe_r_ - 64.0f);

    for (int i = 0; i < static_cast<int>(cat.items.size()); ++i) {
        float dist = static_cast<float>(i) - item_scroll;
        // Continuous C1 smoothstep interpolation across the category bar (eliminates any jump!)
        float iy;
        if (dist >= 0.0f) {
            iy = selected_item_y + dist * item_step;
        } else if (dist > -1.0f) {
            float u = -dist;
            float e = u * u * (3.0f - 2.0f * u);
            iy = selected_item_y + (above_y - selected_item_y) * e;
        } else {
            iy = above_y + (dist + 1.0f) * item_step * 0.88f;
        }
        if (iy < 40.0f) { if (record_hits) has_above = true; continue; }
        if (iy > logical_h_ - 70.0f) { if (record_hits) has_below = true; continue; }

        float ad = std::fabs(dist);
        float focus = std::clamp(1.0f - ad, 0.0f, 1.0f);
        float alpha = std::clamp((1.0f - ad * 0.16f), 0.48f, 1.0f) * col_a;
        if (dist < 0.0f) alpha *= 0.86f;
        if (dist < 0.0f && dist > -1.0f) {
            // Subtle opacity dip as item passes directly behind the category bar icon
            float bar_dist = std::fabs(iy - bar_y);
            alpha *= (1.0f - 0.55f * std::exp(-(bar_dist * bar_dist) / (46.0f * 46.0f)));
        }
        if (alpha <= 0.008f) continue;

        const auto& item = cat.items[i];
        float pulse = (focus > 0.6f) ? (0.95f + 0.05f * std::sin(t * 2.8f)) : 1.0f;

        // Soft additive aura behind focused item
        if (focus > 0.5f && !opt_open_ && dlg_kind_ == DialogKind::None && record_hits) {
            batch_.set_blend_additive(true);
            batch_.draw_circle_glow(col_x, iy, item.kind == 1 ? 132.0f : 96.0f,
                                    Color::rgba(0.90f, 0.96f, 1.0f, 0.16f * focus * pulse * col_a));
            batch_.set_blend_additive(false);
        }

        if (item.kind == 1) {
            // Authentic transparent PS3 game ICON0.PNG (320x176 ratio) — ZERO black card box or grey border!
            float gw = (184.0f + 40.0f * focus) * pulse;
            float gh = gw * (176.0f / 320.0f);
            const auto& gtex = get_ext_tex(item.icon_path);
            if (gtex.valid()) {
                batch_.draw_tex(gtex, col_x - gw * 0.5f + 5.0f, iy - gh * 0.5f + 7.0f, gw, gh,
                                Color::rgba(0, 0, 0, alpha * 0.44f));
                batch_.draw_tex(gtex, col_x - gw * 0.5f, iy - gh * 0.5f, gw, gh,
                                Color::rgba(1, 1, 1, alpha));
            } else {
                draw_xmb_icon(item.icon_name, item.theme_icon, col_x, iy, 90.0f + 22.0f * focus,
                              Color::rgba(1, 1, 1, alpha), focus, t);
            }
            if (record_hits) {
                hits_.push_back({col_x - 140.0f, iy - 70.0f, std::min(780.0f, logical_w_ - col_x + 100.0f), 140.0f, 2, i});
            }
        } else {
            float sz = (78.0f + 22.0f * focus) * pulse;
            draw_xmb_icon(item.icon_name, item.theme_icon, col_x, iy, sz,
                          Color::rgba(1, 1, 1, alpha), focus, t);
            if (record_hits) {
                hits_.push_back({col_x - 96.0f, iy - 58.0f, 680.0f, 116.0f, 2, i});
            }
        }

        // Crisp Rodin label locked onto the unified vertical rail
        float title_y = iy - (item.subtitle.empty() ? 0.0f : 13.0f);
        text_.draw_text(batch_, item.label, col_text_x, title_y,
                        25.0f + 6.0f * focus, Color::rgba(1, 1, 1, alpha), focus > 0.5f, 0, max_tw);
        if (!item.subtitle.empty() && focus > 0.25f) {
            text_.draw_text(batch_, item.subtitle, col_text_x, iy + 20.0f,
                            19.0f, Color::rgba(0.86f, 0.92f, 0.98f, alpha * 0.78f), false, 0, max_tw);
        }

        // Subtle animated right chevron for expandable Settings / Utilities when focused
        bool expandable = (item.kind == 2) || (item.kind == 3 && item.payload >= 30 && item.payload <= 33);
        if (record_hits && expandable && focus > 0.7f && !opt_open_ && dlg_kind_ == DialogKind::None) {
            const auto& ar = get_icon_tex("arrow_right");
            if (ar.valid()) {
                float wobble = 3.0f * std::sin(t * 4.2f);
                batch_.draw_tex(ar, col_text_x - 34.0f + wobble, iy - 10.0f, 18.0f, 20.0f,
                                Color::rgba(1, 1, 1, 0.72f * focus * col_a));
            }
        }
    }
}

void Ps3XmbRenderer::draw_xmb(float t, float /*dt*/, float ext_alpha, float ext_zoom) {
    if (categories_.empty()) return;
    float enter_a = smoothstep(0.0f, 1.0f, anim_xmb_enter_);
    float global_a = (1.0f - anim_drill_) * enter_a * ext_alpha;
    if (global_a <= 0.003f) return;
    float slide_x = -anim_drill_ * 180.0f + (1.0f - enter_a) * 32.0f;

    // Authentic PS3 XMB anchors on bold adaptive 840p logical canvas (matches EmuCoreA/V handheld readability)
    float margin_x = (1.0f - settings_.safe_area_pct / 100.0f) * logical_w_ * 0.5f;
    float anchor_x = safe_l_ + margin_x + logical_w_ * 0.255f + slide_x;
    float bar_y = logical_h_ * 0.305f;
    float cat_step = 164.0f * ext_zoom;
    float item_step = 118.0f * ext_zoom;
    float selected_item_y = bar_y + 174.0f * ext_zoom;

    // PIC0 overlay banner at authentic PS3 offset when a game is focused
    if (pic_alpha_ > 0.1f && !active_pic0_path_.empty() && screen_ == Screen::Xmb) {
        const auto& pic0 = get_ext_tex(active_pic0_path_);
        if (pic0.valid()) {
            float px = anchor_x + 250.0f;
            float py = logical_h_ * (417.0f / 1080.0f);
            float max_w = std::max(320.0f, logical_w_ - px - safe_r_ - 80.0f);
            float pw = std::min(static_cast<float>(pic0.width), max_w);
            float ph = pw * (static_cast<float>(pic0.height) / std::max(1, pic0.width));
            batch_.draw_tex(pic0, px, py, pw, ph, Color::rgba(1, 1, 1, pic_alpha_ * global_a * 0.96f));
        }
    }

    // 1. Dual-column horizontal cross-fade (outgoing + incoming glide seamlessly beneath category cross-bar)
    float fade_in = smoothstep(0.0f, 1.0f, anim_col_fade_);
    bool has_above = false, has_below = false;
    if (prev_cat_ >= 0 && prev_cat_ != cur_cat_ && prev_cat_ < static_cast<int>(categories_.size()) && fade_in < 0.99f) {
        float prev_x = anchor_x + (static_cast<float>(prev_cat_) - anim_cat_) * cat_step;
        draw_xmb_column(prev_cat_, prev_x, prev_item_, bar_y, item_step, selected_item_y,
                        global_a * (1.0f - fade_in), t, false, has_above, has_below);
    }
    float cur_x = anchor_x + (static_cast<float>(cur_cat_) - anim_cat_) * cat_step;
    draw_xmb_column(cur_cat_, cur_x, anim_item_, bar_y, item_step, selected_item_y,
                    global_a * fade_in, t, true, has_above, has_below);

    // 2. Horizontal Category Cross-Bar SECOND (renders on top so items glide cleanly behind it)
    for (int i = 0; i < static_cast<int>(categories_.size()); ++i) {
        float dist = static_cast<float>(i) - anim_cat_;
        float cx = anchor_x + dist * cat_step;
        if (cx < -140.0f || cx > logical_w_ + 140.0f) continue;

        float ad = std::fabs(dist);
        float focus = std::clamp(1.0f - ad, 0.0f, 1.0f);
        float size = 86.0f + 28.0f * focus;
        float alpha = (0.64f + 0.36f * focus) * global_a;

        const auto& cat_item = categories_[i];
        draw_xmb_icon(cat_item.icontex, cat_item.theme_icon, cx, bar_y, size, Color::rgba(1, 1, 1, alpha), focus, t);

        float label_a = smoothstep(0.35f, 0.95f, focus) * global_a;
        if (label_a > 0.02f) {
            text_.draw_text(batch_, cat_item.label, cx, bar_y + size * 0.5f + 26.0f,
                            23.0f + 4.0f * focus, Color::rgba(1, 1, 1, label_a), focus > 0.5f, 1);
        }

        hits_.push_back({cx - 80.0f, bar_y - 72.0f, 160.0f, 170.0f, 1, i});
    }

    // Subtle PS3 scroll arrows when more items sit above/below viewport
    float arrow_a = global_a * fade_in;
    if (has_above) {
        const auto& au = get_icon_tex("arrow_up");
        if (au.valid()) batch_.draw_tex(au, cur_x - 14.0f, safe_t_ + 18.0f, 28.0f, 20.0f, Color::rgba(1, 1, 1, 0.55f * arrow_a));
    }
    if (has_below) {
        const auto& adn = get_icon_tex("arrow_down");
        if (adn.valid()) batch_.draw_tex(adn, cur_x - 14.0f, logical_h_ - safe_b_ - 76.0f, 28.0f, 20.0f, Color::rgba(1, 1, 1, 0.55f * arrow_a));
    }
}

void Ps3XmbRenderer::draw_rect_list_row(
    float x, float y, float w, float h, const std::string& label,
    const std::string& subtitle, const Texture& icon, bool focused, float t,
    const std::string& right_value, float alpha_mul) {
    if (alpha_mul <= 0.008f) return;
    float pulse = focused ? (0.94f + 0.06f * std::sin(t * 2.8f)) : 1.0f;
    // Authentic frameless PS3 list focus: soft horizontal luminous sheen + subtle fading top/bottom hairlines
    if (focused) {
        batch_.draw_hgrad(x - 16.0f, y + 6.0f, w + 16.0f, h - 12.0f,
                          Color::rgba(1.0f, 1.0f, 1.0f, 0.12f * pulse * alpha_mul),
                          Color::rgba(1.0f, 1.0f, 1.0f, 0.0f));
        batch_.draw_hairline_h(x - 16.0f, y + 6.0f, w + 16.0f, 1.0f, Color::rgba(1.0f, 1.0f, 1.0f, 0.20f * pulse * alpha_mul));
        batch_.draw_hairline_h(x - 16.0f, y + h - 7.0f, w + 16.0f, 1.0f, Color::rgba(1.0f, 1.0f, 1.0f, 0.16f * pulse * alpha_mul));
    }
    float tx = x + 16.0f;
    if (icon.valid()) {
        float ih = h - 24.0f;
        float iw = ih * (static_cast<float>(icon.width) / std::max(1, icon.height));
        iw = std::min(iw, 152.0f);
        batch_.draw_tex(icon, tx + 3.0f, y + (h - ih) * 0.5f + 4.0f, iw, ih,
                        Color::rgba(0, 0, 0, (focused ? 0.40f : 0.26f) * alpha_mul));
        batch_.draw_tex(icon, tx, y + (h - ih) * 0.5f, iw, ih,
                        Color::rgba(1, 1, 1, (focused ? 1.0f : 0.78f) * alpha_mul));
        tx += iw + 24.0f;
    }
    float max_tw = std::max(180.0f, w - (tx - x) - (right_value.empty() ? 24.0f : 280.0f));
    text_.draw_text(batch_, label, tx, y + h * (subtitle.empty() ? 0.5f : 0.37f),
                    focused ? 29.0f : 26.0f, Color::rgba(1, 1, 1, (focused ? 1.0f : 0.76f) * alpha_mul), focused, 0, max_tw);
    if (!subtitle.empty()) {
        text_.draw_text(batch_, subtitle, tx, y + h * 0.69f,
                        20.0f, Color::rgba(0.84f, 0.90f, 0.96f, (focused ? 0.90f : 0.62f) * alpha_mul), false, 0, max_tw);
    }
    if (!right_value.empty()) {
        text_.draw_text(batch_, right_value, x + w - 24.0f, y + h * 0.5f,
                        25.0f, Color::rgba(0.94f, 0.97f, 1.0f, (focused ? 1.0f : 0.70f) * alpha_mul), focused, 2, 260.0f);
    }
}

void Ps3XmbRenderer::draw_sub_screen(float t, float /*dt*/, float ext_alpha) {
    float a = anim_drill_ * ext_alpha;
    if (a <= 0.003f) return;
    float slide = (1.0f - anim_drill_) * 140.0f;
    float margin_x = (1.0f - settings_.safe_area_pct / 100.0f) * logical_w_ * 0.5f;

    // Subtle dark glass veil over wave
    batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0.01f, 0.02f, 0.05f, 0.28f * a));

    // Left Rail: Parent icon + back arrow breadcrumb
    float rail_x = safe_l_ + margin_x + 110.0f;
    float rail_y = safe_t_ + 122.0f;
    const auto& arrow_l = get_icon_tex("arrow_left");
    if (arrow_l.valid()) {
        batch_.draw_tex(arrow_l, rail_x - 74.0f, rail_y - 24.0f, 44.0f, 48.0f, Color::rgba(1, 1, 1, 0.85f * a));
    }
    if (cur_cat_ >= 0 && cur_cat_ < static_cast<int>(categories_.size())) {
        draw_xmb_icon(categories_[cur_cat_].icontex, categories_[cur_cat_].theme_icon,
                      rail_x + 16.0f, rail_y, 82.0f, Color::rgba(1, 1, 1, 0.82f * a), 0.0f, t);
    }
    hits_.push_back({safe_l_, rail_y - 72.0f, 180.0f, 144.0f, 7, 0});

    // Header title
    std::string heading;
    if (screen_ == Screen::SettingsSub) heading = categories_[cur_cat_].items[cat_item_idx_[cur_cat_]].label;
    else if (screen_ == Screen::TrophyGames) heading = tr("trophy_collection", "Trophy Collection");
    else if (screen_ == Screen::TrophyItems && trophy_game_idx_ < static_cast<int>(trophy_games_.size()))
        heading = trophy_games_[trophy_game_idx_].title;
    else if (screen_ == Screen::SaveDataList) heading = tr("savedata_util", "Saved Data Utility (PS3)");
    else if (screen_ == Screen::SaveStateList) heading = tr("quick_saves", "Quick Saves");
    else if (screen_ == Screen::GameDataList) heading = tr("game_data_util", "Game Data Utility");
    else heading = categories_[cur_cat_].label;

    float content_x = safe_l_ + margin_x + 230.0f + slide;
    float content_w = logical_w_ - content_x - safe_r_ - margin_x - 80.0f;
    text_.draw_text(batch_, heading, content_x + 12.0f, rail_y, 38.0f, Color::rgba(1, 1, 1, a), true, 0, content_w);
    batch_.draw_hairline_h(content_x - 16.0f, rail_y + 38.0f, content_w + 16.0f, 1.5f, Color::rgba(1, 1, 1, 0.36f * a));

    float list_top = rail_y + 56.0f;
    float view_h = logical_h_ - list_top - safe_b_ - 68.0f;
    float row_h = (screen_ == Screen::SettingsSub) ? 80.0f : 102.0f;
    float scroll_y = std::max(0.0f, (anim_sub_ - 2.0f) * (row_h + 10.0f));

    if (screen_ == Screen::EmptyMedia) {
        std::string msg = empty_media_kind_ == 1 ? tr("no_images", "There are no images.")
                        : empty_media_kind_ == 2 ? tr("no_tracks", "There are no tracks.")
                        : tr("no_videos", "There are no videos.");
        text_.draw_text(batch_, msg, content_x + content_w * 0.5f, list_top + view_h * 0.4f,
                        32.0f, Color::rgba(1, 1, 1, 0.78f * a), false, 1);
        return;
    }

    int count = 0;
    if (screen_ == Screen::SettingsSub) count = static_cast<int>(sub_rows_.size());
    else if (screen_ == Screen::TrophyGames) count = static_cast<int>(trophy_games_.size());
    else if (screen_ == Screen::TrophyItems && trophy_game_idx_ < static_cast<int>(trophy_games_.size()))
        count = static_cast<int>(trophy_games_[trophy_game_idx_].trophies.size());
    else if (screen_ == Screen::SaveDataList) count = static_cast<int>(save_data_.size());
    else if (screen_ == Screen::SaveStateList) count = static_cast<int>(save_states_.size());
    else if (screen_ == Screen::GameDataList) count = static_cast<int>(games_.size());

    if (count == 0) {
        text_.draw_text(batch_, tr("list_empty", "There is no data."),
                        content_x + content_w * 0.5f, list_top + view_h * 0.4f,
                        30.0f, Color::rgba(1, 1, 1, 0.76f * a), false, 1);
        return;
    }

    int focused_idx = (screen_ == Screen::SettingsSub) ? sub_idx_
                    : (screen_ == Screen::TrophyItems ? trophy_item_idx_ : list_idx_);

    float bot_limit = logical_h_ - safe_b_ - 34.0f;
    for (int i = 0; i < count; ++i) {
        float ry = list_top + i * (row_h + 10.0f) - scroll_y;
        float top_fade = smoothstep(list_top - row_h * 0.40f, list_top + row_h * 0.35f, ry);
        float bot_fade = smoothstep(bot_limit + row_h * 0.40f, bot_limit - row_h * 0.35f, ry + row_h);
        float row_a = a * top_fade * bot_fade;
        if (row_a <= 0.01f) continue;
        bool foc = (i == focused_idx);

        if (screen_ == Screen::SettingsSub) {
            const auto& r = sub_rows_[i];
            std::string val = (!r.is_action && r.current >= 0 && r.current < static_cast<int>(r.options.size()))
                ? r.options[r.current] : "";
            draw_rect_list_row(content_x + 68.0f, ry, content_w - 68.0f, row_h, r.label, "", Texture{}, foc, t, val, row_a);
            draw_xmb_icon("icontex/23n", "theme/icon_setting_item",
                          content_x + 28.0f, ry + row_h * 0.5f, 46.0f,
                          Color::rgba(1, 1, 1, (foc ? 1.0f : 0.76f) * row_a), foc ? 0.55f : 0.0f, t);
        } else if (screen_ == Screen::TrophyGames) {
            const auto& tg = trophy_games_[i];
            int pct = tg.total > 0 ? (tg.unlocked * 100 / tg.total) : 0;
            char sub[96];
            std::snprintf(sub, sizeof(sub), "%d%%  (%d/%d)   P:%d  G:%d  S:%d  B:%d",
                          pct, tg.unlocked, tg.total, tg.plat, tg.gold, tg.silver, tg.bronze);
            const auto& ic = tg.icon_path.empty() ? get_icon_tex("trophy_default") : get_ext_tex(tg.icon_path);
            draw_rect_list_row(content_x, ry, content_w, row_h, tg.title, sub, ic, foc, t, "", row_a);
            // Trophy progress bar
            float bx = content_x + 198.0f, by = ry + row_h - 14.0f, bw = content_w - 230.0f;
            batch_.draw_rounded_rect(bx, by, bw, 6.0f, 3.0f, Color::rgba(1, 1, 1, 0.2f * row_a));
            batch_.draw_rounded_rect(bx, by, bw * (pct / 100.0f), 6.0f, 3.0f, Color::rgba(0.45f, 0.80f, 1.0f, 0.95f * row_a));
        } else if (screen_ == Screen::TrophyItems) {
            const auto& trp = trophy_games_[trophy_game_idx_].trophies[i];
            const char* gkey = trp.hidden && !trp.unlocked ? "trophy_hidden"
                : trp.grade == 0 ? "trophy_plat" : trp.grade == 1 ? "trophy_gold"
                : trp.grade == 2 ? "trophy_silver" : "trophy_bronze";
            const auto& ic = (trp.unlocked && !trp.icon_path.empty()) ? get_ext_tex(trp.icon_path) : get_icon_tex(gkey);
            std::string nm = (trp.hidden && !trp.unlocked) ? tr("hidden_trophy", "Hidden Trophy") : trp.name;
            std::string dt = (trp.hidden && !trp.unlocked) ? "" : trp.detail;
            std::string status = trp.unlocked ? (trp.unlocked_str.empty() ? "Unlocked" : trp.unlocked_str) : tr("locked", "Locked");
            draw_rect_list_row(content_x, ry, content_w, row_h, nm, dt, ic, foc, t, status, row_a);
        } else if (screen_ == Screen::SaveDataList) {
            const auto& sd = save_data_[i];
            const auto& ic = sd.icon_path.empty() ? get_icon_tex("savedata_default") : get_ext_tex(sd.icon_path);
            draw_rect_list_row(content_x, ry, content_w, row_h, sd.title, sd.save_id + "  •  " + sd.date_str, ic, foc, t, sd.size_str, row_a);
        } else if (screen_ == Screen::SaveStateList) {
            const auto& ss = save_states_[i];
            const auto& ic = ss.thumb_path.empty() ? get_icon_tex("savedata_default") : get_ext_tex(ss.thumb_path);
            draw_rect_list_row(content_x, ry, content_w, row_h, ss.game_title, ss.slot_label + "  •  " + ss.date_str, ic, foc, t, ss.size_str, row_a);
        } else if (screen_ == Screen::GameDataList) {
            const auto& g = games_[i];
            const auto& ic = g.icon_path.empty() ? get_icon_tex("game_default") : get_ext_tex(g.icon_path);
            draw_rect_list_row(content_x, ry, content_w, row_h, g.title, g.title_id + "  •  v" + g.version, ic, foc, t, g.size_str, row_a);
        }

        if (row_a > 0.35f) hits_.push_back({content_x, ry, content_w, row_h, 3, i});
    }
}

void Ps3XmbRenderer::draw_info_bar(float t, const std::string& date_s, const std::string& time_s, float alpha_mul) {
    if (alpha_mul <= 0.02f) return;

    float pad_r = safe_r_ + (1.0f - settings_.safe_area_pct / 100.0f) * logical_w_ * 0.5f + 24.0f;
    float bar_y = safe_t_ + 24.0f;
    float bar_h = 46.0f;
    float bar_w = 306.0f;
    float bar_x = logical_w_ - pad_r - bar_w;

    // Compact sleek PS3 translucent info bar strip (no bloated empty pill!)
    batch_.draw_hgrad(bar_x - 24.0f, bar_y, bar_w + 24.0f + pad_r, bar_h,
                      Color::rgba(0.03f, 0.05f, 0.09f, 0.0f),
                      Color::rgba(0.03f, 0.05f, 0.09f, 0.42f * alpha_mul));
    batch_.draw_hairline_h(bar_x - 16.0f, bar_y, bar_w + 16.0f + pad_r, 1.1f, Color::rgba(1, 1, 1, 0.28f * alpha_mul));
    batch_.draw_hairline_h(bar_x - 16.0f, bar_y + bar_h, bar_w + 16.0f + pad_r, 1.1f, Color::rgba(1, 1, 1, 0.24f * alpha_mul));

    // Rotating subtle PS3 clock/status glyph
    const auto& busy = get_icon_tex("busy");
    if (busy.valid()) {
        batch_.draw_tex_rotated(busy, bar_x + bar_w - 22.0f, bar_y + bar_h * 0.5f, 26.0f, 26.0f, t * 0.85f,
                                Color::rgba(0.94f, 0.97f, 1.0f, 0.88f * alpha_mul));
    }

    // Clock & Date
    text_.draw_text(batch_, date_s + "  " + time_s, bar_x + bar_w - 50.0f, bar_y + bar_h * 0.5f,
                    23.0f, Color::rgba(1, 1, 1, 0.94f * alpha_mul), false, 2, 220.0f, false);

    // Battery frame (impose_plugin/tex_battery has 4 vertical frames)
    const auto& bat = get_icon_tex("battery");
    if (bat.valid()) {
        int frame = battery_pct_ >= 75 ? 0 : (battery_pct_ >= 45 ? 1 : (battery_pct_ >= 15 ? 2 : 3));
        float v0 = frame * 0.25f, v1 = v0 + 0.25f;
        Color bc = (battery_pct_ <= 15 && !battery_charging_)
            ? Color::rgba(1, 0.35f, 0.3f, 0.95f * alpha_mul)
            : Color::rgba(1, 1, 1, 0.88f * alpha_mul);
        batch_.draw_tex(bat, bar_x + 12.0f, bar_y + 10.0f, 40.0f, 25.0f, bc, 0.f, v0, 1.f, v1);
    }
    if (battery_charging_) {
        const auto& ch = get_icon_tex("charge");
        if (ch.valid()) batch_.draw_tex(ch, bar_x + 54.0f, bar_y + 13.0f, 16.0f, 20.0f, Color::rgba(0.6f, 1.0f, 0.65f, 0.9f * alpha_mul));
    }
    hits_.push_back({bar_x, bar_y, bar_w + pad_r, bar_h, 10, 0});
}

void Ps3XmbRenderer::draw_options_panel(float t, float dt) {
    float a = anim_opt_;
    float panel_w = std::min(410.0f, logical_w_ * 0.30f);
    float px = logical_w_ - panel_w * a;
    batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0, 0, 0, 0.42f * a));
    batch_.draw_hgrad(px - 28.0f, 0, 28.0f, logical_h_, Color::rgba(0, 0, 0, 0.0f), Color::rgba(0, 0, 0, 0.36f * a));
    batch_.draw_hgrad(px, 0, panel_w, logical_h_,
                      Color::rgba(0.03f, 0.05f, 0.09f, 0.92f * a),
                      Color::rgba(0.02f, 0.03f, 0.06f, 0.97f * a));
    const auto& open_opt_bg = get_icon_tex("opt_bg");
    if (open_opt_bg.valid()) {
        batch_.draw_tex(open_opt_bg, px, 0, panel_w, logical_h_, Color::rgba(1, 1, 1, 0.09f * a));
    }
    // Crisp glowing vertical left hairline
    batch_.draw_hairline_v(px, 0, logical_h_, 1.4f, Color::rgba(0.95f, 0.98f, 1.0f, 0.55f * a));

    int n = static_cast<int>(opt_labels_.size());
    float row_h = 62.0f;
    float total_h = n * row_h;
    float start_y = std::max(safe_t_ + 52.0f, (logical_h_ - total_h) * 0.5f);
    float max_scroll = std::max(0.0f, start_y + total_h - (logical_h_ - safe_b_ - 52.0f));
    float target_scroll = (total_h > logical_h_ - 140.0f)
        ? std::clamp((opt_idx_ - 4) * row_h, 0.0f, max_scroll) : 0.0f;
    if (a < 0.04f) anim_opt_scroll_ = target_scroll;
    else anim_opt_scroll_ = ease_exp(anim_opt_scroll_, target_scroll, dt, 0.055f);

    float top_edge = safe_t_ + 24.0f;
    float bot_edge = logical_h_ - safe_b_ - 24.0f;
    float pulse = 0.92f + 0.08f * std::sin(t * 2.8f);

    for (int i = 0; i < n; ++i) {
        float ry = start_y + i * row_h - anim_opt_scroll_;
        float top_fade = smoothstep(top_edge - row_h * 0.5f, top_edge + row_h * 0.55f, ry);
        float bot_fade = smoothstep(bot_edge + row_h * 0.5f, bot_edge - row_h * 0.55f, ry + row_h);
        float row_a = a * top_fade * bot_fade;
        if (row_a <= 0.01f) continue;
        bool foc = (i == opt_idx_);
        if (foc) {
            batch_.draw_hgrad(px + 2.0f, ry + 6.0f, panel_w - 2.0f, row_h - 12.0f,
                              Color::rgba(1, 1, 1, 0.16f * pulse * row_a),
                              Color::rgba(1, 1, 1, 0.02f * row_a));
            batch_.draw_hairline_h(px + 8.0f, ry + 6.0f, panel_w - 16.0f, 1.0f, Color::rgba(1, 1, 1, 0.28f * pulse * row_a));
            batch_.draw_hairline_h(px + 8.0f, ry + row_h - 7.0f, panel_w - 16.0f, 1.0f, Color::rgba(1, 1, 1, 0.22f * pulse * row_a));
        }
        text_.draw_text(batch_, opt_labels_[i], px + 44.0f, ry + row_h * 0.5f,
                        foc ? 28.0f : 25.0f, Color::rgba(1, 1, 1, (foc ? 1.0f : 0.72f) * row_a), foc, 0, panel_w - 64.0f);
        if (row_a > 0.35f) hits_.push_back({px, ry, panel_w, row_h, 4, i});
    }
}

void Ps3XmbRenderer::draw_dialog(float t) {
    float a = anim_dlg_;
    float cx = logical_w_ * 0.5f;
    float pulse = 0.88f + 0.12f * std::sin(t * 2.8f);
    const DialogKind rk = dlg_render_kind_;

    const auto& confirm_ic = get_icon_tex(settings_.swap_confirm ? "circle" : "cross");
    const auto& back_ic    = get_icon_tex(settings_.swap_confirm ? "cross" : "circle");

    // 1. Authentic Full-Screen PS3 Two-Column Information Screen (ZERO popup card, ZERO blue OK button!)
    if (rk == DialogKind::GameInfo || rk == DialogKind::SystemInfo) {
        batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0.01f, 0.02f, 0.04f, 0.88f * a));

        float top_line_y = safe_t_ + 112.0f;
        float bot_line_y = logical_h_ - safe_b_ - 98.0f;
        float line_pad = 56.0f;
        batch_.draw_hairline_h(line_pad, top_line_y, logical_w_ - line_pad * 2.0f, 1.6f, Color::rgba(1, 1, 1, 0.48f * a));
        batch_.draw_hairline_h(line_pad, bot_line_y, logical_w_ - line_pad * 2.0f, 1.6f, Color::rgba(1, 1, 1, 0.48f * a));

        text_.draw_text(batch_, dlg_title_, cx, top_line_y - 44.0f, 34.0f, Color::rgba(1, 1, 1, a), true, 1, logical_w_ - 180.0f);

        float row_step = 52.0f;
        float table_h = dlg_rows_.size() * row_step;
        float start_y = top_line_y + ((bot_line_y - top_line_y) - table_h) * 0.5f + 24.0f;
        for (size_t i = 0; i < dlg_rows_.size(); ++i) {
            float ry = start_y + i * row_step;
            text_.draw_text(batch_, dlg_rows_[i].first, cx - 32.0f, ry, 25.0f,
                            Color::rgba(0.80f, 0.86f, 0.94f, 0.86f * a), false, 2, logical_w_ * 0.36f);
            text_.draw_text(batch_, dlg_rows_[i].second, cx + 32.0f, ry, 26.0f,
                            Color::rgba(1, 1, 1, a), true, 0, logical_w_ * 0.42f);
        }

        float py = bot_line_y + 46.0f;
        if (back_ic.valid()) batch_.draw_tex(back_ic, cx - 56.0f, py - 13.0f, 26.0f, 26.0f, Color::rgba(1, 1, 1, 0.92f * a));
        text_.draw_text(batch_, tr("hint_back", "Back"), cx - 18.0f, py, 23.0f, Color::rgba(1, 1, 1, 0.92f * a), false, 0, 180.0f);
        hits_.push_back({0.0f, 0.0f, logical_w_, logical_h_, 5, 0});
        return;
    }

    // 2. Authentic Full-Width PS3 Horizontal Hairline Confirmation / Notice Band (ZERO rounded card, ZERO blue buttons!)
    batch_.draw_solid(0, 0, logical_w_, logical_h_, Color::rgba(0, 0, 0, 0.58f * a));

    float band_h = (rk == DialogKind::TouchTutorial) ? 410.0f : 310.0f;
    float band_y = (logical_h_ - band_h) * 0.5f;

    // Translucent dark horizontal band spanning full width
    batch_.draw_vgrad(0, band_y, logical_w_, band_h * 0.5f,
                      Color::rgba(0.02f, 0.03f, 0.06f, 0.78f * a),
                      Color::rgba(0.02f, 0.03f, 0.06f, 0.88f * a));
    batch_.draw_vgrad(0, band_y + band_h * 0.5f, logical_w_, band_h * 0.5f,
                      Color::rgba(0.02f, 0.03f, 0.06f, 0.88f * a),
                      Color::rgba(0.02f, 0.03f, 0.06f, 0.78f * a));

    // Top & bottom crisp glowing horizontal white hairlines edge-to-edge
    batch_.draw_hairline_h(0.0f, band_y, logical_w_, 1.5f, Color::rgba(1, 1, 1, 0.62f * a));
    batch_.draw_hairline_h(0.0f, band_y + band_h, logical_w_, 1.5f, Color::rgba(1, 1, 1, 0.62f * a));

    text_.draw_text(batch_, dlg_title_, cx, band_y + 62.0f, 31.0f, Color::rgba(1, 1, 1, a), true, 1, logical_w_ - 160.0f);

    // Multi-line body text
    float ly = band_y + 124.0f;
    size_t pos = 0;
    while (pos < dlg_body_.size()) {
        size_t nl = dlg_body_.find('\n', pos);
        std::string line = (nl == std::string::npos) ? dlg_body_.substr(pos) : dlg_body_.substr(pos, nl - pos);
        text_.draw_text(batch_, line, cx, ly, 25.0f, Color::rgba(0.92f, 0.95f, 1.0f, 0.94f * a), false, 1, logical_w_ - 200.0f);
        ly += 42.0f;
        if (nl == std::string::npos) break;
        pos = nl + 1;
    }

    bool two_btn = (rk == DialogKind::ExitConfirm || rk == DialogKind::DeleteGameConfirm ||
                    rk == DialogKind::DeleteSaveConfirm || rk == DialogKind::DeleteStateConfirm ||
                    rk == DialogKind::RestoreConfirm || rk == DialogKind::BrowserConfirm);
    float choice_y = band_y + band_h - 68.0f;
    if (two_btn) {
        float x0 = cx - 150.0f;
        float x1 = cx + 150.0f;
        if (dlg_btn_ == 0) {
            batch_.set_blend_additive(true);
            batch_.draw_circle_glow(x0, choice_y, 64.0f, Color::rgba(0.90f, 0.95f, 1.0f, 0.18f * pulse * a));
            batch_.set_blend_additive(false);
        } else {
            batch_.set_blend_additive(true);
            batch_.draw_circle_glow(x1, choice_y, 64.0f, Color::rgba(0.90f, 0.95f, 1.0f, 0.18f * pulse * a));
            batch_.set_blend_additive(false);
        }
        text_.draw_text(batch_, tr("yes", "Yes"), x0, choice_y,
                        dlg_btn_ == 0 ? 31.0f : 27.0f,
                        Color::rgba(1, 1, 1, (dlg_btn_ == 0 ? 1.0f : 0.54f) * a), dlg_btn_ == 0, 1);
        hits_.push_back({x0 - 110.0f, choice_y - 34.0f, 220.0f, 68.0f, 5, 0});

        text_.draw_text(batch_, tr("no", "No"), x1, choice_y,
                        dlg_btn_ == 1 ? 31.0f : 27.0f,
                        Color::rgba(1, 1, 1, (dlg_btn_ == 1 ? 1.0f : 0.54f) * a), dlg_btn_ == 1, 1);
        hits_.push_back({x1 - 110.0f, choice_y - 34.0f, 220.0f, 68.0f, 6, 1});
    } else {
        batch_.set_blend_additive(true);
        batch_.draw_circle_glow(cx, choice_y, 76.0f, Color::rgba(0.90f, 0.95f, 1.0f, 0.24f * pulse * a));
        batch_.set_blend_additive(false);
        text_.draw_text(batch_, tr("ok", "OK"), cx, choice_y, 31.0f, Color::rgba(1, 1, 1, a), true, 1);
        hits_.push_back({cx - 110.0f, choice_y - 34.0f, 220.0f, 68.0f, 5, 0});
    }

    // Subtle PS3 prompts beneath bottom hairline
    float hy = band_y + band_h + 38.0f;
    if (two_btn) {
        if (confirm_ic.valid()) batch_.draw_tex(confirm_ic, cx - 146.0f, hy - 12.0f, 24.0f, 24.0f, Color::rgba(1, 1, 1, 0.88f * a));
        text_.draw_text(batch_, tr("hint_enter", "Enter"), cx - 112.0f, hy, 21.0f, Color::rgba(1, 1, 1, 0.84f * a), false, 0, 120.0f);
        if (back_ic.valid()) batch_.draw_tex(back_ic, cx + 28.0f, hy - 12.0f, 24.0f, 24.0f, Color::rgba(1, 1, 1, 0.88f * a));
        text_.draw_text(batch_, tr("hint_back", "Back"), cx + 62.0f, hy, 21.0f, Color::rgba(1, 1, 1, 0.84f * a), false, 0, 120.0f);
    } else {
        if (confirm_ic.valid()) batch_.draw_tex(confirm_ic, cx - 54.0f, hy - 12.0f, 24.0f, 24.0f, Color::rgba(1, 1, 1, 0.88f * a));
        text_.draw_text(batch_, tr("hint_enter", "Enter"), cx - 20.0f, hy, 21.0f, Color::rgba(1, 1, 1, 0.84f * a), false, 0, 120.0f);
    }
}

void Ps3XmbRenderer::draw_toast(float /*t*/) {
    float a = std::min(1.0f, toast_timer_ * 2.5f);
    float slide = (1.0f - a) * 32.0f;
    float tw = 440.0f, th = 62.0f;
    float tx = logical_w_ - safe_r_ - tw - 28.0f + slide;
    float ty = safe_t_ + 94.0f;
    batch_.draw_hgrad(tx, ty, tw, th,
                      Color::rgba(0.05f, 0.08f, 0.14f, 0.84f * a),
                      Color::rgba(0.03f, 0.05f, 0.10f, 0.92f * a));
    batch_.draw_hairline_v(tx, ty, th, 2.0f, Color::rgba(0.92f, 0.96f, 1.0f, 0.65f * a));
    batch_.draw_hairline_h(tx, ty, tw, 1.0f, Color::rgba(1, 1, 1, 0.24f * a));
    batch_.draw_hairline_h(tx, ty + th, tw, 1.0f, Color::rgba(1, 1, 1, 0.24f * a));
    float text_x = tx + 24.0f;
    const auto& ni = get_icon_tex("notif_info");
    if (ni.valid()) {
        batch_.draw_tex(ni, tx + 16.0f, ty + (th - 32.0f) * 0.5f, 32.0f, 32.0f, Color::rgba(1, 1, 1, 0.92f * a));
        text_x = tx + 60.0f;
    }
    text_.draw_text(batch_, toast_text_, text_x, ty + th * 0.5f, 22.0f, Color::rgba(1, 1, 1, a), false, 0, tw - (text_x - tx) - 20.0f);
}

void Ps3XmbRenderer::draw_touch_hints(float alpha_mul) {
    if (alpha_mul <= 0.02f) return;
    // Authentic floating PS3 bottom button prompts (ZERO heavy dark pill box!)
    float hy = logical_h_ - safe_b_ - 42.0f;
    float cx = logical_w_ * 0.5f;
    bool has_opts = current_supports_options();
    const auto& confirm_ic = get_icon_tex(settings_.swap_confirm ? "circle" : "cross");
    const auto& back_ic    = get_icon_tex(settings_.swap_confirm ? "cross" : "circle");
    const auto& tri        = get_icon_tex("triangle");
    const Color ic_col = Color::rgba(1, 1, 1, 0.90f * alpha_mul);
    const Color tx_col = Color::rgba(1, 1, 1, 0.88f * alpha_mul);

    if (has_opts) {
        if (confirm_ic.valid()) batch_.draw_tex(confirm_ic, cx - 266.0f, hy - 12.0f, 24.0f, 24.0f, ic_col);
        text_.draw_text(batch_, tr("hint_enter", "Enter"), cx - 234.0f, hy, 20.0f, tx_col, false, 0, 140.0f);

        if (back_ic.valid()) batch_.draw_tex(back_ic, cx - 64.0f, hy - 12.0f, 24.0f, 24.0f, ic_col);
        text_.draw_text(batch_, tr("hint_back", "Back"), cx - 32.0f, hy, 20.0f, tx_col, false, 0, 140.0f);
        hits_.push_back({cx - 84.0f, hy - 26.0f, 168.0f, 52.0f, 8, 0});

        if (tri.valid()) batch_.draw_tex(tri, cx + 118.0f, hy - 12.0f, 24.0f, 24.0f, ic_col);
        text_.draw_text(batch_, tr("hint_options", "Options"), cx + 150.0f, hy, 20.0f, tx_col, false, 0, 150.0f);
        hits_.push_back({cx + 100.0f, hy - 26.0f, 198.0f, 52.0f, 9, 0});
    } else {
        if (confirm_ic.valid()) batch_.draw_tex(confirm_ic, cx - 156.0f, hy - 12.0f, 24.0f, 24.0f, ic_col);
        text_.draw_text(batch_, tr("hint_enter", "Enter"), cx - 124.0f, hy, 20.0f, tx_col, false, 0, 140.0f);

        if (back_ic.valid()) batch_.draw_tex(back_ic, cx + 34.0f, hy - 12.0f, 24.0f, 24.0f, ic_col);
        text_.draw_text(batch_, tr("hint_back", "Back"), cx + 66.0f, hy, 20.0f, tx_col, false, 0, 140.0f);
        hits_.push_back({cx + 16.0f, hy - 26.0f, 168.0f, 52.0f, 8, 0});
    }
}

void Ps3XmbRenderer::set_strings(const std::unordered_map<std::string, std::string>& strings) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (strings_ == strings) return;
    strings_ = strings;
    text_.clear_shaped_cache();
    if (initialized_) {
        int saved_sub_idx = sub_idx_;
        rebuild_categories();
        if (screen_ == Screen::SettingsSub) {
            build_settings_sub(sub_group_);
            sub_idx_ = std::clamp(saved_sub_idx, 0, std::max(0, static_cast<int>(sub_rows_.size()) - 1));
            anim_sub_ = static_cast<float>(sub_idx_);
        }
    }
}

void Ps3XmbRenderer::set_games(const std::vector<GameEntry>& games) {
    std::lock_guard<std::mutex> lock(mutex_);
    games_ = games;
    if (last_focused_game_ >= static_cast<int>(games_.size())) {
        last_focused_game_ = -1;
        pending_pic1_path_.clear();
        active_pic1_path_.clear();
        active_pic0_path_.clear();
    }
    if (initialized_) {
        rebuild_categories();
        notify_game_focus();
    }
}

void Ps3XmbRenderer::set_trophies(const std::vector<TrophyGameEntry>& trophies) {
    std::lock_guard<std::mutex> lock(mutex_);
    trophy_games_ = trophies;
}

void Ps3XmbRenderer::set_save_data(const std::vector<SaveDataEntry>& saves) {
    std::lock_guard<std::mutex> lock(mutex_);
    save_data_ = saves;
    if (list_idx_ >= static_cast<int>(save_data_.size())) list_idx_ = std::max(0, static_cast<int>(save_data_.size()) - 1);
}

void Ps3XmbRenderer::set_save_states(const std::vector<SaveStateEntry>& states) {
    std::lock_guard<std::mutex> lock(mutex_);
    save_states_ = states;
    if (list_idx_ >= static_cast<int>(save_states_.size())) list_idx_ = std::max(0, static_cast<int>(save_states_.size()) - 1);
}

void Ps3XmbRenderer::set_settings(const XmbSettings& settings) {
    std::lock_guard<std::mutex> lock(mutex_);
    settings_ = settings;
    vp_dirty_ = true;
    if (screen_ == Screen::SettingsSub) build_settings_sub(sub_group_);
}

void Ps3XmbRenderer::set_status(int battery_pct, bool charging, bool wifi, bool bt, bool muted,
                                const std::string& user_name, const std::string& free_space) {
    std::lock_guard<std::mutex> lock(mutex_);
    battery_pct_ = battery_pct;
    battery_charging_ = charging;
    wifi_on_ = wifi;
    bt_on_ = bt;
    muted_ = muted;
    if (!user_name.empty()) user_name_ = user_name;
    free_space_ = free_space;
}

void Ps3XmbRenderer::set_system_info(const std::string& app_ver, const std::string& fw_ver,
                                     const std::string& device_info, const std::string& storage_info) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!app_ver.empty()) app_ver_ = app_ver;
    if (!fw_ver.empty()) fw_ver_ = fw_ver;
    device_info_ = device_info;
    storage_info_ = storage_info;
}

void Ps3XmbRenderer::set_touch_mode(bool active, bool show_tutorial) {
    std::lock_guard<std::mutex> lock(mutex_);
    touch_mode_ = active;
    if (show_tutorial && dlg_kind_ == DialogKind::None) {
        dlg_kind_ = DialogKind::TouchTutorial;
        dlg_title_ = tr("touch_guide_title", "Touch & Controls Guide");
        dlg_body_ = tr("touch_guide_body",
            "Swipe Left/Right: Switch category\nSwipe Up/Down: Scroll items\nTap: Select or confirm\nLong press: Options menu\nTwo-finger tap: Back");
        dlg_btn_ = 0;
    }
}

void Ps3XmbRenderer::set_loading_mode(bool loading, float progress, const std::string& label) {
    std::lock_guard<std::mutex> lock(mutex_);
    loading_mode_ = loading;
    loading_progress_ = progress;
    loading_label_ = label;
}

void Ps3XmbRenderer::trigger_transition(int kind) {
    std::lock_guard<std::mutex> lock(mutex_);
    trans_kind_ = kind;
    trans_time_ = 0.0f;
    launch_fired_ = false;
    exit_fired_ = false;
    if (kind == 0 || kind == 1) {
        anim_xmb_enter_ = 0.0f;
        anim_col_fade_ = 0.0f;
    }
}

void Ps3XmbRenderer::show_toast(const std::string& message) {
    std::lock_guard<std::mutex> lock(mutex_);
    toast_text_ = message;
    toast_timer_ = 2.6f;
}

void Ps3XmbRenderer::set_state(int cat, int item) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (categories_.empty()) return;
    prev_cat_ = -1;
    cur_cat_ = std::clamp(cat, 0, static_cast<int>(categories_.size()) - 1);
    anim_cat_ = static_cast<float>(cur_cat_);
    int max_i = std::max(0, static_cast<int>(categories_[cur_cat_].items.size()) - 1);
    cat_item_idx_[cur_cat_] = std::clamp(item, 0, max_i);
    anim_item_ = static_cast<float>(cat_item_idx_[cur_cat_]);
    notify_game_focus();
}

std::pair<int, int> Ps3XmbRenderer::get_state() const {
    std::lock_guard<std::mutex> lock(mutex_);
    if (categories_.empty()) return {5, 0};
    return {cur_cat_, cat_item_idx_[cur_cat_]};
}

}  // namespace ps3xmb
