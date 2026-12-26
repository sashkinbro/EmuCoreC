// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "ps3_gl.h"

#include <android/log.h>
#include <cmath>
#include <cstring>

#define STB_IMAGE_IMPLEMENTATION
#define STBI_ONLY_PNG
#define STBI_ONLY_JPEG
#define STBI_NO_STDIO
#include "third_party/stb_image.h"

#include <fstream>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "Ps3XmbGL", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "Ps3XmbGL", __VA_ARGS__)

namespace ps3xmb {

namespace {

const char* kQuadVS = R"(#version 300 es
precision highp float;
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 2) in vec4 aCol;
uniform vec2 uRes;
out vec2 vUv;
out vec4 vCol;
void main() {
    vec2 ndc = (aPos / uRes) * 2.0 - 1.0;
    gl_Position = vec4(ndc.x, -ndc.y, 0.0, 1.0);
    vUv = aUv;
    vCol = aCol;
}
)";

const char* kSolidFS = R"(#version 300 es
precision mediump float;
in vec2 vUv;
in vec4 vCol;
out vec4 fragColor;
void main() {
    fragColor = vCol;
}
)";

const char* kTexFS = R"(#version 300 es
precision mediump float;
in vec2 vUv;
in vec4 vCol;
uniform sampler2D uTex;
out vec4 fragColor;
void main() {
    vec4 t = texture(uTex, vUv);
    fragColor = t * vCol;
}
)";

// Reconstructs PS3 icons.qrc ICONS.mnu normal-map + texenv.dds frosted glass/chrome shading on icontex.qrc 1n..70n.
const char* kPs3IconFS = R"(#version 300 es
precision highp float;
in vec2 vUv;
in vec4 vCol;
uniform sampler2D uTex;
uniform sampler2D uEnvTex;
uniform float uHasEnv;
uniform float uGlow;
uniform float uTime;
out vec4 fragColor;
void main() {
    vec4 raw = texture(uTex, vUv);
    float alpha = raw.a;
    if (alpha < 0.004) discard;

    // Decode tangent-space normal (top-down screen space: +X right, +Y down, +Z toward viewer)
    vec3 n = raw.rgb * 2.0 - 1.0;
    float nl = length(n);
    n = nl > 0.001 ? n / nl : vec3(0.0, 0.0, 1.0);

    // ICONS.mnu constants (LIT1 ANG Z=22.8 X=-32.4, LIT2 ANG Z=60 X=135, SPEC1=100, SPEC2=30)
    vec3 l1 = normalize(vec3(-0.38, -0.54, 0.75));
    vec3 l2 = normalize(vec3(0.55, 0.55, 0.62));
    vec3 v  = vec3(0.0, 0.0, 1.0);

    float diff1 = max(dot(n, l1), 0.0);
    float diff2 = max(dot(n, l2), 0.0) * 0.42;
    vec3 h1 = normalize(l1 + v);
    vec3 h2 = normalize(l2 + v);
    float spec1 = pow(max(dot(n, h1), 0.0), 100.0) * 1.15;
    float spec2 = pow(max(dot(n, h2), 0.0), 30.0) * 0.48;
    float fresnel = pow(clamp(1.0 - max(n.z, 0.0), 0.0, 1.0), 1.9);

    // Environment reflection from Sony's widgets/other/texenv.dds with subtle chromatic REFR offset
    vec3 envCol = vec3(0.86, 0.90, 0.95);
    if (uHasEnv > 0.5) {
        vec2 baseUv = clamp(n.xy * 0.44 + 0.5, 0.02, 0.98);
        float er = texture(uEnvTex, clamp(baseUv + n.xy * -0.022, 0.02, 0.98)).r;
        float eg = texture(uEnvTex, clamp(baseUv + n.xy * -0.028, 0.02, 0.98)).g;
        float eb = texture(uEnvTex, clamp(baseUv + n.xy * -0.036, 0.02, 0.98)).b;
        envCol = vec3(er, eg, eb);
    }

    // Luminous PS3 frosted-silver glass base (ICONS.mnu AMB=(0.74, 0.80, 0.90), ATTN ENV=0.74, EXPOSE=0.82)
    vec3 amb = vec3(0.74, 0.80, 0.90) * 0.68;
    vec3 lit = amb
             + vec3(0.96, 0.98, 1.0) * (diff1 * 0.34 + diff2 * 0.16)
             + envCol * (0.28 + 0.32 * fresnel)
             + vec3(1.0, 1.0, 1.0) * (spec1 * 0.62 + spec2 * 0.24 + fresnel * 0.36);

    // Subtle breathing glow when focused (keeps crisp 3D chrome bevels without blowing out)
    float pulse = 0.86 + 0.14 * sin(uTime * 2.8);
    vec3 glass = lit * 0.82 + vec3(0.92, 0.96, 1.0) * (uGlow * 0.14 * pulse);

    // Preserve shadow-pass tinting when vCol is near-black
    glass *= vCol.rgb;
    glass = clamp(glass, 0.0, 1.0);
    fragColor = vec4(glass, alpha * vCol.a);
}
)";

