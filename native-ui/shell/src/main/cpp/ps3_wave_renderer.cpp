// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "ps3_wave_renderer.h"

#include <cmath>
#include <cstdio>
#include <fstream>
#include <sstream>

namespace ps3xmb {

namespace {

constexpr int kSegX = 112;
constexpr int kSegY = 24;
constexpr int kParticleCount = 140;

const char* kBgVS = R"(#version 300 es
precision highp float;
layout(location = 0) in vec2 aPos;
out vec2 vUv;
void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
)";

// Authentic PS3 XMB vertical gradient with subtle atmospheric radial bloom & dithering
const char* kBgFS = R"(#version 300 es
precision highp float;
in vec2 vUv;
uniform vec3 uTop;
uniform vec3 uMid;
uniform vec3 uBot;
uniform float uTime;
out vec4 fragColor;
void main() {
    float y = 1.0 - vUv.y; // 0 top, 1 bottom
    vec3 col = y < 0.5
        ? mix(uTop, uMid, smoothstep(0.0, 0.5, y))
        : mix(uMid, uBot, smoothstep(0.5, 1.0, y));

    // Gentle PS3 silk-sky center glow
    vec2 g = vec2((vUv.x - 0.52) * 1.15, (vUv.y - 0.44) * 1.6);
    float glow = exp(-dot(g, g) * 2.2) * 0.16;
    col += col * glow + vec3(glow * 0.25);

    // Subtle 8-bit dither to prevent gradient banding on OLED phones
    float dither = (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    fragColor = vec4(clamp(col + dither, 0.0, 1.0), 1.0);
}
)";

// Reconstructs PS3 lines.qrc (3.00+ XMB) 3D silk ribbon wave with Fresnel rim lighting & fold depth
const char* kSilkVS = R"(#version 300 es
precision highp float;
layout(location = 0) in vec2 aGrid; // u in [0,1], v in [0,1]
uniform float uTime;
uniform float uLayer; // 0.0 (back), 0.5 (mid), 1.0 (front)
uniform float uAspect;
out float vV;
out float vU;
out float vSlope;
out float vCrest;
void main() {
    float u = aGrid.x;
    float v = aGrid.y;
    vU = u;
    vV = v;

    float t = uTime * (0.36 + uLayer * 0.07) + uLayer * 1.85;
    float x = (u - 0.5) * 2.55;

    // Coupled wave harmonics mimicking PS3's lines.qrc FFD ribbon dynamics
    float ph1 = u * 4.2 + t * 0.72;
    float ph2 = u * 2.3 - t * 0.44 + uLayer * 1.2;
    float ph3 = u * 6.8 + t * 0.31 - v * 2.1;

    float spine = 0.04 * sin(ph1)
                + 0.13 * sin(ph2)
                + (uLayer - 0.5) * 0.14
                - 0.05 * cos(u * 2.0 + t * 0.25);

    float halfW = (0.30 + 0.12 * sin(u * 3.1 + t * 0.55 + uLayer * 0.9))
                * (1.0 - 0.08 * uLayer);
    float twist = 0.65 * sin(u * 2.8 - t * 0.38 + uLayer * 1.7);
    float fold = cos(twist + (v - 0.5) * 1.9);

    float y = spine + (v - 0.5) * halfW * 2.0 * (0.68 + 0.32 * fold)
            + 0.025 * sin(ph3) * (v - 0.5);
    float z = 0.18 * sin(u * 3.0 + t * 0.4 + v * 2.4);

    vSlope = fold;
    vCrest = abs(sin(ph1 * 0.5 + v * 1.4 - t * 0.22));

    gl_Position = vec4(x / max(uAspect * 0.5625, 0.72), y, z * 0.1, 1.0);
}
)";

