// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "ps3_wave_renderer.h"

#include <android/log.h>
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <fstream>
#include <sstream>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "Ps3Wave", __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, "Ps3Wave", __VA_ARGS__)

namespace ps3xmb {

namespace {

constexpr int kSegX = 84;
constexpr int kSegY = 20;
constexpr int kBloomSegX = 40;
constexpr int kBloomSegY = 10;
constexpr int kParticleCount = 160;

const char* kBgVS = R"(#version 300 es
precision highp float;
layout(location = 0) in vec2 aPos;
out vec2 vUv;
void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
)";

// Authentic PS3 XMB vertical monthly gradient with subtle upper-center silk luminosity & OLED dithering
const char* kBgFS = R"(#version 300 es
precision highp float;
in vec2 vUv;
uniform vec3 uTop;
uniform vec3 uMid;
uniform vec3 uBot;
uniform float uTime;
uniform float uBlackBlend;
out vec4 fragColor;
void main() {
    float y = 1.0 - vUv.y; // 0 top, 1 bottom
    vec3 col = y < 0.52
        ? mix(uTop, uMid, smoothstep(0.0, 0.52, y))
        : mix(uMid, uBot, smoothstep(0.52, 1.0, y));

    // Gentle PS3 silk-sky diagonal atmospheric glow (brighter upper-left to mid-right)
    vec2 g = vec2((vUv.x - 0.55) * 0.95, (vUv.y - 0.42) * 1.45);
    float glow = exp(-dot(g, g) * 1.85) * 0.20;
    col = col * (1.0 + glow * 0.85) + vec3(glow * 0.14);

    // Subtle vertical depth vignette (keeps text crisp without crushing colors into mud)
    float vig = 1.0 - 0.14 * pow(abs(vUv.y - 0.48) * 2.0, 2.2);
    col *= vig;

    // Smooth blend to PS3 override/coldboot1 & override/black velvet obsidian
    col = mix(col, vec3(0.002, 0.002, 0.003), clamp(uBlackBlend, 0.0, 1.0));

    // 8-bit dither to eliminate gradient banding on OLED screens
    float dither = (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    fragColor = vec4(clamp(col + dither, 0.0, 1.0), 1.0);
}
)";

// True 3D perspective PS3 3.00+ silk cloth ribbon with analytical surface normals (dP/du x dP/dv)
const char* kSilkVS = R"(#version 300 es
precision highp float;
layout(location = 0) in vec2 aGrid; // u in [0,1], v in [0,1]
uniform float uTime;
uniform float uLayer; // 0.0 (back), 0.5 (mid), 1.0 (front)
uniform float uAspect;
uniform float uSurge;   // 0.0 steady, >0 coldboot/gameboot sweep
uniform float uPerturb; // 0.0 calm coldboot1 cloth, 1.0 full XMB perturbation
uniform float uZOffset; // camera Z shift (negative distant, positive gameboot3 fly-through)
out vec3 vNormal;
out vec3 vViewDir;
out vec2 vUv;
out float vFold;
out float vDepth;

vec3 evalRibbon(float u, float v, float t, float layer, float surge, float perturb, float zOff) {
    // Sweeping wide ribbon spanning beyond viewport edges
    float s = u * 2.0 - 1.0; // -1..1
    float w = v * 2.0 - 1.0; // -1..1

    // Layer phase separation creates lush multi-layered silk folds
    float lp = layer * 2.15;
    float spd = 0.24 + layer * 0.035;
    float tt = t * spd + surge * 1.4;

    // Sweeping diagonal S-curve matching real PS3 lines.qrc XMB posture
    float x = s * 3.85;
    float spineY = -0.10
                 + (0.34 * sin(s * 1.65 + tt * 0.78 + lp)
                 +  0.16 * perturb * cos(s * 2.95 - tt * 0.52 + lp * 0.65))
                 + 0.14 * s
                 + (layer - 0.5) * 0.24
                 + surge * 0.18 * sin(s * 2.2 - surge * 2.0);
    float spineZ = -2.75
                 + zOff
                 + 0.58 * cos(s * 1.45 + tt * 0.62 + lp * 0.8)
                 + 0.28 * perturb * sin(s * 2.80 + tt * 0.44 - lp)
                 - layer * 0.32
                 + surge * 0.35;

    // Graceful non-self-intersecting 3D cloth twist for broad creamy Fresnel silk folds (zero narrow streaks)
    float twist = (0.38 * sin(s * 1.30 - tt * 0.46 + lp * 1.20)
                +  0.18 * cos(s * 2.05 + tt * 0.30 + lp * 0.50)
                +  0.12 * sin(w * 1.00 + s * 1.3 - tt * 0.34)) * (0.22 + 0.78 * perturb)
                + (layer - 0.5) * 0.26;

    float halfW = (0.86 + 0.18 * perturb * sin(s * 1.85 + tt * 0.44 + lp))
                * (1.0 - 0.06 * layer)
                * (1.0 + surge * 0.12);

    float dy = w * halfW * cos(twist);
    float dz = w * halfW * sin(twist) * 1.05;

    // Gentle broad cloth ripple across width
    float ripple = 0.055 * perturb * sin(s * 3.6 + w * 2.1 + tt * 0.85 + lp);
    float y = spineY + dy + ripple * cos(twist);
    float z = spineZ + dz + ripple * sin(twist) * 0.55;

    return vec3(x, y, z);
}

void main() {
    float u = aGrid.x;
    float v = aGrid.y;
    vUv = aGrid;

    // 3-tap forward difference (cuts vertex trig evaluations by 40% vs 5-tap central diff)
    const float du = 0.010;
    const float dv = 0.020;
    vec3 p  = evalRibbon(u, v, uTime, uLayer, uSurge, uPerturb, uZOffset);
    vec3 pu = evalRibbon(u + du, v, uTime, uLayer, uSurge, uPerturb, uZOffset) - p;
    vec3 pv = evalRibbon(u, v + dv, uTime, uLayer, uSurge, uPerturb, uZOffset) - p;

    vec3 n = normalize(cross(pu, pv));
    vec3 viewDir = normalize(-p); // camera at origin looking along -Z

    vNormal = n;
    vViewDir = viewDir;
    vFold = clamp(1.0 - abs(dot(n, viewDir)), 0.0, 1.0);
    vDepth = clamp((-p.z - 1.5) / 3.0, 0.0, 1.0);

    // Perspective projection matching LINE1/BACKGROUND FOVY ≈ 71.846 deg
    float tanHalfFov = 0.7245; // tan(71.846/2 deg)
    float scaleY = 1.0 / tanHalfFov;
    float scaleX = scaleY / max(uAspect, 0.6);
    float invZ = 1.0 / max(-p.z, 0.35);

    gl_Position = vec4(p.x * scaleX * invZ, p.y * scaleY * invZ, clamp((-p.z - 1.0) * 0.1, -0.9, 0.9), 1.0);
}
)";