const char* kGlowFS = R"(#version 300 es
precision mediump float;
in vec2 vUv;
in vec4 vCol;
out vec4 fragColor;
void main() {
    vec2 d = (vUv - 0.5) * 2.0;
    float r = length(d);
    if (r >= 1.0) discard;
    float falloff = pow(1.0 - r, 2.4);
    fragColor = vec4(vCol.rgb, vCol.a * falloff);
}
)";

const char* kRoundFS = R"(#version 300 es
precision highp float;
in vec2 vUv;
in vec4 vCol;
uniform vec4 uRect;    // x, y, w, h
uniform float uRadius;
uniform float uBorder; // 0 = filled, >0 = border thickness
out vec4 fragColor;
void main() {
    vec2 size = uRect.zw;
    vec2 p = vUv * size - size * 0.5;
    vec2 halfSize = size * 0.5 - vec2(uRadius);
    vec2 q = abs(p) - max(halfSize, vec2(0.0));
    float dist = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - uRadius;
    float aa = 1.25;
    float alpha = 1.0 - smoothstep(-aa, aa, dist);
    if (uBorder > 0.0) {
        float inner = 1.0 - smoothstep(-aa, aa, dist + uBorder);
        alpha = max(alpha - inner, 0.0);
    }
    if (alpha <= 0.002) discard;
    fragColor = vec4(vCol.rgb, vCol.a * alpha);
}
)";

GLuint compile_shader(GLenum type, const char* src, const char* tag) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, nullptr);
    glCompileShader(s);
    GLint ok = 0;
    glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char buf[1024] = {};
        glGetShaderInfoLog(s, sizeof(buf) - 1, nullptr, buf);
        LOGE("Shader compile failed [%s]: %s", tag, buf);
        glDeleteShader(s);
        return 0;
    }
    return s;
}

}  // namespace

GLuint compile_program(const char* vs_src, const char* fs_src, const char* tag) {
    GLuint vs = compile_shader(GL_VERTEX_SHADER, vs_src, tag);
    GLuint fs = compile_shader(GL_FRAGMENT_SHADER, fs_src, tag);
    if (!vs || !fs) {
        if (vs) glDeleteShader(vs);
        if (fs) glDeleteShader(fs);
        return 0;
    }
    GLuint prog = glCreateProgram();
    glAttachShader(prog, vs);
    glAttachShader(prog, fs);
    glLinkProgram(prog);
    glDeleteShader(vs);
    glDeleteShader(fs);
    GLint ok = 0;
    glGetProgramiv(prog, GL_LINK_STATUS, &ok);
    if (!ok) {
        char buf[1024] = {};
        glGetProgramInfoLog(prog, sizeof(buf) - 1, nullptr, buf);
        LOGE("Program link failed [%s]: %s", tag, buf);
        glDeleteProgram(prog);
        return 0;
    }
    return prog;
}

bool load_png_rgba(const std::string& path, int& w, int& h, std::vector<uint8_t>& out) {
    std::ifstream f(path, std::ios::binary | std::ios::ate);
    if (!f) return false;
    auto sz = f.tellg();
    if (sz <= 0 || sz > 32 * 1024 * 1024) return false;
    std::vector<uint8_t> buf(static_cast<size_t>(sz));
    f.seekg(0, std::ios::beg);
    if (!f.read(reinterpret_cast<char*>(buf.data()), sz)) return false;

    int comp = 0;
    stbi_uc* px = stbi_load_from_memory(buf.data(), static_cast<int>(buf.size()), &w, &h, &comp, 4);
    if (!px || w <= 0 || h <= 0) {
        if (px) stbi_image_free(px);
        return false;
    }
    out.assign(px, px + static_cast<size_t>(w) * h * 4);
    stbi_image_free(px);
    return true;
}