const char* kSilkFS = R"(#version 300 es
precision highp float;
in float vV;
in float vU;
in float vSlope;
in float vCrest;
uniform vec3 uColor;
uniform float uLayer;
uniform float uBright;
out vec4 fragColor;
void main() {
    // Ribbon silhouette soft edges + sharp silk highlight along fold edge (Fresnel)
    float edge = sin(vV * 3.14159265);
    float body = smoothstep(0.0, 0.22, edge) * 0.17;
    float rimTop = exp(-pow(abs(vV - 0.06) / 0.055, 1.6)) * 0.48;
    float rimBot = exp(-pow(abs(vV - 0.94) / 0.085, 1.6)) * 0.34;
    float foldGlow = pow(clamp(1.0 - abs(vSlope), 0.0, 1.0), 3.0) * 0.28;
    float silkBand = exp(-pow((vV - 0.32 - 0.12 * vCrest) / 0.22, 2.0)) * 0.14;

    float hFade = smoothstep(0.0, 0.10, vU) * smoothstep(1.0, 0.90, vU);
    float layerW = 0.75 + 0.25 * uLayer;

    vec3 tint = mix(uColor, vec3(1.0), 0.62);
    vec3 highlight = mix(uColor, vec3(1.0), 0.92);
    vec3 col = tint * (body + silkBand) + highlight * (rimTop + rimBot * 0.75 + foldGlow);
    float alpha = clamp((body + rimTop + rimBot * 0.7 + foldGlow + silkBand) * hFade * layerW * uBright, 0.0, 0.85);
    fragColor = vec4(col, alpha);
}
)";

// Classic PS3 (1.00 - 2.80) thin glowing multi-ribbon threads
const char* kClassicVS = R"(#version 300 es
precision highp float;
layout(location = 0) in vec2 aGrid;
uniform float uTime;
uniform float uLayer;
uniform float uAspect;
out float vV;
out float vU;
void main() {
    float u = aGrid.x;
    float v = aGrid.y;
    vU = u; vV = v;
    float t = uTime * (0.28 + uLayer * 0.04) + uLayer * 0.75;
    float x = (u - 0.5) * 2.4;
    float spine = -0.10 + 0.18 * sin(u * 3.6 + t) + 0.08 * cos(u * 5.2 - t * 0.6) + (uLayer - 0.5) * 0.12;
    float w = 0.032 + 0.025 * sin(u * 4.5 + t * 0.8 + uLayer * 1.4);
    float y = spine + (v - 0.5) * w * 2.0;
    gl_Position = vec4(x / max(uAspect * 0.5625, 0.72), y, 0.0, 1.0);
}
)";

const char* kClassicFS = R"(#version 300 es
precision highp float;
in float vV;
in float vU;
uniform vec3 uColor;
uniform float uLayer;
out vec4 fragColor;
void main() {
    float d = abs(vV - 0.5) * 2.0;
    float core = exp(-d * d * 8.0) * 0.58;
    float edge = smoothstep(0.0, 0.08, vU) * smoothstep(1.0, 0.92, vU);
    vec3 col = mix(uColor, vec3(1.0), 0.78);
    fragColor = vec4(col, core * edge * (0.55 + 0.45 * uLayer));
}
)";

// Floating PS3 bokeh sparkles / dust particles (PARTICLES.mnu)
const char* kPartVS = R"(#version 300 es
precision highp float;
layout(location = 0) in vec4 aPosSpd;  // x, y, z(depth 0..1), speed
layout(location = 1) in vec3 aSizePh;  // size, phase, drift
uniform float uTime;
uniform float uAspect;
out float vAlpha;
out float vDepth;
void main() {
    float depth = aPosSpd.z;
    float t = uTime * aPosSpd.w + aSizePh.y;
    float x = fract(aPosSpd.x + t * 0.018 + sin(t * 0.45) * 0.025 * aSizePh.z) * 2.3 - 1.15;
    float y = fract(aPosSpd.y + t * 0.012 + cos(t * 0.35) * 0.035) * 2.2 - 1.1;

    // Gentle twinkle + depth-of-field fade
    float twinkle = 0.45 + 0.55 * sin(uTime * (0.8 + aPosSpd.w * 0.7) + aSizePh.y * 5.0);
    float edgeFade = smoothstep(-1.15, -0.8, x) * smoothstep(1.15, 0.8, x)
                   * smoothstep(-1.1, -0.75, y) * smoothstep(1.1, 0.75, y);
    vAlpha = twinkle * edgeFade * mix(0.28, 0.72, depth);
    vDepth = depth;

    gl_Position = vec4(x, y, 0.0, 1.0);
    gl_PointSize = aSizePh.x * (0.65 + depth * 1.45) * (uAspect > 1.5 ? 1.0 : 0.85);
}
)";