// Authentic PS3 silk shading: pure grazing-angle Fresnel folds + Sony freslut.tga + Noise.tga shimmer
const char* kSilkFS = R"(#version 300 es
precision highp float;
in vec3 vNormal;
in vec3 vViewDir;
in vec2 vUv;
in float vFold;
in float vDepth;
uniform vec3 uColor;
uniform float uLayer;
uniform float uBright;
uniform float uTime;
uniform sampler2D uFresLut;
uniform float uHasFres;
uniform sampler2D uNoiseTex;
uniform float uHasNoise;
out vec4 fragColor;
void main() {
    vec3 n = normalize(vNormal);
    vec3 v = normalize(vViewDir);
    float ndv = abs(dot(n, v));
    float fres = clamp(1.0 - ndv, 0.0, 1.0);

    // Soft organic cloth silhouette fade (ZERO harsh white pipe lines along v=0.06/0.94!)
    float sinV = sin(vUv.y * 3.14159265);
    float envV = pow(max(sinV, 0.0), 1.55);
    float envU = smoothstep(0.0, 0.12, vUv.x) * smoothstep(1.0, 0.88, vUv.x);

    // Sample Sony's freslut.tga (R=grazing silk peak, G=mid specular ribbon sheen)
    float lutPeak = pow(fres, 2.35);
    float lutSpec = pow(fres, 5.2);
    if (uHasFres > 0.5) {
        vec2 fuv = vec2(clamp(fres, 0.01, 0.99), 0.5);
        vec3 fl = texture(uFresLut, fuv).rgb;
        lutPeak = mix(lutPeak, max(fl.r, fl.g * 0.72), 0.48);
        lutSpec = mix(lutSpec, fl.g, 0.35);
    }

    // Subtle fabric micro-shimmer from Sony's Noise.tga
    float shimmer = 1.0;
    if (uHasNoise > 0.5) {
        vec2 nuv = vec2(vUv.x * 2.5 + uTime * 0.012, vUv.y * 1.4 - uTime * 0.008);
        shimmer = 0.92 + 0.16 * texture(uNoiseTex, nuv).r;
    }

    // Soft directional silk highlight across folds
    vec3 lDir = normalize(vec3(0.32, 0.68, 0.66));
    float spec = pow(max(dot(reflect(-lDir, n), v), 0.0), 18.0) * 0.24
               + pow(max(dot(reflect(-lDir, -n), v), 0.0), 18.0) * 0.18;

    // Soft broad silk fold peak (smoothstep eliminates narrow vertical edge-on pinch streaks)
    float edgeSoft = smoothstep(0.0, 0.36, ndv);
    float body = envV * (0.075 + 0.095 * (1.0 - ndv));
    float crease = envV * edgeSoft * (lutPeak * 0.56 + lutSpec * 0.28 + spec) * shimmer;

    // Luminous airy PS3 silk tint over monthly sky
    vec3 baseTint = mix(uColor, vec3(1.0), 0.72);
    vec3 creaseCol = mix(uColor, vec3(1.0), 0.95);
    vec3 col = baseTint * body + creaseCol * crease;

    float layerW = 0.70 + 0.30 * uLayer;
    float alpha = clamp((body + crease) * envU * layerW * uBright * (1.06 - vDepth * 0.20), 0.0, 0.76);
    fragColor = vec4(col, alpha);
}
)";