constexpr size_t kMaxBatchVerts = 6 * 8192;
constexpr GLenum kGlTextureMaxAnisotropyExt = 0x84FE;
constexpr GLenum kGlMaxTextureMaxAnisotropyExt = 0x84FF;

bool query_anisotropy(float& out_max) {
    static bool checked = false;
    static bool supported = false;
    static float max_val = 1.0f;
    if (!checked) {
        checked = true;
        GLint num_ext = 0;
        glGetIntegerv(GL_NUM_EXTENSIONS, &num_ext);
        for (GLint i = 0; i < num_ext; ++i) {
            const char* ext = reinterpret_cast<const char*>(glGetStringi(GL_EXTENSIONS, i));
            if (ext && std::strcmp(ext, "GL_EXT_texture_filter_anisotropic") == 0) {
                supported = true;
                glGetFloatv(kGlMaxTextureMaxAnisotropyExt, &max_val);
                if (max_val < 1.0f) max_val = 1.0f;
                break;
            }
        }
    }
    out_max = max_val;
    return supported;
}

Texture upload_rgba_texture(int w, int h, const uint8_t* rgba, bool clamp, bool mipmaps) {
    Texture t;
    if (w <= 0 || h <= 0 || !rgba) return t;
    const bool use_mips = mipmaps && (w > 1 && h > 1);
    glGenTextures(1, &t.id);
    glBindTexture(GL_TEXTURE_2D, t.id);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, use_mips ? GL_LINEAR_MIPMAP_LINEAR : GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, clamp ? GL_CLAMP_TO_EDGE : GL_REPEAT);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, clamp ? GL_CLAMP_TO_EDGE : GL_REPEAT);
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
    if (use_mips) {
        glGenerateMipmap(GL_TEXTURE_2D);
        float max_aniso = 1.0f;
        if (query_anisotropy(max_aniso)) {
            float target = max_aniso < 4.0f ? max_aniso : 4.0f;
            glTexParameterf(GL_TEXTURE_2D, kGlTextureMaxAnisotropyExt, target);
        }
    }
    t.width = w;
    t.height = h;
    return t;
}

void destroy_texture(Texture& tex) {
    if (tex.id) {
        glDeleteTextures(1, &tex.id);
        tex.id = 0;
    }
    tex.width = tex.height = 0;
}

bool QuadBatch::init() {
    prog_solid_ = compile_program(kQuadVS, kSolidFS, "solid");
    prog_tex_   = compile_program(kQuadVS, kTexFS, "tex");
    prog_icon_  = compile_program(kQuadVS, kPs3IconFS, "ps3icon");
    prog_glow_  = compile_program(kQuadVS, kGlowFS, "glow");
    prog_round_ = compile_program(kQuadVS, kRoundFS, "round");
    if (!prog_solid_ || !prog_tex_ || !prog_icon_ || !prog_glow_ || !prog_round_) return false;

    u_res_solid_   = glGetUniformLocation(prog_solid_, "uRes");
    u_res_tex_     = glGetUniformLocation(prog_tex_, "uRes");
    u_sampler_tex_ = glGetUniformLocation(prog_tex_, "uTex");
    u_res_icon_    = glGetUniformLocation(prog_icon_, "uRes");
    u_sampler_icon_= glGetUniformLocation(prog_icon_, "uTex");
    u_env_icon_    = glGetUniformLocation(prog_icon_, "uEnvTex");
    u_has_env_icon_= glGetUniformLocation(prog_icon_, "uHasEnv");
    u_glow_icon_   = glGetUniformLocation(prog_icon_, "uGlow");
    u_time_icon_   = glGetUniformLocation(prog_icon_, "uTime");
    u_res_glow_    = glGetUniformLocation(prog_glow_, "uRes");
    u_res_round_   = glGetUniformLocation(prog_round_, "uRes");
    u_rect_round_  = glGetUniformLocation(prog_round_, "uRect");
    u_rad_round_   = glGetUniformLocation(prog_round_, "uRadius");
    u_border_round_= glGetUniformLocation(prog_round_, "uBorder");

    glGenVertexArrays(1, &vao_);
    glGenBuffers(1, &vbo_);
    glBindVertexArray(vao_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_);
    glBufferData(GL_ARRAY_BUFFER, static_cast<GLsizeiptr>(kMaxBatchVerts * sizeof(Vertex)), nullptr, GL_STREAM_DRAW);
    vbo_offset_verts_ = 0;
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(2 * sizeof(float)));
    glEnableVertexAttribArray(2);
    glVertexAttribPointer(2, 4, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(4 * sizeof(float)));
    glBindVertexArray(0);
    verts_.reserve(6 * 1024);
    return true;
}

