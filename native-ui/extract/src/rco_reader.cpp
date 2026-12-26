// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "internal.h"

#include <zlib.h>

#include <cstring>
#include <fstream>
#include <unordered_map>

namespace emucorec::extract {

bool read_file_bytes(const std::string& path, std::vector<uint8_t>& out) {
    std::ifstream f(path, std::ios::binary | std::ios::ate);
    if (!f) return false;
    auto sz = f.tellg();
    if (sz < 0) return false;
    out.resize(static_cast<size_t>(sz));
    f.seekg(0, std::ios::beg);
    if (sz > 0 && !f.read(reinterpret_cast<char*>(out.data()), sz)) {
        out.clear();
        return false;
    }
    return true;
}

bool write_file_bytes(const std::string& path, const uint8_t* data, size_t size) {
    std::ofstream f(path, std::ios::binary | std::ios::trunc);
    if (!f) return false;
    if (size > 0 && !f.write(reinterpret_cast<const char*>(data), static_cast<std::streamsize>(size))) {
        return false;
    }
    return true;
}

bool zlib_inflate(const uint8_t* src, size_t src_len, std::vector<uint8_t>& dst, size_t expected_len) {
    if (src_len == 0) {
        dst.clear();
        return true;
    }
    z_stream zs{};
    if (inflateInit(&zs) != Z_OK) return false;
    zs.next_in = const_cast<Bytef*>(src);
    zs.avail_in = static_cast<uInt>(src_len);

    dst.clear();
    if (expected_len > 0 && expected_len <= 64u * 1024u * 1024u) {
        dst.resize(expected_len);
        zs.next_out = dst.data();
        zs.avail_out = static_cast<uInt>(dst.size());
        int ret = inflate(&zs, Z_FINISH);
        inflateEnd(&zs);
        if (ret == Z_STREAM_END) {
            dst.resize(zs.total_out);
            return true;
        }
        return false;
    }

    uint8_t chunk[32768];
    int ret = Z_OK;
    while (ret == Z_OK) {
        zs.next_out = chunk;
        zs.avail_out = sizeof(chunk);
        ret = inflate(&zs, Z_NO_FLUSH);
        if (ret != Z_OK && ret != Z_STREAM_END) {
            inflateEnd(&zs);
            dst.clear();
            return false;
        }
        size_t have = sizeof(chunk) - zs.avail_out;
        if (dst.size() + have > 64u * 1024u * 1024u) {
            inflateEnd(&zs);
            dst.clear();
            return false;
        }
        dst.insert(dst.end(), chunk, chunk + have);
    }
    inflateEnd(&zs);
    return ret == Z_STREAM_END;
}

std::string sanitize_name(const std::string& raw, const std::string& fallback) {
    std::string out;
    out.reserve(raw.size());
    for (unsigned char c : raw) {
        if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
            (c >= '0' && c <= '9') || c == '_' || c == '-') {
            out.push_back(static_cast<char>(c));
        } else {
            out.push_back('_');
        }
    }
    if (out.empty()) return fallback;
    return out;
}

static std::string read_cstr(const uint8_t* buf, size_t len, uint32_t off) {
    if (off >= len) return {};
    size_t end = off;
    while (end < len && buf[end] != 0) ++end;
    return std::string(reinterpret_cast<const char*>(buf + off), end - off);
}

bool RcoDocument::extract_image(const RcoImage& im, std::vector<uint8_t>& out, std::string& err) const {
    if (static_cast<uint64_t>(img_data_base) + im.offset + im.size > raw.size()) {
        err = "image out of bounds: " + im.name;
        return false;
    }
    const uint8_t* ptr = raw.data() + img_data_base + im.offset;
    if ((im.compression & 0xFFu) == 1u) {
        if (!zlib_inflate(ptr, im.size, out, im.uncomp_size)) {
            if (!zlib_inflate(ptr, im.size, out, 0)) {
                err = "image zlib failed: " + im.name;
                return false;
            }
        }
        return true;
    }
    out.assign(ptr, ptr + im.size);
    return true;
}

bool RcoDocument::extract_sound_channel(const RcoSound& snd, size_t ch, std::vector<uint8_t>& out) const {
    if (ch >= snd.ch_offsets.size() || ch >= snd.ch_sizes.size()) return false;
    uint64_t start = static_cast<uint64_t>(snd_data_base) + snd.ch_offsets[ch];
    if (start + snd.ch_sizes[ch] > raw.size()) return false;
    out.assign(raw.data() + start, raw.data() + start + snd.ch_sizes[ch]);
    return true;
}