const char* kPartFS = R"(#version 300 es
precision mediump float;
in float vAlpha;
in float vDepth;
uniform float uAlpha;
out vec4 fragColor;
void main() {
    vec2 d = (gl_PointCoord - 0.5) * 2.0;
    float r = length(d);
    if (r >= 1.0) discard;
    // Soft out-of-focus bokeh circle with slight glowing rim
    float bokeh = mix(
        pow(1.0 - r, 2.2),
        smoothstep(1.0, 0.55, r) * (0.68 + 0.32 * smoothstep(0.45, 0.82, r)),
        vDepth * 0.65
    );
    fragColor = vec4(0.95, 0.98, 1.0, bokeh * vAlpha * uAlpha);
}
)";

Color lerp(const Color& a, const Color& b, float t) {
    return {a.r + (b.r - a.r) * t, a.g + (b.g - a.g) * t, a.b + (b.b - a.b) * t, 1.0f};
}

// Defaults directly from PS3 4.93 lines.qrc month_bg/{rgb,night}/01..12.dds
void init_default_months(std::array<MonthPalette, 12>& m) {
    struct Row { int dt[3], dm[3], db[3], nt[3], nm[3], nb[3]; };
    static const Row kRows[12] = {
        {{232,232,232},{186,186,186},{181,183,184},{92,92,92},{82,82,82},{60,60,60}},      // Jan
        {{208,193,35}, {205,163,14}, {214,221,53}, {90,82,52},{85,80,50},{60,55,34}},      // Feb
        {{129,190,41}, {108,169,25}, {89,159,24},  {74,80,54},{70,77,51},{46,52,32}},      // Mar
        {{224,121,146},{223,126,152},{220,117,133},{112,90,94},{108,87,91},{70,54,58}},    // Apr
        {{19,108,19},  {22,133,22},  {23,150,23},  {24,42,24},{26,47,26},{18,34,18}},      // May
        {{141,83,156}, {155,101,210},{132,93,217}, {84,70,98},{89,73,102},{56,44,68}},     // Jun
        {{0,170,143},  {2,205,195},  {16,231,226}, {14,48,48},{18,54,53},{10,36,36}},      // Jul
        {{0,5,78},     {10,104,187}, {6,177,222},  {0,32,68},{0,51,97},{0,28,58}},         // Aug
        {{202,92,221}, {178,66,189}, {174,65,196}, {56,0,68},{61,0,74},{38,0,48}},         // Sep
        {{226,177,15}, {225,163,8},  {225,179,17}, {82,50,0},{87,53,0},{56,34,0}},         // Oct
        {{119,74,24},  {134,92,32},  {152,116,46}, {68,48,22},{75,54,24},{48,34,16}},      // Nov
        {{215,65,45},  {227,65,44},  {229,67,45},  {42,20,18},{45,24,21},{30,14,12}},      // Dec
    };
    for (int i = 0; i < 12; ++i) {
        m[i].day_top   = Color::rgb8(kRows[i].dt[0], kRows[i].dt[1], kRows[i].dt[2]);
        m[i].day_mid   = Color::rgb8(kRows[i].dm[0], kRows[i].dm[1], kRows[i].dm[2]);
        m[i].day_bot   = Color::rgb8(kRows[i].db[0], kRows[i].db[1], kRows[i].db[2]);
        m[i].night_top = Color::rgb8(kRows[i].nt[0], kRows[i].nt[1], kRows[i].nt[2]);
        m[i].night_mid = Color::rgb8(kRows[i].nm[0], kRows[i].nm[1], kRows[i].nm[2]);
        m[i].night_bot = Color::rgb8(kRows[i].nb[0], kRows[i].nb[1], kRows[i].nb[2]);
    }
}

}  // namespace