void QuadBatch::shutdown() {
    if (vbo_) { glDeleteBuffers(1, &vbo_); vbo_ = 0; }
    if (vao_) { glDeleteVertexArrays(1, &vao_); vao_ = 0; }
    vbo_offset_verts_ = 0;
    if (prog_solid_) { glDeleteProgram(prog_solid_); prog_solid_ = 0; }
    if (prog_tex_) { glDeleteProgram(prog_tex_); prog_tex_ = 0; }
    if (prog_icon_) { glDeleteProgram(prog_icon_); prog_icon_ = 0; }
    if (prog_glow_) { glDeleteProgram(prog_glow_); prog_glow_ = 0; }
    if (prog_round_) { glDeleteProgram(prog_round_); prog_round_ = 0; }
}

void QuadBatch::begin(float logical_w, float logical_h) {
    logical_w_ = logical_w;
    logical_h_ = logical_h;
    verts_.clear();
    cur_mode_ = 0;
    cur_tex_ = 0;
    additive_ = false;
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    glDisable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
}

void QuadBatch::set_blend_additive(bool additive) {
    if (additive_ == additive) return;
    flush();
    additive_ = additive;
    if (additive_) glBlendFunc(GL_SRC_ALPHA, GL_ONE);
    else glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
}

void QuadBatch::push_clip(int x, int y, int w, int h) {
    flush();
    ClipRect r{x, y, w, h};
    clips_.push_back(r);
    glEnable(GL_SCISSOR_TEST);
    glScissor(x, y, w, h);
}

void QuadBatch::pop_clip() {
    flush();
    if (!clips_.empty()) clips_.pop_back();
    if (clips_.empty()) {
        glDisable(GL_SCISSOR_TEST);
    } else {
        auto& r = clips_.back();
        glScissor(r.x, r.y, r.w, r.h);
    }
}

void QuadBatch::ensure_mode(int mode, GLuint tex_id) {
    if (cur_mode_ != mode || cur_tex_ != tex_id || verts_.size() > 6 * 3900) {
        flush();
        cur_mode_ = mode;
        cur_tex_ = tex_id;
    }
}

void QuadBatch::upload_and_draw(const Vertex* data, size_t count) {
    if (!data || count == 0) return;
    glBindVertexArray(vao_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_);
    if (vbo_offset_verts_ + count > kMaxBatchVerts) {
        glBufferData(GL_ARRAY_BUFFER, static_cast<GLsizeiptr>(kMaxBatchVerts * sizeof(Vertex)), nullptr, GL_STREAM_DRAW);
        vbo_offset_verts_ = 0;
    }
    const GLintptr byte_off = static_cast<GLintptr>(vbo_offset_verts_ * sizeof(Vertex));
    const GLsizeiptr byte_sz = static_cast<GLsizeiptr>(count * sizeof(Vertex));
    glBufferSubData(GL_ARRAY_BUFFER, byte_off, byte_sz, data);
    glDrawArrays(GL_TRIANGLES, static_cast<GLint>(vbo_offset_verts_), static_cast<GLsizei>(count));
    vbo_offset_verts_ += count;
}

void QuadBatch::draw_solid(float x, float y, float w, float h, const Color& c) {
    draw_vgrad(x, y, w, h, c, c);
}

void QuadBatch::draw_vgrad(float x, float y, float w, float h, const Color& top, const Color& bot) {
    if (w <= 0.f || h <= 0.f) return;
    ensure_mode(0, 0);
    float x2 = x + w, y2 = y + h;
    verts_.push_back({x,  y,  0, 0, top.r, top.g, top.b, top.a});
    verts_.push_back({x2, y,  1, 0, top.r, top.g, top.b, top.a});
    verts_.push_back({x2, y2, 1, 1, bot.r, bot.g, bot.b, bot.a});
    verts_.push_back({x,  y,  0, 0, top.r, top.g, top.b, top.a});
    verts_.push_back({x2, y2, 1, 1, bot.r, bot.g, bot.b, bot.a});
    verts_.push_back({x,  y2, 0, 1, bot.r, bot.g, bot.b, bot.a});
}

