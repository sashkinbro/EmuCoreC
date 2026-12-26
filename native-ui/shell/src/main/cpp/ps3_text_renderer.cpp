// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "ps3_text_renderer.h"

#include <algorithm>
#include <cmath>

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
    std::string key = std::to_string(tier_px) + (bold ? "B" : "R") + "_" + std::to_string(qmw) + "_" + text;
    auto it = shaped_cache_.find(key);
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
    entry.tex = upload_rgba_texture(w, h, rgba.data(), true, false);
    entry.w = w;
    entry.h = h;
    entry.last_use = ++frame_tick_;
    auto res = shaped_cache_.emplace(std::move(key), entry);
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

}  // namespace ps3xmb
