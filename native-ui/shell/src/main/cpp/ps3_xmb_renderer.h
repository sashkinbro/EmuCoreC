// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#pragma once

#include "ps3_gl.h"
#include "ps3_text_renderer.h"
#include "ps3_wave_renderer.h"
#include "ps3_xmb_state.h"

#include <ctime>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

namespace ps3xmb {

// Host callbacks implemented in ps3_xmb_jni.cpp
void host_play_sound(SoundId id);
void host_game_focused(int index);
void host_game_selected(int index);
void host_save_state_selected(int index);
void host_delete_game(int index);
void host_delete_save_data(int index);
void host_delete_save_state(int index);
void host_open_installer();
void host_open_firmware_update();
void host_open_browser(const std::string& url);
void host_settings_changed(const XmbSettings& s);
void host_exit_requested();

class Ps3XmbRenderer {
public:
    bool init(const std::string& resource_root);
    void resize(int width, int height);
    void set_safe_area(float left_px, float top_px, float right_px, float bottom_px);
    void draw(float time_sec);

    void key_pressed(KeyCode key);
    void touch_tap(float norm_x, float norm_y);
    void touch_swipe(int direction); // 0=up, 1=down, 2=left, 3=right

    void set_strings(const std::unordered_map<std::string, std::string>& strings);
    void set_games(const std::vector<GameEntry>& games);
    void set_trophies(const std::vector<TrophyGameEntry>& trophies);
    void set_save_data(const std::vector<SaveDataEntry>& saves);
    void set_save_states(const std::vector<SaveStateEntry>& states);
    void set_settings(const XmbSettings& settings);
    void set_status(int battery_pct, bool charging, bool wifi, bool bt, bool muted,
                    const std::string& user_name, const std::string& free_space);
    void set_system_info(const std::string& app_ver, const std::string& fw_ver,
                         const std::string& device_info, const std::string& storage_info);
    void set_touch_mode(bool active, bool show_tutorial);
    void set_loading_mode(bool loading, float progress, const std::string& label);
    void trigger_transition(int kind); // -1=none, 0=coldboot, 1=return_from_game, 2=gameboot, 3=shutdown
    void show_toast(const std::string& message);
    void set_state(int cat, int item);
    std::pair<int, int> get_state() const;
    void shutdown();

private:
    enum class Screen {
        Xmb,
        SettingsSub,
        TrophyGames,
        TrophyItems,
        SaveDataList,
        SaveStateList,
        GameDataList,
        EmptyMedia,
    };

    enum class DialogKind {
        None,
        ExitConfirm,
        DeleteGameConfirm,
        DeleteSaveConfirm,
        DeleteStateConfirm,
        RestoreConfirm,
        BrowserConfirm,
        GameInfo,
        SystemInfo,
        Notice,
        TouchTutorial,
    };

    struct XmbItem {
        std::string key;
        std::string label;
        std::string subtitle;
        std::string icon_name;   // icontex ("6n"), RCO key, or fallback
        std::string theme_icon;  // theme/icon_* for Air Paint (01.p3t)
        std::string icon_path;   // external game ICON0 / thumb
        int kind = 0;            // 0=normal, 1=game, 2=setting_sub, 3=action
        int payload = 0;
        bool is_setting_toggle = false;
    };

    struct Category {
        std::string key;
        std::string label;
        std::string icontex;     // "1n".."8n" or "psn"
        std::string theme_icon;  // "icon_user" etc.
        std::vector<XmbItem> items;
    };

    struct SettingRow {
        int id = 0;
        std::string label;
        std::vector<std::string> options;
        int current = 0;
        bool is_action = false;
    };

    struct HitRect {
        float x, y, w, h;
        int kind = 0; // 1=cat, 2=item, 3=sub_row, 4=opt_row, 5=dlg_yes, 6=dlg_no, 7=back, 8=hint_back, 9=hint_opt, 10=power
        int index = 0;
    };

    std::string tr(const std::string& key, const std::string& fallback) const;
    void rebuild_categories();
    void build_settings_sub(int group_id);
    void apply_setting_value(int setting_id, int value);
    int get_setting_value(int setting_id) const;
    void open_options_for_current();
    void exec_option(int opt_idx);
    void exec_confirm();
    void exec_back();
    void notify_game_focus();

    void apply_viewport();
    void load_textures();
    const Texture& get_icon_tex(const std::string& name);
    const Texture& get_ext_tex(const std::string& path);
    void update_pic_backdrop(float dt);
    void get_clock_and_date(int& out_month, float& out_hour_f, std::string& out_date, std::string& out_time);

    void draw_coldboot(float t);
    void draw_xmb(float t, float dt, float ext_alpha = 1.0f, float ext_zoom = 1.0f);
    void draw_xmb_column(int cat_idx, float col_x, float item_scroll, float bar_y,
                         float item_step, float selected_item_y, float col_a, float t,
                         bool record_hits, bool& has_above, bool& has_below);
    void draw_sub_screen(float t, float dt, float ext_alpha = 1.0f);
    void draw_info_bar(float t, const std::string& date_s, const std::string& time_s, float alpha_mul = 1.0f);
    void draw_options_panel(float t, float dt);
    void draw_dialog(float t);
    void draw_toast(float t);
    void draw_touch_hints(float alpha_mul = 1.0f);
    void draw_loading_screen(float t);
    void draw_gameboot_overlay(float t);
    void draw_shutdown_overlay(float t);
    bool current_supports_options() const;
    void draw_xmb_icon(const std::string& icontex, const std::string& theme_icon,
                       float cx, float cy, float size, const Color& tint, float focus_glow, float t);
    void draw_rect_list_row(float x, float y, float w, float h, const std::string& label,
                            const std::string& subtitle, const Texture& icon, bool focused, float t,
                            const std::string& right_value = "", float alpha_mul = 1.0f);