void QuadBatch::draw_hgrad(float x, float y, float w, float h, const Color& left, const Color& right) {
    if (w <= 0.f || h <= 0.f) return;
    ensure_mode(0, 0);
    float x2 = x + w, y2 = y + h;
    verts_.push_back({x,  y,  0, 0, left.r,  left.g,  left.b,  left.a});
    verts_.push_back({x2, y,  1, 0, right.r, right.g, right.b, right.a});
    verts_.push_back({x2, y2, 1, 1, right.r, right.g, right.b, right.a});
    verts_.push_back({x,  y,  0, 0, left.r,  left.g,  left.b,  left.a});
    verts_.push_back({x2, y2, 1, 1, right.r, right.g, right.b, right.a});
    verts_.push_back({x,  y2, 0, 1, left.r,  left.g,  left.b,  left.a});
}

void QuadBatch::draw_rounded_rect(float x, float y, float w, float h, float radius, const Color& c) {
    flush();
    glUseProgram(prog_round_);
    glUniform2f(u_res_round_, logical_w_, logical_h_);
    glUniform4f(u_rect_round_, x, y, w, h);
    glUniform1f(u_rad_round_, radius);
    glUniform1f(u_border_round_, 0.0f);
    float x2 = x + w, y2 = y + h;
    Vertex q[6] = {
        {x,  y,  0, 0, c.r, c.g, c.b, c.a},
        {x2, y,  1, 0, c.r, c.g, c.b, c.a},
        {x2, y2, 1, 1, c.r, c.g, c.b, c.a},
        {x,  y,  0, 0, c.r, c.g, c.b, c.a},
        {x2, y2, 1, 1, c.r, c.g, c.b, c.a},
        {x,  y2, 0, 1, c.r, c.g, c.b, c.a},
    };
    upload_and_draw(q, 6);
}

void QuadBatch::draw_rounded_border(float x, float y, float w, float h, float radius, float thickness, const Color& c) {
    flush();
    glUseProgram(prog_round_);
    glUniform2f(u_res_round_, logical_w_, logical_h_);
    glUniform4f(u_rect_round_, x, y, w, h);
    glUniform1f(u_rad_round_, radius);
    glUniform1f(u_border_round_, thickness);
    float x2 = x + w, y2 = y + h;
    Vertex q[6] = {
        {x,  y,  0, 0, c.r, c.g, c.b, c.a},
        {x2, y,  1, 0, c.r, c.g, c.b, c.a},
        {x2, y2, 1, 1, c.r, c.g, c.b, c.a},
        {x,  y,  0, 0, c.r, c.g, c.b, c.a},
        {x2, y2, 1, 1, c.r, c.g, c.b, c.a},
        {x,  y2, 0, 1, c.r, c.g, c.b, c.a},
    };
    upload_and_draw(q, 6);
}

void QuadBatch::draw_tex(const Texture& tex, float x, float y, float w, float h, const Color& tint,
                         float u0, float v0, float u1, float v1) {
    if (!tex.valid() || w <= 0.f || h <= 0.f) return;
    ensure_mode(1, tex.id);
    float x2 = x + w, y2 = y + h;
    verts_.push_back({x,  y,  u0, v0, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x2, y,  u1, v0, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x2, y2, u1, v1, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x,  y,  u0, v0, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x2, y2, u1, v1, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x,  y2, u0, v1, tint.r, tint.g, tint.b, tint.a});
}

