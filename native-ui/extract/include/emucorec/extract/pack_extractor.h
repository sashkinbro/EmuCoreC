// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#pragma once

#include <filesystem>
#include <functional>
#include <string>
#include <vector>

namespace emucorec::extract {

// Bump whenever extractor output (layout, decoded assets, metadata) changes.
inline constexpr int kExtractorRevision = 1;

struct Result {
    bool ok = false;
    std::string error;
    std::vector<std::string> warnings;
    std::size_t files = 0;
};

using ProgressFn = std::function<void(int percent, const char* stage)>;

// Fast check for required PS3 firmware files under <ps3_root>/config/dev_flash.
bool firmware_present(const std::filesystem::path& ps3_root);

// Extracts the PS3 Native-UI resource pack from <ps3_root>/config/dev_flash
// (or <ps3_root> directly if it already contains vsh/resource) into out_dir.
// Never throws and never touches the RPCS3 emulation core.
Result extract_pack(
    const std::filesystem::path& ps3_root,
    const std::filesystem::path& out_dir,
    const ProgressFn& progress = {});

}  // namespace emucorec::extract
