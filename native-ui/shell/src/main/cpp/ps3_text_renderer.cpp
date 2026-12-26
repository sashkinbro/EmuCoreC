// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "ps3_text_renderer.h"

#include <algorithm>
#include <cmath>
#include <cstdio>

namespace ps3xmb {

namespace {
constexpr size_t kMaxShapedCache = 512;
}

bool TextRenderer::init(const std::string& resource_root) {
    font_regular_path_ = resource_root + "/fonts/SCE-PS3-RD-R-LATIN.TTF";
    font_bold_path_ = resource_root + "/fonts/SCE-PS3-RD-B-LATIN.TTF";
    return true;
}

void TextRenderer::shutdown() {
    clear_shaped_cache();
}

void TextRenderer::clear_shaped_cache() {
    for (auto& kv : shaped_cache_) {
        destroy_texture(kv.second.tex);
    }
    shaped_cache_.clear();
}

void TextRenderer::evict_if_needed() {
    if (shaped_cache_.size() <= kMaxShapedCache) return;
    // Evict oldest quarter
    std::vector<std::pair<uint64_t, std::string>> items;
    items.reserve(shaped_cache_.size());
    for (const auto& kv : shaped_cache_) {
        items.emplace_back(kv.second.last_use, kv.first);
    }
    std::sort(items.begin(), items.end());
    size_t kill = items.size() / 4;
    for (size_t i = 0; i < kill; ++i) {
        auto it = shaped_cache_.find(items[i].second);
        if (it != shaped_cache_.end()) {
            destroy_texture(it->second.tex);
            shaped_cache_.erase(it);
        }
    }
}

const TextRenderer::ShapedEntry* TextRenderer::get_shaped(
    const std::string& text, int tier_px, bool bold, int max_w) {
    if (text.empty()) return nullptr;
    int qmw = max_w > 0 ? std::max(64, ((max_w + 31) / 64) * 64) : 0;
    char hdr[32];
    int n = std::snprintf(hdr, sizeof(hdr), "%d%c_%d_", tier_px, bold ? 'B' : 'R', qmw);
    key_buf_.clear();
    if (n > 0) key_buf_.append(hdr, static_cast<size_t>(n));
    key_buf_.append(text);
    auto it = shaped_cache_.find(key_buf_);
    if (it != shaped_cache_.end()) {
        it->second.last_use = ++frame_tick_;
        return &it->second;
    }

    int w = 0, h = 0;
    std::vector<uint8_t> rgba;
    if (!rasterize_shaped_line_host(text, tier_px, bold, qmw, w, h, rgba) || w <= 0 || h <= 0) {
        return nullptr;
    }
    evict_if_needed();
    ShapedEntry entry;
    entry.tex = upload_rgba_texture(w, h, rgba.data(), true, true);
    entry.w = w;
    entry.h = h;
    entry.last_use = ++frame_tick_;
    auto res = shaped_cache_.emplace(key_buf_, entry);
    return &res.first->second;
}

float TextRenderer::measure_width(const std::string& text, float size_px, bool bold) {
    int tier_px = (size_px > 38.0f) ? 84 : 48;
    const ShapedEntry* e = get_shaped(text, tier_px, bold, 0);
    if (!e) return 0.0f;
    float scale = size_px / static_cast<float>(tier_px);
    return static_cast<float>(e->w) * scale;
}

float TextRenderer::draw_text(
    QuadBatch& batch,
    const std::string& text,
    float x,
    float y,
    float size_px,
    const Color& color,
    bool bold,
    int align,
    float max_width,
    bool shadow) {
    if (text.empty() || color.a <= 0.002f) return 0.0f;
    // Rasterize into just 2 crisp high-DPI tiers (48px UI / 84px titles) and scale smoothly on the GPU.
    // Eliminates mid-scroll JNI/StaticLayout/glTexImage2D hitches while keeping focus scaling razor sharp.
    int tier_px = (size_px > 38.0f) ? 84 : 48;
    float scale = size_px / static_cast<float>(tier_px);
    int raster_max_w = (max_width > 0.0f && scale > 0.01f)
        ? static_cast<int>(std::lround(max_width / scale)) : 0;

    const ShapedEntry* e = get_shaped(text, tier_px, bold, raster_max_w);
    if (!e || !e->tex.valid()) return 0.0f;

    float w = static_cast<float>(e->w) * scale;
    float h = static_cast<float>(e->h) * scale;
    float dx = x;
    if (align == 1) dx = x - w * 0.5f;
    else if (align == 2) dx = x - w;
    float dy = y - h * 0.5f;

    if (shadow) {
        // Authentic PS3 soft dark drop shadow
        batch.draw_tex(e->tex, dx + 2.0f, dy + 2.5f, w, h, Color::rgba(0.0f, 0.0f, 0.0f, color.a * 0.62f));
    }
    if (bold && color.a > 0.55f && color.r > 0.88f) {
        // Signature PlayStation 3 soft luminous halo on focused Rodin text
        batch.set_blend_additive(true);
        Color halo = Color::rgba(0.82f, 0.92f, 1.0f, color.a * 0.14f);
        batch.draw_tex(e->tex, dx - 1.5f, dy, w, h, halo);
        batch.draw_tex(e->tex, dx + 1.5f, dy, w, h, halo);
        batch.draw_tex(e->tex, dx, dy - 1.5f, w, h, halo);
        batch.draw_tex(e->tex, dx, dy + 1.5f, w, h, halo);
        batch.set_blend_additive(false);
    }
    batch.draw_tex(e->tex, dx, dy, w, h, color);
    return w;
}

float TextRenderer::draw_tracked_wordmark(
    QuadBatch& batch,
    const std::string& text,
    float cx,
    float cy,
    float size_px,
    float tracking_px,
    const Color& color,
    float blur_spread,
    float blur_alpha,
    float sheen_pos,
    float sheen_alpha) {
    if (text.empty() || color.a <= 0.002f) return 0.0f;
    int tier_px = 84;
    float scale = size_px / static_cast<float>(tier_px);

    // Measure individual glyph textures once (cached in shaped_cache_) without heap allocation
    struct GlyphItem { const ShapedEntry* e; float w; float h; };
    GlyphItem glyphs[64];
    size_t glyph_count = 0;
    float total_w = 0.0f;
    char ch_s[2] = {0, 0};
    const size_t max_chars = std::min<size_t>(text.size(), 64);
    for (size_t i = 0; i < max_chars; ++i) {
        ch_s[0] = text[i];
        if (ch_s[0] == ' ') {
            total_w += size_px * 0.34f + tracking_px;
            glyphs[glyph_count++] = {nullptr, size_px * 0.34f, 0.0f};
            continue;
        }
        const ShapedEntry* e = get_shaped(std::string(ch_s, 1), tier_px, true, 0);
        if (!e || !e->tex.valid()) continue;
        float gw = static_cast<float>(e->w) * scale;
        float gh = static_cast<float>(e->h) * scale;
        glyphs[glyph_count++] = {e, gw, gh};
        total_w += gw;
        if (i + 1 < max_chars) total_w += tracking_px;
    }
    if (total_w <= 0.0f || glyph_count == 0) return 0.0f;

    float start_x = cx - total_w * 0.5f;

    // 1. Soft mtrl_blur additive outer bloom halo (mimics coldboot.raf new_logo_blur.gtf)
    if (blur_alpha > 0.004f) {
        batch.set_blend_additive(true);
        const float bx_offs[4] = {-blur_spread, blur_spread, 0.0f, 0.0f};
        const float by_offs[4] = {0.0f, 0.0f, -blur_spread * 0.72f, blur_spread * 0.72f};
        const float diag = blur_spread * 0.68f;
        const float dx_offs[4] = {-diag, diag, -diag, diag};
        const float dy_offs[4] = {-diag * 0.72f, -diag * 0.72f, diag * 0.72f, diag * 0.72f};
        float x = start_x;
        for (size_t i = 0; i < glyph_count; ++i) {
            const auto& g = glyphs[i];
            if (g.e) {
                float dy = cy - g.h * 0.5f;
                Color bc1 = Color::rgba(0.84f, 0.92f, 1.0f, blur_alpha * 0.28f);
                Color bc2 = Color::rgba(0.76f, 0.88f, 1.0f, blur_alpha * 0.16f);
                for (int k = 0; k < 4; ++k) {
                    batch.draw_tex(g.e->tex, x + bx_offs[k], dy + by_offs[k], g.w, g.h, bc1);
                    batch.draw_tex(g.e->tex, x + dx_offs[k], dy + dy_offs[k], g.w, g.h, bc2);
                }
            }
            x += g.w + tracking_px;
        }
        batch.set_blend_additive(false);
    }

    // 2. Subtle drop shadow + crisp silver-white foreground glyphs
    float x = start_x;
    for (size_t i = 0; i < glyph_count; ++i) {
        const auto& g = glyphs[i];
        if (g.e) {
            float dy = cy - g.h * 0.5f;
            batch.draw_tex(g.e->tex, x + 2.0f, dy + 2.5f, g.w, g.h,
                           Color::rgba(0.0f, 0.0f, 0.0f, color.a * 0.42f));
            batch.draw_tex(g.e->tex, x, dy, g.w, g.h, color);
        }
        x += g.w + tracking_px;
    }

    // 3. Delicate left-to-right specular sheen sweep across letters
    if (sheen_alpha > 0.004f && sheen_pos >= -0.25f && sheen_pos <= 1.25f) {
        batch.set_blend_additive(true);
        x = start_x;
        for (size_t i = 0; i < glyph_count; ++i) {
            const auto& g = glyphs[i];
            if (g.e) {
                float gx_norm = ((x + g.w * 0.5f) - start_x) / std::max(1.0f, total_w);
                float d = gx_norm - sheen_pos;
                float glint = std::exp(-(d * d) / (0.14f * 0.14f));
                if (glint > 0.02f) {
                    float dy = cy - g.h * 0.5f;
                    Color sc = Color::rgba(0.95f, 0.98f, 1.0f, sheen_alpha * glint);
                    batch.draw_tex(g.e->tex, x, dy, g.w, g.h, sc);
                }
            }
            x += g.w + tracking_px;
        }
        batch.set_blend_additive(false);
    }
    return total_w;
}

}  // namespace ps3xmb