bool WaveRenderer::init(const std::string& resource_root) {
    init_default_months(months_);
    load_palettes(resource_root + "/effects/wave_params.json");
    init_particles();

    prog_bg_        = compile_program(kBgVS, kBgFS, "wave_bg");
    prog_silk_      = compile_program(kSilkVS, kSilkFS, "wave_silk");
    prog_classic_   = compile_program(kClassicVS, kClassicFS, "wave_classic");
    prog_particles_ = compile_program(kPartVS, kPartFS, "wave_particles");
    if (!prog_bg_ || !prog_silk_ || !prog_classic_ || !prog_particles_) return false;

    u_bg_top_  = glGetUniformLocation(prog_bg_, "uTop");
    u_bg_mid_  = glGetUniformLocation(prog_bg_, "uMid");
    u_bg_bot_  = glGetUniformLocation(prog_bg_, "uBot");
    u_bg_time_ = glGetUniformLocation(prog_bg_, "uTime");

    u_silk_time_   = glGetUniformLocation(prog_silk_, "uTime");
    u_silk_col_    = glGetUniformLocation(prog_silk_, "uColor");
    u_silk_layer_  = glGetUniformLocation(prog_silk_, "uLayer");
    u_silk_aspect_ = glGetUniformLocation(prog_silk_, "uAspect");
    u_silk_bright_ = glGetUniformLocation(prog_silk_, "uBright");

    u_cls_time_   = glGetUniformLocation(prog_classic_, "uTime");
    u_cls_col_    = glGetUniformLocation(prog_classic_, "uColor");
    u_cls_layer_  = glGetUniformLocation(prog_classic_, "uLayer");
    u_cls_aspect_ = glGetUniformLocation(prog_classic_, "uAspect");

    u_pt_time_   = glGetUniformLocation(prog_particles_, "uTime");
    u_pt_aspect_ = glGetUniformLocation(prog_particles_, "uAspect");
    u_pt_alpha_  = glGetUniformLocation(prog_particles_, "uAlpha");

    // Fullscreen bg triangle
    static const float bg_verts[6] = {-1.f, -1.f, 3.f, -1.f, -1.f, 3.f};
    glGenVertexArrays(1, &vao_bg_);
    glGenBuffers(1, &vbo_bg_);
    glBindVertexArray(vao_bg_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_bg_);
    glBufferData(GL_ARRAY_BUFFER, sizeof(bg_verts), bg_verts, GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 2 * sizeof(float), (void*)0);

    // Ribbon mesh grid
    std::vector<float> grid;
    grid.reserve((kSegX + 1) * (kSegY + 1) * 2);
    for (int y = 0; y <= kSegY; ++y) {
        float v = static_cast<float>(y) / kSegY;
        for (int x = 0; x <= kSegX; ++x) {
            float u = static_cast<float>(x) / kSegX;
            grid.push_back(u);
            grid.push_back(v);
        }
    }
    std::vector<uint16_t> idx;
    idx.reserve(kSegX * kSegY * 6);
    int stride = kSegX + 1;
    for (int y = 0; y < kSegY; ++y) {
        for (int x = 0; x < kSegX; ++x) {
            uint16_t a = static_cast<uint16_t>(y * stride + x);
            uint16_t b = static_cast<uint16_t>(a + 1);
            uint16_t c = static_cast<uint16_t>(a + stride);
            uint16_t d = static_cast<uint16_t>(c + 1);
            idx.push_back(a); idx.push_back(b); idx.push_back(d);
            idx.push_back(a); idx.push_back(d); idx.push_back(c);
        }
    }
    idx_count_ = static_cast<GLsizei>(idx.size());

    glGenVertexArrays(1, &vao_ribbon_);
    glGenBuffers(1, &vbo_ribbon_);
    glGenBuffers(1, &ebo_ribbon_);
    glBindVertexArray(vao_ribbon_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_ribbon_);
    glBufferData(GL_ARRAY_BUFFER, static_cast<GLsizeiptr>(grid.size() * sizeof(float)), grid.data(), GL_STATIC_DRAW);
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo_ribbon_);
    glBufferData(GL_ELEMENT_ARRAY_BUFFER, static_cast<GLsizeiptr>(idx.size() * sizeof(uint16_t)), idx.data(), GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 2 * sizeof(float), (void*)0);

    // Sparkles VBO (7 floats per particle)
    std::vector<float> pbuf;
    pbuf.reserve(particles_.size() * 7);
    for (const auto& p : particles_) {
        pbuf.push_back(p.x);
        pbuf.push_back(p.y);
        pbuf.push_back(p.z);
        pbuf.push_back(p.speed);
        pbuf.push_back(p.size);
        pbuf.push_back(p.phase);
        pbuf.push_back(p.drift);
    }
    glGenVertexArrays(1, &vao_pts_);
    glGenBuffers(1, &vbo_pts_);
    glBindVertexArray(vao_pts_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_pts_);
    glBufferData(GL_ARRAY_BUFFER, static_cast<GLsizeiptr>(pbuf.size() * sizeof(float)), pbuf.data(), GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 4, GL_FLOAT, GL_FALSE, 7 * sizeof(float), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, 7 * sizeof(float), (void*)(4 * sizeof(float)));

    glBindVertexArray(0);
    return true;
}

