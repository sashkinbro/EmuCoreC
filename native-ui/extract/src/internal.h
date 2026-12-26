// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace emucorec::extract {

struct RcoImage {
    std::string name;
    uint16_t fmt = 0;          // 0 = PNG, 5 = GIM
    uint16_t compression = 0;  // low byte: 1 = zlib
    uint32_t offset = 0;
    uint32_t size = 0;
    uint32_t uncomp_size = 0;
};

struct RcoSound {
    std::string name;
    uint16_t fmt = 0;
    uint8_t channels = 0;
    std::vector<uint32_t> ch_sizes;
    std::vector<uint32_t> ch_offsets;
};

struct RcoDocument {
    std::vector<uint8_t> raw;
    uint32_t img_data_base = 0;
    uint32_t snd_data_base = 0;
    std::vector<RcoImage> images;
    std::vector<RcoSound> sounds;

    bool extract_image(const RcoImage& im, std::vector<uint8_t>& out, std::string& err) const;
    bool extract_sound_channel(const RcoSound& snd, size_t ch, std::vector<uint8_t>& out) const;
};

bool parse_ps3_rco(const std::vector<uint8_t>& data, RcoDocument& out, std::string& err);

struct NamedBlob {
    std::string name;
    std::vector<uint8_t> data;
};

// Parses PS3 QRCC (zlib-wrapped) / QRCF and P3TF big-endian CXML containers.
bool parse_ps3_cxml_container(
    const std::vector<uint8_t>& data,
    std::vector<NamedBlob>& out,
    std::string& err);

struct RgbaImage {
    int width = 0;
    int height = 0;
    std::vector<uint8_t> rgba;  // width * height * 4
};

// Decodes PS3 big-endian linear GIM (RGBA8888, DXT1, DXT3, DXT5).
bool decode_gim(const std::vector<uint8_t>& data, RgbaImage& out, std::string& err);

// Decodes DDS (uncompressed RGBA/RGB/BGR/BGRA, DXT1, DXT3, DXT5) used in lines.qrc & icontex.qrc.
bool decode_dds(const std::vector<uint8_t>& data, RgbaImage& out, std::string& err);

// Decodes uncompressed TGA (24/32 bpp) used in lines.qrc (Noise.tga, freslut.tga).
bool decode_tga(const std::vector<uint8_t>& data, RgbaImage& out, std::string& err);

// Minimal PNG encoder using zlib (no external libpng dependency).
bool write_png_rgba(const std::string& path, const RgbaImage& img, std::string& err);

// Decodes PS3 VAGp ADPCM channel stream.
bool decode_vag_channel(
    const std::vector<uint8_t>& data,
    uint32_t& out_rate,
    std::vector<int16_t>& out_samples,
    std::string& err);

// Writes interleaved 16-bit PCM WAV.
bool write_wav_pcm16(
    const std::string& path,
    uint32_t sample_rate,
    const std::vector<std::vector<int16_t>>& channels,
    std::string& err);

// Compact self-contained helper: reads file into vector.
bool read_file_bytes(const std::string& path, std::vector<uint8_t>& out);
bool write_file_bytes(const std::string& path, const uint8_t* data, size_t size);
bool zlib_inflate(const uint8_t* src, size_t src_len, std::vector<uint8_t>& dst, size_t expected_len = 0);
std::string sanitize_name(const std::string& raw, const std::string& fallback);

inline uint16_t read_be16(const uint8_t* p) {
    return (uint16_t(p[0]) << 8) | uint16_t(p[1]);
}
inline uint32_t read_be32(const uint8_t* p) {
    return (uint32_t(p[0]) << 24) | (uint32_t(p[1]) << 16) | (uint32_t(p[2]) << 8) | uint32_t(p[3]);
}
inline uint16_t read_le16(const uint8_t* p) {
    return uint16_t(p[0]) | (uint16_t(p[1]) << 8);
}
inline uint32_t read_le32(const uint8_t* p) {
    return uint32_t(p[0]) | (uint32_t(p[1]) << 8) | (uint32_t(p[2]) << 16) | (uint32_t(p[3]) << 24);
}

}  // namespace emucorec::extract