// Classic PS3 (1.00 - 2.80) sweeping layered translucent ribbon strands
const char* kClassicVS = R"(#version 300 es
precision highp float;
layout(location = 0) in vec2 aGrid;
uniform float uTime;
uniform float uLayer;
uniform float uAspect;
uniform float uSurge;
uniform float uZOffset;
out float vV;
out float vU;
out float vFold;
void main() {
    float u = aGrid.x;
    float v = aGrid.y;
    vU = u; vV = v;
    float s = u * 2.0 - 1.0;
    float lp = uLayer * 1.15;
    float t = uTime * (0.28 + uLayer * 0.03) + lp + uSurge * 1.2;

    float spineY = -0.06 + 0.34 * sin(s * 1.9 + t) + 0.14 * cos(s * 3.1 - t * 0.65)
                 + 0.10 * s + (uLayer - 0.5) * 0.22;
    float twist = sin(s * 2.4 - t * 0.7 + lp);
    float zoom = 1.0 + clamp(uZOffset * 0.18, -0.18, 0.45);
    float halfW = (0.095 + 0.065 * sin(s * 2.6 + t * 0.55 + lp)) * (0.85 + 0.3 * abs(twist)) * zoom;
    float y = spineY * zoom + (v - 0.5) * halfW * 2.0;
    vFold = clamp(1.0 - abs(twist) * 0.6, 0.2, 1.0);
    gl_Position = vec4(s * 1.18, y, 0.0, 1.0);
}
)";

const char* kClassicFS = R"(#version 300 es
precision highp float;
in float vV;
in float vU;
in float vFold;
uniform vec3 uColor;
uniform float uLayer;
out vec4 fragColor;
void main() {
    float sinV = sin(vV * 3.14159265);
    float body = pow(max(sinV, 0.0), 2.2) * 0.14 * vFold;
    float core = pow(max(sinV, 0.0), 9.0) * 0.15;
    float edge = smoothstep(0.0, 0.10, vU) * smoothstep(1.0, 0.90, vU);
    vec3 col = mix(uColor, vec3(1.0), 0.68);
    fragColor = vec4(col, (body + core) * edge * (0.45 + 0.38 * uLayer));
}
)";

// Floating PS3 depth-of-field bokeh sparkles with subtle iridescent rainbow glint (PARTICLES.mnu)
const char* kPartVS = R"(#version 300 es
precision highp float;
layout(location = 0) in vec4 aPosSpd;  // x, y, z(depth 0..1), speed
layout(location = 1) in vec3 aSizePh;  // size, phase, drift
uniform float uTime;
uniform float uAspect;
out float vAlpha;
out float vDepth;
out float vPhase;
void main() {
    float depth = aPosSpd.z;
    float t = uTime * aPosSpd.w + aSizePh.y;
    // Gentle rightward drift matching PARTICLES.mnu wind_dir_x=0.34
    float x = fract(aPosSpd.x + t * 0.016 + sin(t * 0.38) * 0.022 * aSizePh.z) * 2.3 - 1.15;
    float y = fract(aPosSpd.y + t * 0.008 + cos(t * 0.31) * 0.028) * 2.2 - 1.1;

    float twinkle = 0.42 + 0.58 * sin(uTime * (0.75 + aPosSpd.w * 0.65) + aSizePh.y * 5.0);
    float edgeFade = smoothstep(-1.15, -0.82, x) * smoothstep(1.15, 0.82, x)
                   * smoothstep(-1.1, -0.78, y) * smoothstep(1.1, 0.78, y);

    // Mid-plane stars are sharper and brighter; near/far particles blur softly
    float focusPlane = abs(depth - 0.38);
    float dofAlpha = mix(0.68, 0.24, smoothstep(0.0, 0.6, focusPlane));
    vAlpha = twinkle * edgeFade * dofAlpha;
    vDepth = depth;
    vPhase = aSizePh.y + uTime * 0.08;

    gl_Position = vec4(x, y, 0.0, 1.0);
    gl_PointSize = aSizePh.x * (0.55 + focusPlane * 2.15) * (uAspect > 1.5 ? 1.0 : 0.85);
}
)";

const char* kPartFS = R"(#version 300 es
precision mediump float;
in float vAlpha;
in float vDepth;
in float vPhase;
uniform float uAlpha;
uniform sampler2D uIridTex;
uniform float uHasIrid;
out vec4 fragColor;
void main() {
    vec2 d = (gl_PointCoord - 0.5) * 2.0;
    float r = length(d);
    if (r >= 1.0) discard;

    // Crisp pinpoint stars in mid-plane, dreamy out-of-focus bokeh orbs in near/far planes
    float blurAmt = smoothstep(0.0, 0.55, abs(vDepth - 0.38));
    float sharp = pow(1.0 - r, 3.6) * 1.15;
    float bokeh = smoothstep(1.0, 0.58, r) * (0.62 + 0.38 * smoothstep(0.42, 0.82, r));
    float shape = mix(sharp, bokeh, blurAmt * 0.85);

    vec3 col = vec3(0.95, 0.98, 1.0);
    if (uHasIrid > 0.5) {
        vec2 iuv = vec2(0.5 + 0.35 * cos(vPhase + r * 1.2), 0.5 + 0.35 * sin(vPhase + r * 1.2));
        vec3 irid = texture(uIridTex, iuv).rgb;
        col = mix(col, irid, 0.14);
    }
    fragColor = vec4(col, shape * vAlpha * uAlpha);
}
)";