    std::string resource_root_;
    QuadBatch batch_;
    WaveRenderer wave_;
    TextRenderer text_;

    std::unordered_map<std::string, Texture> pack_tex_;
    std::unordered_map<std::string, Texture> ext_tex_;
    std::vector<std::string> ext_lru_;

    std::unordered_map<std::string, std::string> strings_;
    std::vector<Category> categories_;
    std::vector<GameEntry> games_;
    std::vector<TrophyGameEntry> trophy_games_;
    std::vector<SaveDataEntry> save_data_;
    std::vector<SaveStateEntry> save_states_;
    XmbSettings settings_;

    // Layout & adaptive canvas (matches EmuCoreA/EmuCoreV two-axis scaling)
    int surf_w_ = 1920, surf_h_ = 1080;
    int vp_x_ = 0, vp_y_ = 0, vp_w_ = 1920, vp_h_ = 1080;
    float logical_w_ = 1494.0f, logical_h_ = 840.0f;
    float safe_l_px_ = 0.f, safe_t_px_ = 0.f, safe_r_px_ = 0.f, safe_b_px_ = 0.f;
    float safe_l_ = 0.f, safe_t_ = 0.f, safe_r_ = 0.f, safe_b_ = 0.f;
    bool vp_dirty_ = true;

    // Navigation state
    int cur_cat_ = 5;  // Game (default focused category like PS3!)
    std::vector<int> cat_item_idx_;
    Screen screen_ = Screen::Xmb;
    int sub_group_ = 0;
    std::vector<SettingRow> sub_rows_;
    int sub_idx_ = 0;
    int trophy_game_idx_ = 0;
    int trophy_item_idx_ = 0;
    int list_idx_ = 0;
    int empty_media_kind_ = 0;

    // Smooth animation positions
    float anim_cat_ = 5.0f;
    float anim_item_ = 0.0f;
    int prev_cat_ = -1;
    float prev_item_ = 0.0f;
    float anim_sub_ = 0.0f;
    float anim_drill_ = 0.0f; // 0=XMB, 1=sub-screen
    float anim_col_fade_ = 1.0f; // smooth vertical column fade when switching categories
    float anim_xmb_enter_ = 1.0f; // smooth XMB cross-bar glide-in after coldboot
    float anim_opt_ = 0.0f;   // 0=closed, 1=open
    float anim_opt_scroll_ = 0.0f;
    float anim_dlg_ = 0.0f;   // 0=closed, 1=open
    float pic_alpha_ = 0.0f;
    float prev_pic1_alpha_ = 0.0f;
    std::string active_pic1_path_;
    std::string prev_pic1_path_;
    std::string active_pic0_path_;
    std::string pending_pic1_path_;
    float pic_settle_timer_ = 0.0f;
    int last_focused_game_ = -1;

    // Options menu
    bool opt_open_ = false;
    int opt_idx_ = 0;
    int opt_context_ = 0; // 0=game, 1=save_data, 2=save_state, 3=setting_picker
    int picker_setting_id_ = -1;
    std::vector<std::string> opt_labels_;

    // Modal dialog
    DialogKind dlg_kind_ = DialogKind::None;
    DialogKind dlg_render_kind_ = DialogKind::None;
    int dlg_btn_ = 0; // 0=Yes/OK, 1=No/Cancel
    std::string dlg_title_;
    std::string dlg_body_;
    std::vector<std::pair<std::string, std::string>> dlg_rows_;
    std::string pending_browser_url_;

    // Toast
    std::string toast_text_;
    float toast_timer_ = 0.0f;

    // Coldboot / Gameboot / Return / Shutdown transitions
    int trans_kind_ = 0;   // -1=none, 0=coldboot, 1=return, 2=gameboot, 3=shutdown
    float trans_time_ = 0.0f;
    int launch_game_idx_ = -1;
    int launch_state_idx_ = -1;
    bool launch_fired_ = false;
    bool exit_fired_ = false;

    // 1-second clock/date formatting cache (avoids localtime_r + snprintf twice every frame)
    std::time_t cached_clock_sec_ = 0;
    int cached_date_fmt_ = -1;
    bool cached_time_24h_ = true;
    int cached_month_ = 8;
    float cached_hour_f_ = 12.0f;
    std::string cached_date_s_;
    std::string cached_time_s_;
    bool logged_gl_error_ = false;

    // Loading gate (while pack builds on first run)
    bool loading_mode_ = false;
    float loading_progress_ = 0.0f;
    std::string loading_label_;

    // Status bar
    int battery_pct_ = 100;
    bool battery_charging_ = false;
    bool wifi_on_ = true;
    bool bt_on_ = false;
    bool muted_ = false;
    std::string user_name_ = "User 1";
    std::string free_space_;
    std::string app_ver_ = "0.1.3";
    std::string fw_ver_ = "4.93";
    std::string device_info_;
    std::string storage_info_;
    bool touch_mode_ = true;

    // Hit testing & auto-dim power save
    std::vector<HitRect> hits_;
    float last_time_ = -1.0f;
    float cur_time_ = 0.0f;
    float idle_sec_ = 0.0f;
    float dim_alpha_ = 0.0f;
    bool initialized_ = false;
    mutable std::mutex mutex_;
};

}  // namespace ps3xmb
