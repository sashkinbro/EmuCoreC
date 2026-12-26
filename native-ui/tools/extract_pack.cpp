// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "emucorec/extract/pack_extractor.h"

#include <cstdio>
#include <filesystem>

int main(int argc, char** argv) {
    if (argc < 3) {
        std::fprintf(stderr, "Usage: %s <ps3_root_or_dev_flash> <out_dir>\n", argv[0]);
        return 2;
    }
    auto res = emucorec::extract::extract_pack(
        std::filesystem::path(argv[1]),
        std::filesystem::path(argv[2]),
        [](int pct, const char* stage) {
            std::printf("[%3d%%] %s\n", pct, stage);
        });
    for (const auto& w : res.warnings) {
        std::fprintf(stderr, "WARN: %s\n", w.c_str());
    }
    if (!res.ok) {
        std::fprintf(stderr, "ERROR: %s\n", res.error.c_str());
        return 1;
    }
    std::printf("OK: extracted %zu files\n", res.files);
    return 0;
}