void WaveRenderer::shutdown() {
    auto del = [](GLuint& o, void (*fn)(GLsizei, const GLuint*)) {
        if (o) { fn(1, &o); o = 0; }
    };
    if (vao_bg_) { glDeleteVertexArrays(1, &vao_bg_); vao_bg_ = 0; }
    if (vbo_bg_) { glDeleteBuffers(1, &vbo_bg_); vbo_bg_ = 0; }
    if (vao_ribbon_) { glDeleteVertexArrays(1, &vao_ribbon_); vao_ribbon_ = 0; }
    if (vbo_ribbon_) { glDeleteBuffers(1, &vbo_ribbon_); vbo_ribbon_ = 0; }
    if (ebo_ribbon_) { glDeleteBuffers(1, &ebo_ribbon_); ebo_ribbon_ = 0; }
    if (vao_pts_) { glDeleteVertexArrays(1, &vao_pts_); vao_pts_ = 0; }
    if (vbo_pts_) { glDeleteBuffers(1, &vbo_pts_); vbo_pts_ = 0; }
    if (prog_bg_) { glDeleteProgram(prog_bg_); prog_bg_ = 0; }
    if (prog_silk_) { glDeleteProgram(prog_silk_); prog_silk_ = 0; }
    if (prog_classic_) { glDeleteProgram(prog_classic_); prog_classic_ = 0; }
    if (prog_particles_) { glDeleteProgram(prog_particles_); prog_particles_ = 0; }
    (void)del;
}