bool parse_ps3_rco(const std::vector<uint8_t>& data, RcoDocument& out, std::string& err) {
    out = {};
    if (data.size() < 0xA4) {
        err = "RCO too small";
        return false;
    }
    if (std::memcmp(data.data(), "FRP\0", 4) != 0) {
        err = "Not a PS3 FRP RCO";
        return false;
    }
    uint32_t hv[41];
    for (int i = 0; i < 41; ++i) hv[i] = read_be32(data.data() + i * 4);
    uint32_t flags = hv[3];

    out.raw = data;
    out.img_data_base = (hv[0x80 / 4] != 0xFFFFFFFFu) ? hv[0x80 / 4] : 0u;
    out.snd_data_base = (hv[0x88 / 4] != 0xFFFFFFFFu) ? hv[0x88 / 4] : 0u;

    std::vector<uint8_t> virt;
    virt.insert(virt.end(), data.begin(), data.begin() + 0xA4);
    if ((flags & 0xF0u) != 0u) {
        if (data.size() < 0xA4 + 12) {
            err = "RCO missing compressed header";
            return false;
        }
        uint32_t comp_len = read_be32(data.data() + 0xA4);
        uint32_t uncomp_len = read_be32(data.data() + 0xA4 + 4);
        if (0xA4 + 12ull + comp_len > data.size()) {
            err = "RCO compressed header truncated";
            return false;
        }
        std::vector<uint8_t> dec;
        if (!zlib_inflate(data.data() + 0xA4 + 12, comp_len, dec, uncomp_len)) {
            err = "RCO header inflate failed";
            return false;
        }
        virt.insert(virt.end(), dec.begin(), dec.end());
    } else {
        virt.insert(virt.end(), data.begin() + 0xA4, data.end());
    }

    uint32_t p_lbl = hv[0x40 / 4];
    uint32_t sz_lbl = hv[0x44 / 4];
    const uint8_t* lbl_ptr = nullptr;
    size_t lbl_sz = 0;
    if (p_lbl != 0xFFFFFFFFu && static_cast<uint64_t>(p_lbl) + sz_lbl <= virt.size()) {
        lbl_ptr = virt.data() + p_lbl;
        lbl_sz = sz_lbl;
    }

    // Images
    uint32_t p_img = hv[0x24 / 4];
    if (p_img != 0xFFFFFFFFu && static_cast<uint64_t>(p_img) + 0x28 <= virt.size()) {
        uint32_t first_child = read_be32(virt.data() + p_img + 12);
        uint32_t count = read_be32(virt.data() + p_img + 16);
        uint32_t cur = p_img + first_child;
        for (uint32_t i = 0; i < count; ++i) {
            if (static_cast<uint64_t>(cur) + 0x38 > virt.size()) break;
            uint32_t lbl_off = read_be32(virt.data() + cur + 4);
            uint32_t next_rel = read_be32(virt.data() + cur + 20);
            uint16_t fmt = read_be16(virt.data() + cur + 0x28);
            uint16_t comp = read_be16(virt.data() + cur + 0x2A);
            uint32_t size = read_be32(virt.data() + cur + 0x2C);
            uint32_t offset = read_be32(virt.data() + cur + 0x30);
            uint32_t uncomp_sz = 0;
            if ((comp & 0xFFu) != 0u && static_cast<uint64_t>(cur) + 0x3C <= virt.size()) {
                uncomp_sz = read_be32(virt.data() + cur + 0x38);
            }
            RcoImage im;
            im.name = (lbl_ptr && lbl_off != 0xFFFFFFFFu)
                ? read_cstr(lbl_ptr, lbl_sz, lbl_off)
                : ("img_" + std::to_string(i));
            im.fmt = fmt;
            im.compression = comp;
            im.size = size;
            im.offset = offset;
            im.uncomp_size = uncomp_sz;
            out.images.push_back(std::move(im));
            if (i + 1 == count) break;
            uint32_t step = (next_rel != 0u) ? next_rel : ((comp & 0xFFu) != 0u ? 0x3Cu : 0x38u);
            cur += step;
        }
    }

    // Sounds
    uint32_t p_snd = hv[0x1C / 4];
    if (p_snd != 0xFFFFFFFFu && static_cast<uint64_t>(p_snd) + 0x28 <= virt.size()) {
        uint32_t first_child = read_be32(virt.data() + p_snd + 12);
        uint32_t count = read_be32(virt.data() + p_snd + 16);
        uint32_t cur = p_snd + first_child;
        for (uint32_t i = 0; i < count; ++i) {
            if (static_cast<uint64_t>(cur) + 0x34 > virt.size()) break;
            uint32_t lbl_off = read_be32(virt.data() + cur + 4);
            uint32_t next_rel = read_be32(virt.data() + cur + 20);
            uint16_t fmt = read_be16(virt.data() + cur + 0x28);
            uint8_t ch_count = virt[cur + 0x2A];
            RcoSound snd;
            snd.name = (lbl_ptr && lbl_off != 0xFFFFFFFFu)
                ? read_cstr(lbl_ptr, lbl_sz, lbl_off)
                : ("snd_" + std::to_string(i));
            snd.fmt = fmt;
            snd.channels = ch_count;
            for (uint8_t c = 0; c < ch_count; ++c) {
                uint64_t coff_pos = static_cast<uint64_t>(cur) + 0x34 + c * 8;
                if (coff_pos + 8 > virt.size()) break;
                snd.ch_sizes.push_back(read_be32(virt.data() + coff_pos));
                snd.ch_offsets.push_back(read_be32(virt.data() + coff_pos + 4));
            }
            out.sounds.push_back(std::move(snd));
            if (i + 1 == count) break;
            uint32_t step = (next_rel != 0u) ? next_rel : static_cast<uint32_t>(0x34 + ch_count * 8);
            cur += step;
        }
    }

    return true;
}