// Bilinear-optimized 3-tap separable Gaussian with subtle chromatic RGB spread (HDR.mnu R=1.24, G=1.43, B=1.56)
const char* kBlurFS = R"(#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uTex;
uniform vec2 uDir;      // (1/w, 0) or (0, 1/h)
uniform vec3 uChromRad; // (1.24, 1.43, 1.56)
uniform float uGain;
out vec4 fragColor;
void main() {
    const float w0 = 0.2270270;
    const float w1 = 0.3162162;
    const float w2 = 0.0702703;
    const float o1 = 1.3846154;
    const float o2 = 3.2307692;

    vec3 sum = texture(uTex, vUv).rgb * w0;

    sum.r += (texture(uTex, vUv + uDir * (o1 * uChromRad.r)).r + texture(uTex, vUv - uDir * (o1 * uChromRad.r)).r) * w1;
    sum.g += (texture(uTex, vUv + uDir * (o1 * uChromRad.g)).g + texture(uTex, vUv - uDir * (o1 * uChromRad.g)).g) * w1;
    sum.b += (texture(uTex, vUv + uDir * (o1 * uChromRad.b)).b + texture(uTex, vUv - uDir * (o1 * uChromRad.b)).b) * w1;

    sum.r += (texture(uTex, vUv + uDir * (o2 * uChromRad.r)).r + texture(uTex, vUv - uDir * (o2 * uChromRad.r)).r) * w2;
    sum.g += (texture(uTex, vUv + uDir * (o2 * uChromRad.g)).g + texture(uTex, vUv - uDir * (o2 * uChromRad.g)).g) * w2;
    sum.b += (texture(uTex, vUv + uDir * (o2 * uChromRad.b)).b + texture(uTex, vUv - uDir * (o2 * uChromRad.b)).b) * w2;

    fragColor = vec4(sum * uGain, 1.0);
}
)";

Color lerp(const Color& a, const Color& b, float t) {
    return {a.r + (b.r - a.r) * t, a.g + (b.g - a.g) * t, a.b + (b.b - a.b) * t, 1.0f};
}

