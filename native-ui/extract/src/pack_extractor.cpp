// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "emucorec/extract/pack_extractor.h"
#include "internal.h"

#include <cstdio>
#include <filesystem>
#include <fstream>
#include <sstream>

namespace fs = std::filesystem;

namespace emucorec::extract {

namespace {

const char* kCoreRcos[] = {
    "system_plugin.rco",
    "xmb_plugin_normal.rco",
    "explore_plugin_full.rco",
    "explore_category_user.rco",
    "explore_category_sysconf.rco",
    "explore_category_photo.rco",
    "explore_category_music.rco",
    "explore_category_video.rco",
    "explore_category_game.rco",
    "explore_category_network.rco",
    "explore_category_psn.rco",
    "explore_category_friend.rco",
    "np_trophy_plugin.rco",
    "ps3_savedata_plugin.rco",
    "impose_plugin.rco",
    "game_ext_plugin.rco",
};

const char* kCoreFonts[] = {
    "SCE-PS3-RD-R-LATIN.TTF",
    "SCE-PS3-RD-B-LATIN.TTF",
    "SCE-PS3-RD-L-LATIN.TTF",
    "SCE-PS3-RD-I-LATIN.TTF",
    "SCE-PS3-RD-R-LATIN2.TTF",
    "SCE-PS3-RD-B-LATIN2.TTF",
    "SCE-PS3-SR-R-LATIN.TTF",
    "SCE-PS3-VR-R-LATIN.TTF",
};

fs::path resolve_dev_flash(const fs::path& root) {
    if (fs::is_regular_file(root / "vsh/resource/system_plugin.rco")) return root;
    if (fs::is_regular_file(root / "config/dev_flash/vsh/resource/system_plugin.rco")) {
        return root / "config/dev_flash";
    }
    if (fs::is_regular_file(root / "dev_flash/vsh/resource/system_plugin.rco")) {
        return root / "dev_flash";
    }
    return {};
}

std::string json_escape(const std::string& s) {
    std::string out;
    for (char c : s) {
        if (c == '\\') out += "\\\\";
        else if (c == '"') out += "\\\"";
        else if (c == '\n') out += "\\n";
        else if (c == '\r') out += "\\r";
        else out.push_back(c);
    }
    return out;
}

bool parse_mnu_to_json(const std::vector<uint8_t>& bytes, std::ostringstream& oss) {
    std::string text(reinterpret_cast<const char*>(bytes.data()), bytes.size());
    std::istringstream iss(text);
    std::string line;
    oss << "{";
    bool first = true;
    while (std::getline(iss, line)) {
        if (!line.empty() && line.back() == '\r') line.pop_back();
        if (line.empty() || line[0] == '#') continue;
        size_t c1 = line.find(':');
        if (c1 == std::string::npos) continue;
        size_t c2 = line.find(':', c1 + 1);
        if (c2 == std::string::npos) continue;
        std::string key = line.substr(0, c1);
        std::string typ = line.substr(c1 + 1, c2 - c1 - 1);
        std::string val = line.substr(c2 + 1);
        if (typ != "int" && typ != "float") continue;
        if (!first) oss << ",";
        first = false;
        oss << "\"" << json_escape(key) << "\":" << val;
    }
    oss << "}";
    return true;
}

}  // namespace

bool firmware_present(const fs::path& ps3_root) {
    fs::path df = resolve_dev_flash(ps3_root);
    if (df.empty()) return false;
    return fs::is_regular_file(df / "vsh/resource/system_plugin.rco") &&
           fs::is_regular_file(df / "vsh/resource/explore_plugin_full.rco") &&
           fs::is_regular_file(df / "vsh/resource/qgl/lines.qrc") &&
           fs::is_regular_file(df / "vsh/resource/qgl/icontex.qrc") &&
           fs::is_directory(df / "data/font");
}

Result extract_pack(const fs::path& ps3_root, const fs::path& out_dir, const ProgressFn& progress) {
    Result res;
    auto report = [&](int pct, const char* stage) {
        if (progress) progress(pct, stage);
    };

    try {
        fs::path df = resolve_dev_flash(ps3_root);
        if (df.empty()) {
            res.error = "PS3 dev_flash resources not found";
            return res;
        }
        const fs::path res_dir = df / "vsh/resource";
        const fs::path font_dir = df / "data/font";
        fs::create_directories(out_dir / "images/theme");
        fs::create_directories(out_dir / "images/icontex");
        fs::create_directories(out_dir / "audio");
        fs::create_directories(out_dir / "effects");
        fs::create_directories(out_dir / "fonts");

        std::string err;

        // 1. Default theme 01.p3t
        report(5, "theme");
        {
            std::vector<uint8_t> p3t_bytes;
            if (read_file_bytes((res_dir / "theme/01.p3t").string(), p3t_bytes)) {
                std::vector<NamedBlob> entries;
                if (parse_ps3_cxml_container(p3t_bytes, entries, err)) {
                    for (const auto& nb : entries) {
                        if (nb.data.size() >= 4 && std::memcmp(nb.data.data(), ".GIM", 4) == 0) {
                            RgbaImage img;
                            if (decode_gim(nb.data, img, err)) {
                                std::string fn = sanitize_name(nb.name, "icon") + ".png";
                                if (write_png_rgba((out_dir / "images/theme" / fn).string(), img, err)) {
                                    ++res.files;
                                }
                            }
                        }
                    }
                } else {
                    res.warnings.push_back("01.p3t: " + err);
                }
            }
        }

        // 2. icontex.qrc (70 normal-mapped XMB icons)
        report(18, "icons");
        {
            std::vector<uint8_t> qbytes;
            if (!read_file_bytes((res_dir / "qgl/icontex.qrc").string(), qbytes)) {
                res.error = "Missing qgl/icontex.qrc";
                return res;
            }
            std::vector<NamedBlob> entries;
            if (!parse_ps3_cxml_container(qbytes, entries, err)) {
                res.error = "icontex.qrc: " + err;
                return res;
            }
            for (const auto& nb : entries) {
                RgbaImage img;
                if (decode_dds(nb.data, img, err)) {
                    // Sony icontex.qrc DDS normal maps are stored bottom-up (OpenGL V origin).
                    // Flip rows vertically and invert normal Y (green channel) for top-down rendering.
                    const int w = img.width;
                    const int h = img.height;
                    const size_t row_bytes = static_cast<size_t>(w) * 4;
                    for (int y = 0; y < h / 2; ++y) {
                        uint8_t* top = img.rgba.data() + static_cast<size_t>(y) * row_bytes;
                        uint8_t* bot = img.rgba.data() + static_cast<size_t>(h - 1 - y) * row_bytes;
                        for (size_t x = 0; x < row_bytes; ++x) {
                            std::swap(top[x], bot[x]);
                        }
                    }
                    for (size_t i = 0; i < img.rgba.size(); i += 4) {
                        img.rgba[i + 1] = static_cast<uint8_t>(255 - img.rgba[i + 1]);
                    }
                    std::string fn = sanitize_name(nb.name, "icon") + ".png";
                    if (write_png_rgba((out_dir / "images/icontex" / fn).string(), img, err)) {
                        ++res.files;
                    }
                } else {
                    res.warnings.push_back("icontex/" + nb.name + ": " + err);
                }
            }
        }

        // 3. Core RCO images and sounds
        size_t num_rcos = sizeof(kCoreRcos) / sizeof(kCoreRcos[0]);
        for (size_t ri = 0; ri < num_rcos; ++ri) {
            int pct = 28 + static_cast<int>((ri * 48) / num_rcos);
            report(pct, "rco");
            fs::path rp = res_dir / kCoreRcos[ri];
            if (!fs::is_regular_file(rp)) continue;
            std::vector<uint8_t> rbytes;
            if (!read_file_bytes(rp.string(), rbytes)) continue;
            RcoDocument doc;
            if (!parse_ps3_rco(rbytes, doc, err)) {
                res.warnings.push_back(std::string(kCoreRcos[ri]) + ": " + err);
                continue;
            }
            std::string stem = rp.stem().string();
            fs::path img_dir = out_dir / "images" / stem;
            fs::create_directories(img_dir);
            for (size_t i = 0; i < doc.images.size(); ++i) {
                const auto& im = doc.images[i];
                if (im.fmt != 0 && im.fmt != 5) continue;
                std::vector<uint8_t> blob;
                if (!doc.extract_image(im, blob, err)) continue;
                std::string safe = sanitize_name(im.name, "img_" + std::to_string(i)) + ".png";
                if (blob.size() >= 4 && std::memcmp(blob.data(), ".GIM", 4) == 0) {
                    RgbaImage img;
                    if (decode_gim(blob, img, err)) {
                        if (write_png_rgba((img_dir / safe).string(), img, err)) ++res.files;
                    }
                } else if (blob.size() >= 4 && std::memcmp(blob.data(), "\x89PNG", 4) == 0) {
                    if (write_file_bytes((img_dir / safe).string(), blob.data(), blob.size())) ++res.files;
                }
            }
            for (const auto& snd : doc.sounds) {
                std::vector<std::vector<int16_t>> pcm_chs;
                uint32_t rate = 48000;
                for (size_t c = 0; c < snd.channels; ++c) {
                    std::vector<uint8_t> ch_bytes;
                    if (!doc.extract_sound_channel(snd, c, ch_bytes)) continue;
                    std::vector<int16_t> samples;
                    if (decode_vag_channel(ch_bytes, rate, samples, err)) {
                        pcm_chs.push_back(std::move(samples));
                    }
                }
                if (!pcm_chs.empty()) {
                    std::string safe = sanitize_name(snd.name, "snd") + ".wav";
                    if (write_wav_pcm16((out_dir / "audio" / safe).string(), rate, pcm_chs, err)) {
                        ++res.files;
                    }
                }
            }
        }

        // 4. lines.qrc wave parameters & monthly palettes
        report(78, "effects");
        {
            std::vector<uint8_t> lbytes;
            if (!read_file_bytes((res_dir / "qgl/lines.qrc").string(), lbytes)) {
                res.error = "Missing qgl/lines.qrc";
                return res;
            }
            std::vector<NamedBlob> entries;
            if (!parse_ps3_cxml_container(lbytes, entries, err)) {
                res.error = "lines.qrc: " + err;
                return res;
            }
            auto find_blob = [&](const std::string& name) -> const NamedBlob* {
                for (const auto& e : entries) {
                    if (e.name == name) return &e;
                }
                return nullptr;
            };
            std::ostringstream wp;
            wp << "{\n";
            if (auto* b = find_blob("BACKGROUND.mnu")) { wp << "\"background\":"; parse_mnu_to_json(b->data, wp); wp << ",\n"; }
            if (auto* b = find_blob("LINE1.mnu"))      { wp << "\"line1\":";      parse_mnu_to_json(b->data, wp); wp << ",\n"; }
            if (auto* b = find_blob("PARTICLES.mnu"))  { wp << "\"particles\":";  parse_mnu_to_json(b->data, wp); wp << ",\n"; }
            if (auto* b = find_blob("HDR.mnu"))        { wp << "\"hdr\":";        parse_mnu_to_json(b->data, wp); wp << ",\n"; }
            wp << "\"months\":{\n";
            for (int m = 1; m <= 12; ++m) {
                char num[4];
                std::snprintf(num, sizeof(num), "%02d", m);
                std::string dk = std::string("textures/month_bg/rgb/") + num + ".dds";
                std::string nk = std::string("textures/month_bg/night/") + num + ".dds";
                RgbaImage dim, nim;
                bool has_d = false, has_n = false;
                if (auto* b = find_blob(dk)) {
                    has_d = decode_dds(b->data, dim, err);
                    if (has_d && write_png_rgba((out_dir / "effects" / (std::string("month_day_") + num + ".png")).string(), dim, err)) ++res.files;
                }
                if (auto* b = find_blob(nk)) {
                    has_n = decode_dds(b->data, nim, err);
                    if (has_n && write_png_rgba((out_dir / "effects" / (std::string("month_night_") + num + ".png")).string(), nim, err)) ++res.files;
                }
                auto px_str = [](const RgbaImage& im, int y) {
                    size_t off = (static_cast<size_t>(y) * im.width + im.width / 2) * 4;
                    char buf[32];
                    std::snprintf(buf, sizeof(buf), "[%u,%u,%u]", im.rgba[off], im.rgba[off + 1], im.rgba[off + 2]);
                    return std::string(buf);
                };
                wp << "\"" << num << "\":{";
                if (has_d) {
                    wp << "\"day_top\":" << px_str(dim, 0)
                       << ",\"day_mid\":" << px_str(dim, dim.height / 2)
                       << ",\"day_bot\":" << px_str(dim, dim.height - 1);
                }
                if (has_d && has_n) wp << ",";
                if (has_n) {
                    wp << "\"night_top\":" << px_str(nim, 0)
                       << ",\"night_mid\":" << px_str(nim, nim.height / 2)
                       << ",\"night_bot\":" << px_str(nim, nim.height - 1);
                }
                wp << "}" << (m < 12 ? "," : "") << "\n";
            }
            wp << "}}\n";
            std::string wp_str = wp.str();
            if (write_file_bytes((out_dir / "effects/wave_params.json").string(),
                                 reinterpret_cast<const uint8_t*>(wp_str.data()), wp_str.size())) {
                ++res.files;
            }
            for (const char* tga : {"Noise.tga", "freslut.tga"}) {
                std::string key = std::string("textures/TGA/") + tga;
                if (auto* b = find_blob(key)) {
                    RgbaImage tim;
                    if (decode_tga(b->data, tim, err)) {
                        std::string out_name = (std::string(tga) == "Noise.tga") ? "noise.png" : "freslut.png";
                        if (write_png_rgba((out_dir / "effects" / out_name).string(), tim, err)) ++res.files;
                    }
                }
            }
            if (auto* b = find_blob("particles/proc_iridescent.tga")) {
                RgbaImage tim;
                if (decode_tga(b->data, tim, err)) {
                    if (write_png_rgba((out_dir / "effects/proc_iridescent.png").string(), tim, err)) ++res.files;
                } else {
                    res.warnings.push_back("proc_iridescent.tga: " + err);
                }
            }
            if (auto* b = find_blob("../icons.qrc")) { (void)b; }
            std::vector<uint8_t> ibytes;
            if (read_file_bytes((res_dir / "qgl/icons.qrc").string(), ibytes)) {
                std::vector<NamedBlob> ientries;
                if (parse_ps3_cxml_container(ibytes, ientries, err)) {
                    for (const auto& e : ientries) {
                        if (e.name == "ICONS.mnu") {
                            std::ostringstream ip;
                            parse_mnu_to_json(e.data, ip);
                            std::string is = ip.str();
                            if (write_file_bytes((out_dir / "effects/icons_params.json").string(),
                                                 reinterpret_cast<const uint8_t*>(is.data()), is.size())) {
                                ++res.files;
                            }
                        } else if (e.name == "widgets/other/texenv.dds") {
                            RgbaImage env_im;
                            if (decode_dds(e.data, env_im, err)) {
                                if (write_png_rgba((out_dir / "effects/texenv.png").string(), env_im, err)) ++res.files;
                            } else {
                                res.warnings.push_back("texenv.dds: " + err);
                            }
                        }
                    }
                }
            }
        }

        // 5. System fonts & coldboot audio
        report(92, "fonts");
        for (const char* fn : kCoreFonts) {
            fs::path src = font_dir / fn;
            if (fs::is_regular_file(src)) {
                std::error_code ec;
                fs::copy_file(src, out_dir / "fonts" / fn, fs::copy_options::overwrite_existing, ec);
                if (!ec) ++res.files;
            }
        }
        // Copy raw coldboot_stereo.ac3 for optional host playback (never bundled in APK).
        fs::path ac3_src = res_dir / "coldboot_stereo.ac3";
        if (fs::is_regular_file(ac3_src)) {
            std::error_code ec;
            fs::copy_file(ac3_src, out_dir / "audio/coldboot_stereo.ac3", fs::copy_options::overwrite_existing, ec);
            if (!ec) ++res.files;
        }

        // 6. Manifest
        std::ostringstream mf;
        mf << "{\"revision\":" << kExtractorRevision << ",\"files\":" << res.files << "}\n";
        std::string ms = mf.str();
        write_file_bytes((out_dir / "manifest.json").string(),
                         reinterpret_cast<const uint8_t*>(ms.data()), ms.size());

        report(100, "done");
        res.ok = true;
        return res;
    } catch (const std::exception& e) {
        res.error = e.what();
        return res;
    }
}

}  // namespace emucorec::extract
