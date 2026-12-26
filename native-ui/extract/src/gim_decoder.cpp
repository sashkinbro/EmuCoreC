// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "internal.h"

#include <zlib.h>

#include <algorithm>
#include <cstring>

namespace emucorec::extract {

static void rgb565(uint16_t c, uint8_t& r, uint8_t& g, uint8_t& b) {
    uint8_t rv = (c >> 11) & 0x1F;
    uint8_t gv = (c >> 5) & 0x3F;
    uint8_t bv = c & 0x1F;
    r = static_cast<uint8_t>((rv << 3) | (rv >> 2));
    g = static_cast<uint8_t>((gv << 2) | (gv >> 4));
    b = static_cast<uint8_t>((bv << 3) | (bv >> 2));
}

static void decode_dxt_colors(uint16_t c0, uint16_t c1, uint32_t idx, bool is_dxt1, uint8_t px[16][4]) {
    uint8_t pal[4][4];
    rgb565(c0, pal[0][0], pal[0][1], pal[0][2]);
    pal[0][3] = 255;
    rgb565(c1, pal[1][0], pal[1][1], pal[1][2]);
    pal[1][3] = 255;
    if (c0 > c1 || !is_dxt1) {
        pal[2][0] = static_cast<uint8_t>((2 * pal[0][0] + pal[1][0]) / 3);
        pal[2][1] = static_cast<uint8_t>((2 * pal[0][1] + pal[1][1]) / 3);
        pal[2][2] = static_cast<uint8_t>((2 * pal[0][2] + pal[1][2]) / 3);
        pal[2][3] = 255;
        pal[3][0] = static_cast<uint8_t>((pal[0][0] + 2 * pal[1][0]) / 3);
        pal[3][1] = static_cast<uint8_t>((pal[0][1] + 2 * pal[1][1]) / 3);
        pal[3][2] = static_cast<uint8_t>((pal[0][2] + 2 * pal[1][2]) / 3);
        pal[3][3] = 255;
    } else {
        pal[2][0] = static_cast<uint8_t>((pal[0][0] + pal[1][0]) / 2);
        pal[2][1] = static_cast<uint8_t>((pal[0][1] + pal[1][1]) / 2);
        pal[2][2] = static_cast<uint8_t>((pal[0][2] + pal[1][2]) / 2);
        pal[2][3] = 255;
        pal[3][0] = pal[3][1] = pal[3][2] = pal[3][3] = 0;
    }
    for (int i = 0; i < 16; ++i) {
        uint32_t k = (idx >> (i * 2)) & 3u;
        std::memcpy(px[i], pal[k], 4);
    }
}

static void decode_dxt1_buf(const uint8_t* src, size_t src_len, int w, int h, std::vector<uint8_t>& out) {
    out.assign(static_cast<size_t>(w) * h * 4, 0);
    int bw = (w + 3) / 4, bh = (h + 3) / 4;
    size_t pos = 0;
    uint8_t px[16][4];
    for (int by = 0; by < bh; ++by) {
        for (int bx = 0; bx < bw; ++bx) {
            if (pos + 8 > src_len) return;
            uint16_t c0 = read_le16(src + pos);
            uint16_t c1 = read_le16(src + pos + 2);
            uint32_t idx = read_le32(src + pos + 4);
            pos += 8;
            decode_dxt_colors(c0, c1, idx, true, px);
            for (int py = 0; py < 4 && by * 4 + py < h; ++py) {
                for (int pxx = 0; pxx < 4 && bx * 4 + pxx < w; ++pxx) {
                    size_t di = (static_cast<size_t>(by * 4 + py) * w + (bx * 4 + pxx)) * 4;
                    std::memcpy(out.data() + di, px[py * 4 + pxx], 4);
                }
            }
        }
    }
}

static void decode_dxt3_buf(const uint8_t* src, size_t src_len, int w, int h, std::vector<uint8_t>& out) {
    out.assign(static_cast<size_t>(w) * h * 4, 0);
    int bw = (w + 3) / 4, bh = (h + 3) / 4;
    size_t pos = 0;
    uint8_t px[16][4];
    for (int by = 0; by < bh; ++by) {
        for (int bx = 0; bx < bw; ++bx) {
            if (pos + 16 > src_len) return;
            uint64_t abits = 0;
            for (int i = 0; i < 8; ++i) abits |= uint64_t(src[pos + i]) << (i * 8);
            uint16_t c0 = read_le16(src + pos + 8);
            uint16_t c1 = read_le16(src + pos + 10);
            uint32_t idx = read_le32(src + pos + 12);
            pos += 16;
            decode_dxt_colors(c0, c1, idx, false, px);
            for (int py = 0; py < 4 && by * 4 + py < h; ++py) {
                for (int pxx = 0; pxx < 4 && bx * 4 + pxx < w; ++pxx) {
                    int pi = py * 4 + pxx;
                    uint8_t a4 = static_cast<uint8_t>((abits >> (pi * 4)) & 0xFu);
                    px[pi][3] = static_cast<uint8_t>((a4 << 4) | a4);
                    size_t di = (static_cast<size_t>(by * 4 + py) * w + (bx * 4 + pxx)) * 4;
                    std::memcpy(out.data() + di, px[pi], 4);
                }
            }
        }
    }
}

static void decode_dxt5_buf(const uint8_t* src, size_t src_len, int w, int h, std::vector<uint8_t>& out) {
    out.assign(static_cast<size_t>(w) * h * 4, 0);
    int bw = (w + 3) / 4, bh = (h + 3) / 4;
    size_t pos = 0;
    uint8_t px[16][4];
    for (int by = 0; by < bh; ++by) {
        for (int bx = 0; bx < bw; ++bx) {
            if (pos + 16 > src_len) return;
            uint8_t a0 = src[pos], a1 = src[pos + 1];
            uint64_t abits = 0;
            for (int i = 0; i < 6; ++i) abits |= uint64_t(src[pos + 2 + i]) << (i * 8);
            uint8_t apal[8];
            apal[0] = a0; apal[1] = a1;
            if (a0 > a1) {
                for (int i = 1; i <= 6; ++i) apal[i + 1] = static_cast<uint8_t>(((7 - i) * a0 + i * a1) / 7);
            } else {
                for (int i = 1; i <= 4; ++i) apal[i + 1] = static_cast<uint8_t>(((5 - i) * a0 + i * a1) / 5);
                apal[6] = 0; apal[7] = 255;
            }
            uint16_t c0 = read_le16(src + pos + 8);
            uint16_t c1 = read_le16(src + pos + 10);
            uint32_t idx = read_le32(src + pos + 12);
            pos += 16;
            decode_dxt_colors(c0, c1, idx, false, px);
            for (int py = 0; py < 4 && by * 4 + py < h; ++py) {
                for (int pxx = 0; pxx < 4 && bx * 4 + pxx < w; ++pxx) {
                    int pi = py * 4 + pxx;
                    px[pi][3] = apal[(abits >> (pi * 3)) & 7u];
                    size_t di = (static_cast<size_t>(by * 4 + py) * w + (bx * 4 + pxx)) * 4;
                    std::memcpy(out.data() + di, px[pi], 4);
                }
            }
        }
    }
}

bool decode_gim(const std::vector<uint8_t>& data, RgbaImage& out, std::string& err) {
    out = {};
    if (data.size() < 32) {
        err = "GIM too small";
        return false;
    }
    if (std::memcmp(data.data(), ".GIM", 4) != 0 && std::memcmp(data.data(), "MIG.", 4) != 0) {
        err = "Not a GIM image";
        return false;
    }
    size_t pos = 16;
    while (pos + 16 <= data.size()) {
        uint16_t bid_be = read_be16(data.data() + pos);
        bool be = (bid_be == 2 || bid_be == 3 || bid_be == 4 || bid_be == 5 || bid_be == 0xFF);
        uint16_t bid = be ? bid_be : read_le16(data.data() + pos);
        uint32_t bnext = be ? read_be32(data.data() + pos + 8) : read_le32(data.data() + pos + 8);
        uint32_t bdata = be ? read_be32(data.data() + pos + 12) : read_le32(data.data() + pos + 12);
        if (bid == 2 || bid == 3) {
            if (bdata == 0) break;
            pos += bdata;
            continue;
        }
        if (bid == 4) {
            size_t dh = pos + bdata;
            if (dh + 0x24 > data.size()) {
                err = "GIM image header truncated";
                return false;
            }
            uint16_t pfmt = be ? read_be16(data.data() + dh + 4) : read_le16(data.data() + dh + 4);
            uint16_t w    = be ? read_be16(data.data() + dh + 8) : read_le16(data.data() + dh + 8);
            uint16_t h    = be ? read_be16(data.data() + dh + 10) : read_le16(data.data() + dh + 10);
            uint16_t bpp  = be ? read_be16(data.data() + dh + 12) : read_le16(data.data() + dh + 12);
            uint16_t paln = be ? read_be16(data.data() + dh + 14) : read_le16(data.data() + dh + 14);
            uint32_t px_rel = be ? read_be32(data.data() + dh + 0x1C) : read_le32(data.data() + dh + 0x1C);
            if (w == 0 || h == 0 || w > 4096 || h > 4096) {
                err = "GIM invalid dimensions";
                return false;
            }
            size_t px_start = dh + px_rel;
            if (px_start >= data.size()) {
                err = "GIM pixel offset out of range";
                return false;
            }
            out.width = w;
            out.height = h;
            if (pfmt == 3) {
                size_t pitch = (static_cast<size_t>(w) * bpp + 7) / 8;
                if (paln > 0) pitch = ((pitch + paln - 1) / paln) * paln;
                out.rgba.assign(static_cast<size_t>(w) * h * 4, 0);
                for (int y = 0; y < h; ++y) {
                    size_t src_row = px_start + y * pitch;
                    if (src_row >= data.size()) break;
                    size_t copy_len = std::min(static_cast<size_t>(w) * 4, data.size() - src_row);
                    std::memcpy(out.rgba.data() + static_cast<size_t>(y) * w * 4, data.data() + src_row, copy_len);
                }
                return true;
            }
            size_t rem = data.size() - px_start;
            if (pfmt == 8) {
                decode_dxt1_buf(data.data() + px_start, rem, w, h, out.rgba);
                return true;
            }
            if (pfmt == 9) {
                decode_dxt3_buf(data.data() + px_start, rem, w, h, out.rgba);
                return true;
            }
            if (pfmt == 10) {
                decode_dxt5_buf(data.data() + px_start, rem, w, h, out.rgba);
                return true;
            }
            err = "Unsupported GIM pixel format: " + std::to_string(pfmt);
            return false;
        }
        if (bnext == 0) break;
        pos += bnext;
    }
    err = "GIM has no image block";
    return false;
}

bool decode_dds(const std::vector<uint8_t>& data, RgbaImage& out, std::string& err) {
    out = {};
    if (data.size() < 128 || std::memcmp(data.data(), "DDS ", 4) != 0) {
        err = "Not a DDS file";
        return false;
    }
    uint32_t h = read_le32(data.data() + 12);
    uint32_t w = read_le32(data.data() + 16);
    uint32_t pf_flags = read_le32(data.data() + 80);
    const char* fourcc = reinterpret_cast<const char*>(data.data() + 84);
    uint32_t bit_cnt = read_le32(data.data() + 88);
    uint32_t r_mask = read_le32(data.data() + 92);
    uint32_t g_mask = read_le32(data.data() + 96);
    uint32_t b_mask = read_le32(data.data() + 100);
    uint32_t a_mask = read_le32(data.data() + 104);
    if (w == 0 || h == 0 || w > 4096 || h > 4096) {
        err = "DDS invalid dimensions";
        return false;
    }
    out.width = static_cast<int>(w);
    out.height = static_cast<int>(h);
    const uint8_t* src = data.data() + 128;
    size_t rem = data.size() - 128;

    if (pf_flags & 0x4u) {  // DDPF_FOURCC
        if (std::memcmp(fourcc, "DXT1", 4) == 0) {
            decode_dxt1_buf(src, rem, out.width, out.height, out.rgba);
            return true;
        }
        if (std::memcmp(fourcc, "DXT3", 4) == 0) {
            decode_dxt3_buf(src, rem, out.width, out.height, out.rgba);
            return true;
        }
        if (std::memcmp(fourcc, "DXT5", 4) == 0) {
            decode_dxt5_buf(src, rem, out.width, out.height, out.rgba);
            return true;
        }
        err = "Unsupported DDS FourCC";
        return false;
    }

    auto shift_for = [](uint32_t m) -> int {
        if (!m) return 0;
        int s = 0;
        while (((m >> s) & 1u) == 0 && s < 32) ++s;
        return s;
    };
    int rs = shift_for(r_mask), gs = shift_for(g_mask), bs = shift_for(b_mask), as = shift_for(a_mask);
    int bpp = static_cast<int>(bit_cnt / 8);
    if (bpp != 3 && bpp != 4) {
        err = "Unsupported DDS bpp: " + std::to_string(bit_cnt);
        return false;
    }
    size_t total = static_cast<size_t>(w) * h;
    if (rem < total * bpp) {
        err = "DDS payload truncated";
        return false;
    }
    out.rgba.resize(total * 4);
    for (size_t i = 0; i < total; ++i) {
        uint32_t px = 0;
        for (int k = 0; k < bpp; ++k) px |= uint32_t(src[i * bpp + k]) << (k * 8);
        out.rgba[i * 4 + 0] = r_mask ? static_cast<uint8_t>((px & r_mask) >> rs) : 0;
        out.rgba[i * 4 + 1] = g_mask ? static_cast<uint8_t>((px & g_mask) >> gs) : 0;
        out.rgba[i * 4 + 2] = b_mask ? static_cast<uint8_t>((px & b_mask) >> bs) : 0;
        out.rgba[i * 4 + 3] = a_mask ? static_cast<uint8_t>((px & a_mask) >> as) : 255;
    }
    return true;
}

bool decode_tga(const std::vector<uint8_t>& data, RgbaImage& out, std::string& err) {
    out = {};
    if (data.size() < 18) {
        err = "TGA too small";
        return false;
    }
    uint8_t id_len = data[0];
    uint8_t img_type = data[2];
    uint16_t w = read_le16(data.data() + 12);
    uint16_t h = read_le16(data.data() + 14);
    uint8_t bpp = data[16];
    uint8_t desc = data[17];
    if (w == 0 || h == 0 || w > 4096 || h > 4096) {
        err = "TGA invalid dimensions";
        return false;
    }
    if (img_type != 2 && img_type != 3) {
        err = "Unsupported TGA type: " + std::to_string(img_type);
        return false;
    }
    int bytes_pp = bpp / 8;
    size_t src_off = 18 + id_len;
    if (src_off + static_cast<size_t>(w) * h * bytes_pp > data.size()) {
        err = "TGA payload truncated";
        return false;
    }
    bool top_origin = (desc & 0x20) != 0;
    out.width = w;
    out.height = h;
    out.rgba.resize(static_cast<size_t>(w) * h * 4);
    for (int y = 0; y < h; ++y) {
        int dy = top_origin ? y : (h - 1 - y);
        const uint8_t* row = data.data() + src_off + static_cast<size_t>(y) * w * bytes_pp;
        uint8_t* dst = out.rgba.data() + static_cast<size_t>(dy) * w * 4;
        for (int x = 0; x < w; ++x) {
            if (img_type == 3 && bytes_pp == 1) {
                uint8_t g = row[x];
                dst[x * 4 + 0] = g; dst[x * 4 + 1] = g; dst[x * 4 + 2] = g; dst[x * 4 + 3] = 255;
            } else if (bytes_pp == 3) {
                dst[x * 4 + 0] = row[x * 3 + 2];
                dst[x * 4 + 1] = row[x * 3 + 1];
                dst[x * 4 + 2] = row[x * 3 + 0];
                dst[x * 4 + 3] = 255;
            } else if (bytes_pp == 4) {
                dst[x * 4 + 0] = row[x * 4 + 2];
                dst[x * 4 + 1] = row[x * 4 + 1];
                dst[x * 4 + 2] = row[x * 4 + 0];
                dst[x * 4 + 3] = row[x * 4 + 3];
            } else {
                err = "Unsupported TGA bpp: " + std::to_string(bpp);
                return false;
            }
        }
    }
    return true;
}

static void append_be32(std::vector<uint8_t>& v, uint32_t x) {
    v.push_back(static_cast<uint8_t>(x >> 24));
    v.push_back(static_cast<uint8_t>(x >> 16));
    v.push_back(static_cast<uint8_t>(x >> 8));
    v.push_back(static_cast<uint8_t>(x));
}

static void append_png_chunk(std::vector<uint8_t>& out, const char type[4], const uint8_t* data, size_t len) {
    append_be32(out, static_cast<uint32_t>(len));
    size_t crc_start = out.size();
    out.insert(out.end(), type, type + 4);
    if (len > 0) out.insert(out.end(), data, data + len);
    uLong c = crc32(0L, Z_NULL, 0);
    c = crc32(c, out.data() + crc_start, static_cast<uInt>(out.size() - crc_start));
    append_be32(out, static_cast<uint32_t>(c));
}

bool write_png_rgba(const std::string& path, const RgbaImage& img, std::string& err) {
    if (img.width <= 0 || img.height <= 0 || img.rgba.size() != static_cast<size_t>(img.width) * img.height * 4) {
        err = "Invalid RGBA image for PNG";
        return false;
    }
    size_t stride = static_cast<size_t>(img.width) * 4;
    std::vector<uint8_t> raw(static_cast<size_t>(img.height) * (stride + 1));
    for (int y = 0; y < img.height; ++y) {
        raw[y * (stride + 1)] = 0;  // filter none
        std::memcpy(raw.data() + y * (stride + 1) + 1, img.rgba.data() + y * stride, stride);
    }
    uLongf zbound = compressBound(static_cast<uLong>(raw.size()));
    std::vector<uint8_t> zbuf(zbound);
    if (compress2(zbuf.data(), &zbound, raw.data(), static_cast<uLong>(raw.size()), Z_BEST_SPEED) != Z_OK) {
        err = "PNG zlib compress failed";
        return false;
    }
    zbuf.resize(zbound);

    std::vector<uint8_t> png;
    static const uint8_t sig[8] = {137, 80, 78, 71, 13, 10, 26, 10};
    png.insert(png.end(), sig, sig + 8);
    uint8_t ihdr[13] = {};
    ihdr[0] = static_cast<uint8_t>(img.width >> 24);
    ihdr[1] = static_cast<uint8_t>(img.width >> 16);
    ihdr[2] = static_cast<uint8_t>(img.width >> 8);
    ihdr[3] = static_cast<uint8_t>(img.width);
    ihdr[4] = static_cast<uint8_t>(img.height >> 24);
    ihdr[5] = static_cast<uint8_t>(img.height >> 16);
    ihdr[6] = static_cast<uint8_t>(img.height >> 8);
    ihdr[7] = static_cast<uint8_t>(img.height);
    ihdr[8] = 8;  // bit depth
    ihdr[9] = 6;  // RGBA
    append_png_chunk(png, "IHDR", ihdr, sizeof(ihdr));
    append_png_chunk(png, "IDAT", zbuf.data(), zbuf.size());
    append_png_chunk(png, "IEND", nullptr, 0);
    if (!write_file_bytes(path, png.data(), png.size())) {
        err = "Failed to write PNG: " + path;
        return false;
    }
    return true;
}

}  // namespace emucorec::extract
