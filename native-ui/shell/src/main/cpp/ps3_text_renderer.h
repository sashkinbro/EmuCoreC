// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#pragma once

#include "ps3_gl.h"
#include <cstdint>
#include <string>
#include <unordered_map>
#include <vector>

namespace ps3xmb {

// Implemented in ps3_xmb_jni.cpp; calls Android StaticLayout via Ps3FontFallback.kt
// so Arabic/Persian (RTL), Hindi (Devanagari), and CJK shape cleanly.
bool rasterize_shaped_line_host(
    const std::string& text,
    int font_px,
    bool bold,
    int max_width_px,
    int& out_w,
    int& out_h,
    std::vector<uint8_t>& out_rgba);

class TextRenderer {
public:
    bool init(const std::string& resource_root);
    void shutdown();

    void clear_shaped_cache();

    // Draws single-line UTF-8 text with authentic PS3 soft drop shadow.
    // align: 0 = left, 1 = center, 2 = right
    float draw_text(
        QuadBatch& batch,
        const std::string& text,
        float x,
        float y,
        float size_px,
        const Color& color,
        bool bold = false,
        int align = 0,
        float max_width = 0.0f,
        bool shadow = true);

    float measure_width(const std::string& text, float size_px, bool bold = false);

    // Renders a wide-tracked boot/gameboot wordmark with authentic PS3 mtrl_blur outer bloom halo
    // and delicate horizontal specular light sheen sweep across the glyphs. Returns total width.
    float draw_tracked_wordmark(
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
        float sheen_alpha);

private:
    struct ShapedEntry {
        Texture tex;
        int w = 0;
        int h = 0;
        uint64_t last_use = 0;
    };

    const ShapedEntry* get_shaped(const std::string& text, int px, bool bold, int max_w);
    void evict_if_needed();

    // Always route through shaped cache (fast, razor-sharp, supports all 18 scripts + RTL + CJK!)
    // Optional TTF path kept for future direct atlas optimization.
    std::string font_regular_path_;
    std::string font_bold_path_;
    std::string key_buf_;
    std::unordered_map<std::string, ShapedEntry> shaped_cache_;
    uint64_t frame_tick_ = 0;
};

}  // namespace ps3xmb