void QuadBatch::draw_tex_rotated(const Texture& tex, float cx, float cy, float w, float h, float angle_rad,
                                 const Color& tint) {
    if (!tex.valid() || w <= 0.f || h <= 0.f) return;
    ensure_mode(1, tex.id);
    float hw = w * 0.5f, hh = h * 0.5f;
    float cs = std::cos(angle_rad), sn = std::sin(angle_rad);
    auto rot = [&](float lx, float ly) -> std::pair<float, float> {
        return {cx + lx * cs - ly * sn, cy + lx * sn + ly * cs};
    };
    auto p0 = rot(-hw, -hh);
    auto p1 = rot( hw, -hh);
    auto p2 = rot( hw,  hh);
    auto p3 = rot(-hw,  hh);
    verts_.push_back({p0.first, p0.second, 0, 0, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({p1.first, p1.second, 1, 0, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({p2.first, p2.second, 1, 1, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({p0.first, p0.second, 0, 0, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({p2.first, p2.second, 1, 1, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({p3.first, p3.second, 0, 1, tint.r, tint.g, tint.b, tint.a});
}

void QuadBatch::draw_ps3_normal_icon(const Texture& norm_tex, float x, float y, float w, float h,
                                     const Color& tint, float focus_glow, float time_sec) {
    if (!norm_tex.valid() || w <= 0.f || h <= 0.f) return;
    if (cur_mode_ != 2 || cur_tex_ != norm_tex.id ||
        std::fabs(cur_glow_ - focus_glow) > 0.001f || verts_.size() > 6 * 3900) {
        flush();
        cur_mode_ = 2;
        cur_tex_ = norm_tex.id;
        cur_glow_ = focus_glow;
        cur_time_ = time_sec;
    }
    float x2 = x + w, y2 = y + h;
    verts_.push_back({x,  y,  0, 0, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x2, y,  1, 0, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x2, y2, 1, 1, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x,  y,  0, 0, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x2, y2, 1, 1, tint.r, tint.g, tint.b, tint.a});
    verts_.push_back({x,  y2, 0, 1, tint.r, tint.g, tint.b, tint.a});
}

void QuadBatch::draw_hairline_h(float x, float y, float w, float thickness, const Color& c) {
    if (w <= 0.f || thickness <= 0.f || c.a <= 0.002f) return;
    float fade = w * 0.10f;
    float mid = w - fade * 2.0f;
    Color z = c.with_alpha(0.0f);
    draw_hgrad(x, y, fade, thickness, z, c);
    draw_solid(x + fade, y, mid, thickness, c);
    draw_hgrad(x + fade + mid, y, fade, thickness, c, z);
}

void QuadBatch::draw_hairline_v(float x, float y, float h, float thickness, const Color& c) {
    if (h <= 0.f || thickness <= 0.f || c.a <= 0.002f) return;
    float fade = h * 0.08f;
    float mid = h - fade * 2.0f;
    Color z = c.with_alpha(0.0f);
    draw_vgrad(x, y, thickness, fade, z, c);
    draw_solid(x, y + fade, thickness, mid, c);
    draw_vgrad(x, y + fade + mid, thickness, fade, c, z);
}

void QuadBatch::draw_circle_glow(float cx, float cy, float radius, const Color& c) {
    if (radius <= 0.f || c.a <= 0.002f) return;
    ensure_mode(3, 0);
    float x = cx - radius, y = cy - radius, x2 = cx + radius, y2 = cy + radius;
    verts_.push_back({x,  y,  0, 0, c.r, c.g, c.b, c.a});
    verts_.push_back({x2, y,  1, 0, c.r, c.g, c.b, c.a});
    verts_.push_back({x2, y2, 1, 1, c.r, c.g, c.b, c.a});
    verts_.push_back({x,  y,  0, 0, c.r, c.g, c.b, c.a});
    verts_.push_back({x2, y2, 1, 1, c.r, c.g, c.b, c.a});
    verts_.push_back({x,  y2, 0, 1, c.r, c.g, c.b, c.a});
}

void QuadBatch::flush() {
    if (verts_.empty()) return;
    if (cur_mode_ == 0) {
        glUseProgram(prog_solid_);
        glUniform2f(u_res_solid_, logical_w_, logical_h_);
    } else if (cur_mode_ == 1) {
        glUseProgram(prog_tex_);
        glUniform2f(u_res_tex_, logical_w_, logical_h_);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, cur_tex_);
        glUniform1i(u_sampler_tex_, 0);
    } else if (cur_mode_ == 2) {
        glUseProgram(prog_icon_);
        glUniform2f(u_res_icon_, logical_w_, logical_h_);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, cur_tex_);
        glUniform1i(u_sampler_icon_, 0);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, env_tex_ ? env_tex_ : cur_tex_);
        glUniform1i(u_env_icon_, 1);
        glUniform1f(u_has_env_icon_, env_tex_ ? 1.0f : 0.0f);
        glUniform1f(u_glow_icon_, cur_glow_);
        glUniform1f(u_time_icon_, cur_time_);
        glActiveTexture(GL_TEXTURE0);
    } else {
        glUseProgram(prog_glow_);
        glUniform2f(u_res_glow_, logical_w_, logical_h_);
    }
    upload_and_draw(verts_.data(), verts_.size());
    verts_.clear();
}

}  // namespace ps3xmb
