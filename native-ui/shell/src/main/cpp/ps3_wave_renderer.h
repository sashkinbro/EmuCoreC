// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#pragma once

#include "ps3_gl.h"
#include <array>
#include <string>
#include <vector>

namespace ps3xmb {

struct MonthPalette {
    Color day_top, day_mid, day_bot;
    Color night_top, night_mid, night_bot;
};

struct WaveTransitionParams {
    float sky_black_blend = 0.0f;   // 0=monthly sky, 1=override/coldboot1 or override/black pure black
    float wave_bright = 1.0f;       // 0..1.35 (coldboot1=0.51, coldboot2=0.70, gameboot1=1.09, gameboot3=0.0)
    float wave_z_offset = 0.0f;     // 0=normal (-2.75), -0.55=distant calm, +1.65=gameboot3 fly-through
    float wave_speed_mul = 1.0f;    // 1.0=normal, 2.0=gameboot1 TIMESTEP=4, 0.20=shutdown damping
    float wave_perturb = 1.0f;      // 0.0=coldboot1 smooth unperturbed cloth, 1.0=full XMB wave
    float wave_surge = 0.0f;        // dramatic sweep deformation
    float skip_bloom_factor = 0.0f; // >=0.95 skips quarter-res bloom pass (e.g., opaque PIC1 backdrop)
};

class WaveRenderer {
public:
    bool init(const std::string& resource_root);
    void shutdown();

    // theme_style: 0=Original (silk 3.00+), 1=Classic (thin ribbons), 2=Air Paint (01.p3t)
    // color_index: 0=Original (Monthly auto), 1..12=Jan..Dec
    // bg_mode: 0=Original (time-of-day), 1=Classic (bright), 2=Night/Dark
    // wave_mode: 0=Normal, 1=Slow, 2=Static, 3=Off
    void draw(
        float logical_w,
        float logical_h,
        int vp_x,
        int vp_y,
        int vp_w,
        int vp_h,
        float time_sec,
        int month_1_12,
        float hour_of_day,
        int theme_style,
        int color_index,
        int bg_mode,
        int wave_mode,
        bool sparkles_enabled,
        const WaveTransitionParams& tp = {});

    Color current_accent() const { return cur_accent_; }

private:
    void load_palettes(const std::string& wave_params_json);
    void init_particles();
    void ensure_bloom_fbos(int surf_w, int surf_h);
    void destroy_bloom_fbos();
    void compute_colors(int month_1_12, float hour_of_day, int color_index, int bg_mode,
                        Color& out_top, Color& out_mid, Color& out_bot, Color& out_wave);

    GLuint prog_bg_ = 0;
    GLuint prog_silk_ = 0;
    GLuint prog_classic_ = 0;
    GLuint prog_particles_ = 0;
    GLuint prog_blur_ = 0;
    GLuint vao_ribbon_ = 0;
    GLuint vbo_ribbon_ = 0;
    GLuint ebo_ribbon_ = 0;
    GLsizei idx_count_ = 0;

    GLuint vao_ribbon_low_ = 0;
    GLuint vbo_ribbon_low_ = 0;
    GLuint ebo_ribbon_low_ = 0;
    GLsizei idx_count_low_ = 0;

    GLuint vao_pts_ = 0;
    GLuint vbo_pts_ = 0;
    GLuint vao_bg_ = 0;
    GLuint vbo_bg_ = 0;

    // Quarter-res HDR chromatic bloom FBOs (HDR.mnu)
    GLuint fbo_bloom_a_ = 0, tex_bloom_a_ = 0;
    GLuint fbo_bloom_b_ = 0, tex_bloom_b_ = 0;
    int bloom_w_ = 0, bloom_h_ = 0;
    bool bloom_ready_ = false;

    // Sony QGL lookup textures (lines.qrc)
    Texture tex_freslut_;
    Texture tex_noise_;
    Texture tex_irid_;

    GLint u_bg_top_ = -1, u_bg_mid_ = -1, u_bg_bot_ = -1, u_bg_time_ = -1, u_bg_black_ = -1;
    GLint u_silk_time_ = -1, u_silk_col_ = -1, u_silk_layer_ = -1, u_silk_aspect_ = -1;
    GLint u_silk_bright_ = -1, u_silk_surge_ = -1, u_silk_perturb_ = -1, u_silk_zoff_ = -1;
    GLint u_silk_fres_ = -1, u_silk_has_fres_ = -1, u_silk_noise_ = -1, u_silk_has_noise_ = -1;
    GLint u_cls_time_ = -1, u_cls_col_ = -1, u_cls_layer_ = -1, u_cls_aspect_ = -1, u_cls_surge_ = -1, u_cls_zoff_ = -1;
    GLint u_pt_time_ = -1, u_pt_aspect_ = -1, u_pt_alpha_ = -1, u_pt_irid_ = -1, u_pt_has_irid_ = -1;
    GLint u_blur_tex_ = -1, u_blur_dir_ = -1, u_blur_chrom_ = -1, u_blur_gain_ = -1;

    std::array<MonthPalette, 12> months_{};
    Color cur_accent_ = Color::rgb8(10, 104, 187);

    struct Particle {
        float x, y, z;
        float speed, size, phase, drift;
    };
    std::vector<Particle> particles_;
    float sim_time_ = 0.0f;
    float last_time_ = -1.0f;
};

}  // namespace ps3xmb