// Defaults directly from PS3 4.93 lines.qrc month_bg/{rgb,night}/01..12.dds
void init_default_months(std::array<MonthPalette, 12>& m) {
    struct Row { int dt[3], dm[3], db[3], nt[3], nm[3], nb[3]; };
    static const Row kRows[12] = {
        {{222,222,222},{186,186,186},{214,214,214},{181,181,181},{82,82,82},{22,22,22}},     // Jan
        {{207,177,26}, {205,163,14}, {215,216,41}, {201,195,145},{85,80,50},{22,22,14}},     // Feb
        {{145,194,44}, {108,169,25}, {122,188,24}, {158,176,121},{70,77,51},{18,20,14}},     // Mar
        {{221,147,162},{223,126,152},{226,97,130}, {201,166,173},{108,87,91},{16,15,15}},    // Apr
        {{22,133,22},  {22,133,22},  {22,134,22},  {44,112,44},{26,47,26},{14,26,14}},       // May
        {{185,106,214},{155,101,210},{127,92,207}, {206,159,218},{89,73,102},{9,9,10}},      // Jun
        {{0,198,175},  {2,205,195},  {4,211,214},  {8,118,113},{18,54,53},{17,19,19}},       // Jul
        {{10,34,126},  {10,104,187}, {41,171,214}, {47,139,158},{0,51,97},{0,7,60}},         // Aug
        {{171,59,176}, {178,66,189}, {193,81,211}, {87,0,114},{61,0,74},{45,0,50}},          // Sep
        {{225,162,14}, {225,163,8},  {225,180,4},  {216,143,0},{87,53,0},{5,0,0}},           // Oct
        {{119,74,24},  {134,92,32},  {152,116,46}, {127,85,37},{75,54,24},{17,17,16}},       // Nov
        {{229,67,46},  {227,65,44},  {228,66,45},  {143,51,38},{45,24,21},{14,13,13}},       // Dec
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

Texture load_effect_tex(const std::string& path, bool clamp) {
    int w = 0, h = 0;
    std::vector<uint8_t> rgba;
    if (!load_png_rgba(path, w, h, rgba)) return {};
    return upload_rgba_texture(w, h, rgba.data(), clamp, false);
}

}  // namespace

bool WaveRenderer::init(const std::string& resource_root) {
    init_default_months(months_);
    load_palettes(resource_root + "/effects/wave_params.json");
    init_particles();

    // Load Sony's authentic QGL lookup textures
    tex_freslut_ = load_effect_tex(resource_root + "/effects/freslut.png", true);
    tex_noise_   = load_effect_tex(resource_root + "/effects/noise.png", false);
    tex_irid_    = load_effect_tex(resource_root + "/effects/proc_iridescent.png", true);

    prog_bg_        = compile_program(kBgVS, kBgFS, "wave_bg");
    prog_silk_      = compile_program(kSilkVS, kSilkFS, "wave_silk");
    prog_classic_   = compile_program(kClassicVS, kClassicFS, "wave_classic");
    prog_particles_ = compile_program(kPartVS, kPartFS, "wave_particles");
    prog_blur_      = compile_program(kBgVS, kBlurFS, "wave_blur");
    if (!prog_bg_ || !prog_silk_ || !prog_classic_ || !prog_particles_ || !prog_blur_) return false;

    u_bg_top_   = glGetUniformLocation(prog_bg_, "uTop");
    u_bg_mid_   = glGetUniformLocation(prog_bg_, "uMid");
    u_bg_bot_   = glGetUniformLocation(prog_bg_, "uBot");
    u_bg_time_  = glGetUniformLocation(prog_bg_, "uTime");
    u_bg_black_ = glGetUniformLocation(prog_bg_, "uBlackBlend");

    u_silk_time_     = glGetUniformLocation(prog_silk_, "uTime");
    u_silk_col_      = glGetUniformLocation(prog_silk_, "uColor");
    u_silk_layer_    = glGetUniformLocation(prog_silk_, "uLayer");
    u_silk_aspect_   = glGetUniformLocation(prog_silk_, "uAspect");
    u_silk_bright_   = glGetUniformLocation(prog_silk_, "uBright");
    u_silk_surge_    = glGetUniformLocation(prog_silk_, "uSurge");
    u_silk_perturb_  = glGetUniformLocation(prog_silk_, "uPerturb");
    u_silk_zoff_     = glGetUniformLocation(prog_silk_, "uZOffset");
    u_silk_fres_     = glGetUniformLocation(prog_silk_, "uFresLut");
    u_silk_has_fres_ = glGetUniformLocation(prog_silk_, "uHasFres");
    u_silk_noise_    = glGetUniformLocation(prog_silk_, "uNoiseTex");
    u_silk_has_noise_= glGetUniformLocation(prog_silk_, "uHasNoise");

    u_cls_time_   = glGetUniformLocation(prog_classic_, "uTime");
    u_cls_col_    = glGetUniformLocation(prog_classic_, "uColor");
    u_cls_layer_  = glGetUniformLocation(prog_classic_, "uLayer");
    u_cls_aspect_ = glGetUniformLocation(prog_classic_, "uAspect");
    u_cls_surge_  = glGetUniformLocation(prog_classic_, "uSurge");
    u_cls_zoff_   = glGetUniformLocation(prog_classic_, "uZOffset");

    u_pt_time_     = glGetUniformLocation(prog_particles_, "uTime");
    u_pt_aspect_   = glGetUniformLocation(prog_particles_, "uAspect");
    u_pt_alpha_    = glGetUniformLocation(prog_particles_, "uAlpha");
    u_pt_irid_     = glGetUniformLocation(prog_particles_, "uIridTex");
    u_pt_has_irid_ = glGetUniformLocation(prog_particles_, "uHasIrid");

    u_blur_tex_   = glGetUniformLocation(prog_blur_, "uTex");
    u_blur_dir_   = glGetUniformLocation(prog_blur_, "uDir");
    u_blur_chrom_ = glGetUniformLocation(prog_blur_, "uChromRad");
    u_blur_gain_  = glGetUniformLocation(prog_blur_, "uGain");

    // Fullscreen bg/blur triangle
    static const float bg_verts[6] = {-1.f, -1.f, 3.f, -1.f, -1.f, 3.f};
    glGenVertexArrays(1, &vao_bg_);
    glGenBuffers(1, &vbo_bg_);
    glBindVertexArray(vao_bg_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_bg_);
    glBufferData(GL_ARRAY_BUFFER, sizeof(bg_verts), bg_verts, GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 2 * sizeof(float), (void*)0);

    // Dual-LOD ribbon mesh grids: 84x20 full-res + 40x10 lightweight bloom pass (~85% fewer vertex ops)
    auto build_grid_mesh = [](int seg_x, int seg_y, GLuint& vao, GLuint& vbo, GLuint& ebo, GLsizei& idx_count) {
        std::vector<float> grid;
        grid.reserve(static_cast<size_t>(seg_x + 1) * (seg_y + 1) * 2);
        for (int y = 0; y <= seg_y; ++y) {
            float v = static_cast<float>(y) / seg_y;
            for (int x = 0; x <= seg_x; ++x) {
                float u = static_cast<float>(x) / seg_x;
                grid.push_back(u);
                grid.push_back(v);
            }
        }
        std::vector<uint16_t> idx;
        idx.reserve(static_cast<size_t>(seg_x) * seg_y * 6);
        int stride = seg_x + 1;
        for (int y = 0; y < seg_y; ++y) {
            for (int x = 0; x < seg_x; ++x) {
                uint16_t a = static_cast<uint16_t>(y * stride + x);
                uint16_t b = static_cast<uint16_t>(a + 1);
                uint16_t c = static_cast<uint16_t>(a + stride);
                uint16_t d = static_cast<uint16_t>(c + 1);
                idx.push_back(a); idx.push_back(b); idx.push_back(d);
                idx.push_back(a); idx.push_back(d); idx.push_back(c);
            }
        }
        idx_count = static_cast<GLsizei>(idx.size());

        glGenVertexArrays(1, &vao);
        glGenBuffers(1, &vbo);
        glGenBuffers(1, &ebo);
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, static_cast<GLsizeiptr>(grid.size() * sizeof(float)), grid.data(), GL_STATIC_DRAW);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, static_cast<GLsizeiptr>(idx.size() * sizeof(uint16_t)), idx.data(), GL_STATIC_DRAW);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 2 * sizeof(float), (void*)0);
    };
    build_grid_mesh(kSegX, kSegY, vao_ribbon_, vbo_ribbon_, ebo_ribbon_, idx_count_);
    build_grid_mesh(kBloomSegX, kBloomSegY, vao_ribbon_low_, vbo_ribbon_low_, ebo_ribbon_low_, idx_count_low_);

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
    LOGI("WaveRenderer initialized (freslut=%d noise=%d irid=%d)",
         tex_freslut_.valid() ? 1 : 0, tex_noise_.valid() ? 1 : 0, tex_irid_.valid() ? 1 : 0);
    return true;
}