bool parse_ps3_cxml_container(
    const std::vector<uint8_t>& input,
    std::vector<NamedBlob>& out,
    std::string& err) {
    out.clear();
    if (input.size() < 0x40) {
        err = "CXML container too small";
        return false;
    }
    std::vector<uint8_t> inflated;
    const uint8_t* d = input.data();
    size_t dlen = input.size();
    if (std::memcmp(d, "QRCC", 4) == 0) {
        uint32_t uncomp = read_be32(d + 4);
        if (!zlib_inflate(d + 8, dlen - 8, inflated, uncomp)) {
            err = "QRCC inflate failed";
            return false;
        }
        d = inflated.data();
        dlen = inflated.size();
    }
    if (dlen < 0x40 || (std::memcmp(d, "QRCF", 4) != 0 && std::memcmp(d, "P3TF", 4) != 0)) {
        err = "Not a QRCF/P3TF container";
        return false;
    }
    uint32_t tree_off = read_be32(d + 0x08);
    uint32_t tree_sz  = read_be32(d + 0x0C);
    uint32_t id_off   = read_be32(d + 0x10);
    uint32_t id_sz    = read_be32(d + 0x14);
    uint32_t file_off = read_be32(d + 0x30);
    uint32_t file_sz  = read_be32(d + 0x34);
    if (static_cast<uint64_t>(tree_off) + tree_sz > dlen ||
        static_cast<uint64_t>(id_off) + id_sz > dlen ||
        static_cast<uint64_t>(file_off) + file_sz > dlen) {
        err = "CXML table bounds invalid";
        return false;
    }

    size_t pos = 0;
    while (pos + 4 < id_sz) {
        uint32_t elem_off = read_be32(d + id_off + pos);
        pos += 4;
        size_t name_start = pos;
        while (pos < id_sz && d[id_off + pos] != 0) ++pos;
        if (pos >= id_sz) break;
        std::string name(reinterpret_cast<const char*>(d + id_off + name_start), pos - name_start);
        ++pos;

        if (static_cast<uint64_t>(elem_off) + 0x1C > tree_sz) continue;
        const uint8_t* elem = d + tree_off + elem_off;
        uint32_t attr_cnt = read_be32(elem + 4);
        uint32_t aoff = elem_off + 0x1C;
        bool has_file = false;
        uint32_t frel = 0, flen = 0;
        for (uint32_t i = 0; i < attr_cnt; ++i) {
            if (static_cast<uint64_t>(aoff) + 16 > tree_sz) break;
            const uint8_t* attr = d + tree_off + aoff;
            aoff += 16;
            uint32_t atype = read_be32(attr + 4);
            uint32_t aval  = read_be32(attr + 8);
            uint32_t asz   = read_be32(attr + 12);
            if ((atype == 5u || atype == 6u) && !has_file && asz > 0 &&
                static_cast<uint64_t>(aval) + asz <= file_sz) {
                has_file = true;
                frel = aval;
                flen = asz;
            }
        }
        if (!has_file) continue;
        const uint8_t* bp = d + file_off + frel;
        NamedBlob nb;
        nb.name = std::move(name);
        if (flen >= 2 && bp[0] == 0x78 && (bp[1] == 0xDA || bp[1] == 0x9C || bp[1] == 0x01)) {
            if (!zlib_inflate(bp, flen, nb.data, 0)) {
                nb.data.assign(bp, bp + flen);
            }
        } else {
            nb.data.assign(bp, bp + flen);
        }
        out.push_back(std::move(nb));
    }
    return true;
}

}  // namespace emucorec::extract