void WaveRenderer::load_palettes(const std::string& path) {
    std::ifstream f(path);
    if (!f) return;
    std::ostringstream ss;
    ss << f.rdbuf();
    std::string text = ss.str();

    auto parse_rgb = [&](const std::string& block, const char* key, Color& dst) {
        size_t p = block.find(key);
        if (p == std::string::npos) return;
        p = block.find('[', p);
        if (p == std::string::npos) return;
        int r = 0, g = 0, b = 0;
        if (std::sscanf(block.c_str() + p, "[%d,%d,%d]", &r, &g, &b) == 3) {
            dst = Color::rgb8(r, g, b);
        }
    };

    for (int m = 1; m <= 12; ++m) {
        char k[8];
        std::snprintf(k, sizeof(k), "\"%02d\":{", m);
        size_t p = text.find(k);
        if (p == std::string::npos) continue;
        size_t end = text.find('}', p);
        if (end == std::string::npos) continue;
        std::string blk = text.substr(p, end - p + 1);
        MonthPalette& mp = months_[m - 1];
        parse_rgb(blk, "\"day_top\"", mp.day_top);
        parse_rgb(blk, "\"day_mid\"", mp.day_mid);
        parse_rgb(blk, "\"day_bot\"", mp.day_bot);
        parse_rgb(blk, "\"night_top\"", mp.night_top);
        parse_rgb(blk, "\"night_mid\"", mp.night_mid);
        parse_rgb(blk, "\"night_bot\"", mp.night_bot);
    }
}

void WaveRenderer::init_particles() {
    particles_.clear();
    particles_.reserve(kParticleCount);
    uint32_t seed = 0x5A3E91F7u;
    auto rnd = [&]() -> float {
        seed = seed * 1664525u + 1013904223u;
        return static_cast<float>((seed >> 8) & 0xFFFFFFu) / static_cast<float>(0x1000000u);
    };
    for (int i = 0; i < kParticleCount; ++i) {
        Particle p;
        p.x = rnd();
        p.y = rnd();
        p.z = rnd() * rnd();  // bias toward deeper, smaller sparkles
        p.speed = 0.25f + rnd() * 0.9f;
        p.size = 5.5f + rnd() * 14.0f;
        p.phase = rnd() * 12.0f;
        p.drift = 0.4f + rnd() * 1.4f;
        particles_.push_back(p);
    }
}

void WaveRenderer::compute_colors(
    int month_1_12, float hour_of_day, int color_index, int bg_mode,
    Color& out_top, Color& out_mid, Color& out_bot, Color& out_wave) {
    int idx = (color_index >= 1 && color_index <= 12)
        ? (color_index - 1)
        : ((month_1_12 >= 1 && month_1_12 <= 12) ? (month_1_12 - 1) : 7);
    const MonthPalette& mp = months_[idx];

    // Authentic PS3 time-of-day brightness curve:
    // 06:00-17:00 bright day, 17:00-21:00 sunset dim, 21:00-05:00 deep night
    float day_factor = 1.0f;
    if (bg_mode == 1) {
        day_factor = 0.92f;
    } else if (bg_mode == 2) {
        day_factor = 0.0f;
    } else {
        float h = hour_of_day;
        if (h >= 7.0f && h <= 16.0f) day_factor = 0.85f;
        else if (h > 16.0f && h < 21.0f) day_factor = 0.85f * (1.0f - (h - 16.0f) / 5.0f);
        else if (h >= 5.0f && h < 7.0f) day_factor = 0.85f * ((h - 5.0f) / 2.0f);
        else day_factor = 0.14f;
    }

    // Keep text contrast high on mobile OLEDs while preserving authentic PS3 richness
    float sat = 0.56f + 0.36f * day_factor;
    out_top = lerp(mp.night_top, mp.day_top, day_factor);
    out_mid = lerp(mp.night_mid, mp.day_mid, day_factor);
    out_bot = lerp(mp.night_bot, mp.day_bot, day_factor);

    // Slightly darken top & bottom edges for iconic PS3 depth vignette
    out_top = {out_top.r * 0.42f * sat, out_top.g * 0.42f * sat, out_top.b * 0.48f * sat, 1.0f};
    out_mid = {out_mid.r * 0.62f * sat, out_mid.g * 0.62f * sat, out_mid.b * 0.68f * sat, 1.0f};
    out_bot = {out_bot.r * 0.34f * sat, out_bot.g * 0.34f * sat, out_bot.b * 0.40f * sat, 1.0f};
    out_wave = mp.day_mid;
    cur_accent_ = mp.day_mid;
}

