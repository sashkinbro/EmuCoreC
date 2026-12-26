// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "internal.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace emucorec::extract {

bool decode_vag_channel(
    const std::vector<uint8_t>& data,
    uint32_t& out_rate,
    std::vector<int16_t>& out_samples,
    std::string& err) {
    out_samples.clear();
    if (data.size() < 0x30 || std::memcmp(data.data(), "VAGp", 4) != 0) {
        err = "Not a VAGp stream";
        return false;
    }
    uint32_t data_sz = read_be32(data.data() + 12);
    out_rate = read_be32(data.data() + 16);
    if (out_rate == 0) out_rate = 48000;

    size_t pos = 0x30;
    size_t end = (data_sz > 0) ? std::min(data.size(), size_t(0x30) + data_sz) : data.size();
    static constexpr double kF0[5] = {0.0, 60.0 / 64.0, 115.0 / 64.0, 98.0 / 64.0, 122.0 / 64.0};
    static constexpr double kF1[5] = {0.0, 0.0, -52.0 / 64.0, -55.0 / 64.0, -60.0 / 64.0};
    double s1 = 0.0, s2 = 0.0;

    while (pos + 16 <= end) {
        uint8_t pred_shift = data[pos];
        uint8_t flags = data[pos + 1];
        if (flags == 7) break;
        int shift = pred_shift & 0x0F;
        if (shift > 12) shift = 9;
        int pred = (pred_shift >> 4) & 0x0F;
        if (pred >= 5) pred = 0;
        double f0 = kF0[pred], f1 = kF1[pred];
        for (int i = 2; i < 16; ++i) {
            uint8_t b = data[pos + i];
            int nibs[2] = {b & 0x0F, (b >> 4) & 0x0F};
            for (int n : nibs) {
                if (n >= 8) n -= 16;
                double raw = (static_cast<double>(n) * 4096.0) / static_cast<double>(1 << shift);
                double val = raw + s1 * f0 + s2 * f1;
                s2 = s1;
                s1 = val;
                long iv = std::lround(val);
                if (iv > 32767) iv = 32767;
                if (iv < -32768) iv = -32768;
                out_samples.push_back(static_cast<int16_t>(iv));
            }
        }
        pos += 16;
    }
    return true;
}

static void put_le16(std::vector<uint8_t>& v, uint16_t x) {
    v.push_back(static_cast<uint8_t>(x & 0xFF));
    v.push_back(static_cast<uint8_t>((x >> 8) & 0xFF));
}
static void put_le32(std::vector<uint8_t>& v, uint32_t x) {
    v.push_back(static_cast<uint8_t>(x & 0xFF));
    v.push_back(static_cast<uint8_t>((x >> 8) & 0xFF));
    v.push_back(static_cast<uint8_t>((x >> 16) & 0xFF));
    v.push_back(static_cast<uint8_t>((x >> 24) & 0xFF));
}

bool write_wav_pcm16(
    const std::string& path,
    uint32_t sample_rate,
    const std::vector<std::vector<int16_t>>& channels,
    std::string& err) {
    if (channels.empty()) {
        err = "WAV has no channels";
        return false;
    }
    size_t nch = channels.size();
    size_t nframes = channels[0].size();
    for (size_t c = 1; c < nch; ++c) nframes = std::min(nframes, channels[c].size());
    uint32_t data_bytes = static_cast<uint32_t>(nframes * nch * 2);

    std::vector<uint8_t> wav;
    wav.reserve(44 + data_bytes);
    wav.insert(wav.end(), {'R', 'I', 'F', 'F'});
    put_le32(wav, 36 + data_bytes);
    wav.insert(wav.end(), {'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
    put_le32(wav, 16);
    put_le16(wav, 1);  // PCM
    put_le16(wav, static_cast<uint16_t>(nch));
    put_le32(wav, sample_rate);
    put_le32(wav, sample_rate * static_cast<uint32_t>(nch * 2));
    put_le16(wav, static_cast<uint16_t>(nch * 2));
    put_le16(wav, 16);
    wav.insert(wav.end(), {'d', 'a', 't', 'a'});
    put_le32(wav, data_bytes);
    for (size_t i = 0; i < nframes; ++i) {
        for (size_t c = 0; c < nch; ++c) {
            put_le16(wav, static_cast<uint16_t>(channels[c][i]));
        }
    }
    if (!write_file_bytes(path, wav.data(), wav.size())) {
        err = "Failed to write WAV: " + path;
        return false;
    }
    return true;
}

}  // namespace emucorec::extract
