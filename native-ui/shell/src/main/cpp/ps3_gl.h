// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#pragma once

#include <GLES3/gl3.h>
#include <cstdint>
#include <string>
#include <unordered_map>
#include <vector>

namespace ps3xmb {

struct Texture {
    GLuint id = 0;
    int width = 0;
    int height = 0;
    bool valid() const { return id != 0; }
};

struct Color {
    float r = 1.0f, g = 1.0f, b = 1.0f, a = 1.0f;
    static Color rgba(float r_, float g_, float b_, float a_ = 1.0f) { return {r_, g_, b_, a_}; }
    static Color rgb8(int r_, int g_, int b_, float a_ = 1.0f) {
        return {r_ / 255.0f, g_ / 255.0f, b_ / 255.0f, a_};
    }
    Color with_alpha(float a_) const { return {r, g, b, a_}; }
};

GLuint compile_program(const char* vs_src, const char* fs_src, const char* tag);
bool load_png_rgba(const std::string& path, int& w, int& h, std::vector<uint8_t>& out);
Texture upload_rgba_texture(int w, int h, const uint8_t* rgba, bool clamp = true, bool mipmaps = false);
void destroy_texture(Texture& tex);

class QuadBatch {
public:
    bool init();
    void shutdown();

    void begin(float logical_w, float logical_h);
    void set_blend_additive(bool additive);
    void push_clip(int x, int y, int w, int h);
    void pop_clip();

    void draw_solid(float x, float y, float w, float h, const Color& c);
    void draw_vgrad(float x, float y, float w, float h, const Color& top, const Color& bot);
    void draw_hgrad(float x, float y, float w, float h, const Color& left, const Color& right);
    void draw_rounded_rect(float x, float y, float w, float h, float radius, const Color& c);
    void draw_rounded_border(float x, float y, float w, float h, float radius, float thickness, const Color& c);
    void draw_tex(const Texture& tex, float x, float y, float w, float h, const Color& tint = Color::rgba(1, 1, 1, 1),
                  float u0 = 0.f, float v0 = 0.f, float u1 = 1.f, float v1 = 1.f);
    void draw_tex_rotated(const Texture& tex, float cx, float cy, float w, float h, float angle_rad,
                          const Color& tint = Color::rgba(1, 1, 1, 1));
    // Draws a PS3 icontex.qrc normal-mapped icon with real ICONS.mnu dual-light specular shading + texenv.dds reflection.
    void draw_ps3_normal_icon(const Texture& norm_tex, float x, float y, float w, float h,
                              const Color& tint, float focus_glow, float time_sec);
    void set_icon_env_tex(GLuint env_tex_id) { env_tex_ = env_tex_id; }
    // Authentic PS3 fading horizontal and vertical hairlines (softly tapered at ends).
    void draw_hairline_h(float x, float y, float w, float thickness, const Color& c);
    void draw_hairline_v(float x, float y, float h, float thickness, const Color& c);
    void draw_circle_glow(float cx, float cy, float radius, const Color& c);
    void flush();

private:
    struct Vertex {
        float x, y, u, v;
        float r, g, b, a;
    };

    void ensure_mode(int mode, GLuint tex_id);
    void upload_and_draw(const Vertex* data, size_t count);

    GLuint prog_solid_ = 0;
    GLuint prog_tex_ = 0;
    GLuint prog_icon_ = 0;
    GLuint prog_round_ = 0;
    GLuint prog_glow_ = 0;
    GLuint vao_ = 0;
    GLuint vbo_ = 0;
    GLuint env_tex_ = 0;

    GLint u_res_solid_ = -1;
    GLint u_res_tex_ = -1, u_sampler_tex_ = -1;
    GLint u_res_icon_ = -1, u_sampler_icon_ = -1, u_env_icon_ = -1, u_has_env_icon_ = -1;
    GLint u_glow_icon_ = -1, u_time_icon_ = -1;
    GLint u_res_round_ = -1, u_rect_round_ = -1, u_rad_round_ = -1, u_border_round_ = -1;
    GLint u_res_glow_ = -1;

    float logical_w_ = 1920.0f;
    float logical_h_ = 1080.0f;
    int cur_mode_ = 0;  // 0=solid, 1=tex, 2=ps3_icon, 3=glow
    GLuint cur_tex_ = 0;
    float cur_glow_ = 0.0f;
    float cur_time_ = 0.0f;
    bool additive_ = false;
    size_t vbo_offset_verts_ = 0;
    std::vector<Vertex> verts_;

    struct ClipRect { int x, y, w, h; };
    std::vector<ClipRect> clips_;
};

}  // namespace ps3xmb