void WaveRenderer::ensure_bloom_fbos(int surf_w, int surf_h) {
    int bw = std::max(128, surf_w / 4);
    int bh = std::max(72, surf_h / 4);
    if (bloom_ready_ && bloom_w_ == bw && bloom_h_ == bh) return;

    destroy_bloom_fbos();

    GLint prev_fbo = 0;
    glGetIntegerv(GL_FRAMEBUFFER_BINDING, &prev_fbo);

    auto make_fbo = [&](GLuint& fbo, GLuint& tex) -> bool {
        glGenTextures(1, &tex);
        glBindTexture(GL_TEXTURE_2D, tex);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, bw, bh, 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);

        glGenFramebuffers(1, &fbo);
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0);
        GLenum st = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        if (st != GL_FRAMEBUFFER_COMPLETE) {
            LOGW("Bloom FBO incomplete: 0x%x", st);
            return false;
        }
        return true;
    };

    bool ok_a = make_fbo(fbo_bloom_a_, tex_bloom_a_);
    bool ok_b = ok_a && make_fbo(fbo_bloom_b_, tex_bloom_b_);
    glBindFramebuffer(GL_FRAMEBUFFER, prev_fbo);

    if (ok_b) {
        bloom_w_ = bw;
        bloom_h_ = bh;
        bloom_ready_ = true;
    } else {
        destroy_bloom_fbos();
    }
}

void WaveRenderer::destroy_bloom_fbos() {
    if (fbo_bloom_a_) { glDeleteFramebuffers(1, &fbo_bloom_a_); fbo_bloom_a_ = 0; }
    if (fbo_bloom_b_) { glDeleteFramebuffers(1, &fbo_bloom_b_); fbo_bloom_b_ = 0; }
    if (tex_bloom_a_) { glDeleteTextures(1, &tex_bloom_a_); tex_bloom_a_ = 0; }
    if (tex_bloom_b_) { glDeleteTextures(1, &tex_bloom_b_); tex_bloom_b_ = 0; }
    bloom_w_ = bloom_h_ = 0;
    bloom_ready_ = false;
}