void WaveRenderer::draw(
    float logical_w,
    float logical_h,
    float time_sec,
    int month_1_12,
    float hour_of_day,
    int theme_style,
    int color_index,
    int bg_mode,
    int wave_mode,
    bool sparkles_enabled) {
    if (last_time_ < 0.0f) last_time_ = time_sec;
    float dt = time_sec - last_time_;
    if (dt < 0.0f || dt > 0.25f) dt = 0.016f;
    last_time_ = time_sec;

    float speed = (wave_mode == 0) ? 1.0f : (wave_mode == 1 ? 0.38f : 0.0f);
    sim_time_ += dt * speed;

    Color top, mid, bot, wave_col;
    compute_colors(month_1_12, hour_of_day, color_index, bg_mode, top, mid, bot, wave_col);
    float aspect = logical_w / (logical_h > 0.0f ? logical_h : 1.0f);

    glDisable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
    glDisable(GL_BLEND);

    // 1. Background sky gradient
    glUseProgram(prog_bg_);
    glUniform3f(u_bg_top_, top.r, top.g, top.b);
    glUniform3f(u_bg_mid_, mid.r, mid.g, mid.b);
    glUniform3f(u_bg_bot_, bot.r, bot.g, bot.b);
    glUniform1f(u_bg_time_, sim_time_);
    glBindVertexArray(vao_bg_);
    glDrawArrays(GL_TRIANGLES, 0, 3);

    if (wave_mode == 3) {
        glBindVertexArray(0);
        return;
    }

    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);

    // 2. Flowing silk ribbon wave
    glBindVertexArray(vao_ribbon_);
    if (theme_style == 1) {
        // Classic PS3 thin glowing ribbon threads
        glBlendFunc(GL_SRC_ALPHA, GL_ONE);
        glUseProgram(prog_classic_);
        glUniform1f(u_cls_time_, sim_time_);
        glUniform3f(u_cls_col_, wave_col.r, wave_col.g, wave_col.b);
        glUniform1f(u_cls_aspect_, aspect);
        for (int i = 0; i < 4; ++i) {
            glUniform1f(u_cls_layer_, static_cast<float>(i) / 3.0f);
            glDrawElements(GL_TRIANGLES, idx_count_, GL_UNSIGNED_SHORT, nullptr);
        }
    } else {
        // Authentic 3.00+ PS3 3-layer silk ribbon
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glUseProgram(prog_silk_);
        glUniform1f(u_silk_time_, sim_time_);
        glUniform3f(u_silk_col_, wave_col.r, wave_col.g, wave_col.b);
        glUniform1f(u_silk_aspect_, aspect);
        glUniform1f(u_silk_bright_, theme_style == 2 ? 0.85f : 1.0f);
        for (int i = 0; i < 3; ++i) {
            glUniform1f(u_silk_layer_, static_cast<float>(i) * 0.5f);
            glDrawElements(GL_TRIANGLES, idx_count_, GL_UNSIGNED_SHORT, nullptr);
        }
    }

    // 3. Floating bokeh sparkles (PS3 3.00+ signature glitter)
    if (sparkles_enabled && theme_style != 1) {
        glBlendFunc(GL_SRC_ALPHA, GL_ONE);
        glUseProgram(prog_particles_);
        glUniform1f(u_pt_time_, sim_time_);
        glUniform1f(u_pt_aspect_, aspect);
        glUniform1f(u_pt_alpha_, 0.65f);
        glBindVertexArray(vao_pts_);
        glDrawArrays(GL_POINTS, 0, static_cast<GLsizei>(particles_.size()));
    }

    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    glBindVertexArray(0);
}

}  // namespace ps3xmb