void WaveRenderer::shutdown() {
    destroy_bloom_fbos();
    destroy_texture(tex_freslut_);
    destroy_texture(tex_noise_);
    destroy_texture(tex_irid_);
    if (vao_bg_) { glDeleteVertexArrays(1, &vao_bg_); vao_bg_ = 0; }
    if (vbo_bg_) { glDeleteBuffers(1, &vbo_bg_); vbo_bg_ = 0; }
    if (vao_ribbon_) { glDeleteVertexArrays(1, &vao_ribbon_); vao_ribbon_ = 0; }
    if (vbo_ribbon_) { glDeleteBuffers(1, &vbo_ribbon_); vbo_ribbon_ = 0; }
    if (ebo_ribbon_) { glDeleteBuffers(1, &ebo_ribbon_); ebo_ribbon_ = 0; }
    if (vao_ribbon_low_) { glDeleteVertexArrays(1, &vao_ribbon_low_); vao_ribbon_low_ = 0; }
    if (vbo_ribbon_low_) { glDeleteBuffers(1, &vbo_ribbon_low_); vbo_ribbon_low_ = 0; }
    if (ebo_ribbon_low_) { glDeleteBuffers(1, &ebo_ribbon_low_); ebo_ribbon_low_ = 0; }
    idx_count_ = idx_count_low_ = 0;
    if (vao_pts_) { glDeleteVertexArrays(1, &vao_pts_); vao_pts_ = 0; }
    if (vbo_pts_) { glDeleteBuffers(1, &vbo_pts_); vbo_pts_ = 0; }
    if (prog_bg_) { glDeleteProgram(prog_bg_); prog_bg_ = 0; }
    if (prog_silk_) { glDeleteProgram(prog_silk_); prog_silk_ = 0; }
    if (prog_classic_) { glDeleteProgram(prog_classic_); prog_classic_ = 0; }
    if (prog_particles_) { glDeleteProgram(prog_particles_); prog_particles_ = 0; }
    if (prog_blur_) { glDeleteProgram(prog_blur_); prog_blur_ = 0; }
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
        p.z = rnd();
        p.speed = 0.22f + rnd() * 0.85f;
        p.size = 6.0f + rnd() * 14.5f;
        p.phase = rnd() * 12.0f;
        p.drift = 0.35f + rnd() * 1.25f;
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

    // Authentic PS3 time-of-day brightness curve without crushing vibrant monthly colors into mud!
    float day_factor = 1.0f;
    if (bg_mode == 1) {
        day_factor = 0.96f;
    } else if (bg_mode == 2) {
        day_factor = 0.08f;
    } else {
        float h = hour_of_day;
        if (h >= 7.0f && h <= 16.5f) day_factor = 0.90f;
        else if (h > 16.5f && h < 21.0f) day_factor = 0.90f - 0.72f * ((h - 16.5f) / 4.5f);
        else if (h >= 5.0f && h < 7.0f) day_factor = 0.18f + 0.72f * ((h - 5.0f) / 2.0f);
        else day_factor = 0.18f;
    }

    Color dt = mp.day_top, dm = mp.day_mid, db = mp.day_bot;
    Color nt = mp.night_top, nm = mp.night_mid, nb = mp.night_bot;

    out_top = lerp(nt, dt, day_factor);
    out_mid = lerp(nm, dm, day_factor);
    out_bot = lerp(nb, db, day_factor);

    // Subtle PS3 calibrated exposure so white Rodin text stays crystal clear on bright months (Jan/Feb/Oct)
    // while keeping rich iconic ruby (Dec), royal blue (Aug), and emerald (May) saturation!
    float lum_mid = 0.2126f * out_mid.r + 0.7152f * out_mid.g + 0.0722f * out_mid.b;
    float exp_scale = (lum_mid > 0.55f) ? 0.62f : (lum_mid > 0.35f ? 0.78f : 0.92f);

    out_top = {out_top.r * 0.72f * exp_scale, out_top.g * 0.72f * exp_scale, out_top.b * 0.76f * exp_scale, 1.0f};
    out_mid = {out_mid.r * 0.86f * exp_scale, out_mid.g * 0.86f * exp_scale, out_mid.b * 0.90f * exp_scale, 1.0f};
    out_bot = {out_bot.r * 0.64f * exp_scale, out_bot.g * 0.64f * exp_scale, out_bot.b * 0.68f * exp_scale, 1.0f};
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
    bool sparkles_enabled,
    const WaveTransitionParams& tp) {
    if (last_time_ < 0.0f) last_time_ = time_sec;
    float dt = time_sec - last_time_;
    if (dt < 0.0f || dt > 0.25f) dt = 0.016f;
    last_time_ = time_sec;

    float speed = (wave_mode == 0) ? 1.0f : (wave_mode == 1 ? 0.38f : 0.0f);
    sim_time_ += dt * speed * tp.wave_speed_mul;

    Color top, mid, bot, wave_col;
    compute_colors(month_1_12, hour_of_day, color_index, bg_mode, top, mid, bot, wave_col);
    float aspect = logical_w / (logical_h > 0.0f ? logical_h : 1.0f);

    // Save caller framebuffer & viewport (critical for GLSurfaceView + bloom pass)
    GLint prev_fbo = 0;
    glGetIntegerv(GL_FRAMEBUFFER_BINDING, &prev_fbo);
    GLint vp[4] = {0, 0, static_cast<GLint>(logical_w), static_cast<GLint>(logical_h)};
    glGetIntegerv(GL_VIEWPORT, vp);

    glDisable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
    glDisable(GL_BLEND);

    // 1. Background monthly sky gradient (smoothly blends to override/coldboot1 or override/black)
    glUseProgram(prog_bg_);
    glUniform3f(u_bg_top_, top.r, top.g, top.b);
    glUniform3f(u_bg_mid_, mid.r, mid.g, mid.b);
    glUniform3f(u_bg_bot_, bot.r, bot.g, bot.b);
    glUniform1f(u_bg_time_, sim_time_);
    glUniform1f(u_bg_black_, tp.sky_black_blend);
    glBindVertexArray(vao_bg_);
    glDrawArrays(GL_TRIANGLES, 0, 3);

    if (wave_mode == 3 || tp.wave_bright <= 0.004f) {
        glBindVertexArray(0);
        return;
    }

    auto render_ribbons_and_particles = [&](float bright_mul, bool use_low_mesh) {
        glEnable(GL_BLEND);
        glBindVertexArray(use_low_mesh ? vao_ribbon_low_ : vao_ribbon_);
        const GLsizei count = use_low_mesh ? idx_count_low_ : idx_count_;
        if (theme_style == 1) {
            glBlendFunc(GL_SRC_ALPHA, GL_ONE);
            glUseProgram(prog_classic_);
            glUniform1f(u_cls_time_, sim_time_);
            glUniform3f(u_cls_col_, wave_col.r, wave_col.g, wave_col.b);
            glUniform1f(u_cls_aspect_, aspect);
            glUniform1f(u_cls_surge_, tp.wave_surge);
            glUniform1f(u_cls_zoff_, tp.wave_z_offset);
            for (int i = 0; i < 5; ++i) {
                glUniform1f(u_cls_layer_, static_cast<float>(i) / 4.0f);
                glDrawElements(GL_TRIANGLES, count, GL_UNSIGNED_SHORT, nullptr);
            }
        } else {
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            glUseProgram(prog_silk_);
            glUniform1f(u_silk_time_, sim_time_);
            glUniform3f(u_silk_col_, wave_col.r, wave_col.g, wave_col.b);
            glUniform1f(u_silk_aspect_, aspect);
            glUniform1f(u_silk_bright_, (theme_style == 2 ? 0.88f : 1.0f) * bright_mul);
            glUniform1f(u_silk_surge_, tp.wave_surge);
            glUniform1f(u_silk_perturb_, tp.wave_perturb);
            glUniform1f(u_silk_zoff_, tp.wave_z_offset);

            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, tex_freslut_.valid() ? tex_freslut_.id : 0);
            glUniform1i(u_silk_fres_, 0);
            glUniform1f(u_silk_has_fres_, tex_freslut_.valid() ? 1.0f : 0.0f);

            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, tex_noise_.valid() ? tex_noise_.id : 0);
            glUniform1i(u_silk_noise_, 1);
            glUniform1f(u_silk_has_noise_, tex_noise_.valid() ? 1.0f : 0.0f);

            for (int i = 0; i < 3; ++i) {
                glUniform1f(u_silk_layer_, static_cast<float>(i) * 0.5f);
                glDrawElements(GL_TRIANGLES, count, GL_UNSIGNED_SHORT, nullptr);
            }
            glActiveTexture(GL_TEXTURE0);
        }

        if (sparkles_enabled && theme_style != 1 && !use_low_mesh) {
            glBlendFunc(GL_SRC_ALPHA, GL_ONE);
            glUseProgram(prog_particles_);
            glUniform1f(u_pt_time_, sim_time_);
            glUniform1f(u_pt_aspect_, aspect);
            glUniform1f(u_pt_alpha_, 0.72f * std::min(1.0f, bright_mul));
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, tex_irid_.valid() ? tex_irid_.id : 0);
            glUniform1i(u_pt_irid_, 0);
            glUniform1f(u_pt_has_irid_, tex_irid_.valid() ? 1.0f : 0.0f);
            glBindVertexArray(vao_pts_);
            glDrawArrays(GL_POINTS, 0, static_cast<GLsizei>(particles_.size()));
        }
    };

    // 2. Render full-res ribbons + sparkles onto main framebuffer
    render_ribbons_and_particles(tp.wave_bright, false);

    // 3. Quarter-res HDR chromatic bloom pass (skipped when covered by opaque PIC1 or dimmed off)
    if (tp.skip_bloom_factor < 0.95f && tp.wave_bright > 0.02f) {
        ensure_bloom_fbos(vp[2], vp[3]);
        if (bloom_ready_) {
            glBindFramebuffer(GL_FRAMEBUFFER, fbo_bloom_a_);
            glViewport(0, 0, bloom_w_, bloom_h_);
            glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
            glClear(GL_COLOR_BUFFER_BIT);
            render_ribbons_and_particles(0.95f * tp.wave_bright, true);

            // Horizontal blur A -> B
            glDisable(GL_BLEND);
            glBindFramebuffer(GL_FRAMEBUFFER, fbo_bloom_b_);
            glViewport(0, 0, bloom_w_, bloom_h_);
            glUseProgram(prog_blur_);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, tex_bloom_a_);
            glUniform1i(u_blur_tex_, 0);
            glUniform2f(u_blur_dir_, 1.0f / static_cast<float>(bloom_w_), 0.0f);
            glUniform3f(u_blur_chrom_, 1.24f, 1.43f, 1.56f);
            glUniform1f(u_blur_gain_, 1.0f);
            glBindVertexArray(vao_bg_);
            glDrawArrays(GL_TRIANGLES, 0, 3);

            // Vertical blur B -> main FBO (additive soft HDR glare!)
            glBindFramebuffer(GL_FRAMEBUFFER, prev_fbo);
            glViewport(vp[0], vp[1], vp[2], vp[3]);
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE, GL_ONE);
            glBindTexture(GL_TEXTURE_2D, tex_bloom_b_);
            glUniform2f(u_blur_dir_, 0.0f, 1.0f / static_cast<float>(bloom_h_));
            float gain = (theme_style == 1 ? 0.16f : 0.32f) * (1.0f - tp.skip_bloom_factor);
            glUniform1f(u_blur_gain_, gain);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
    }

    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    glBindVertexArray(0);
}

}  // namespace ps3xmb
