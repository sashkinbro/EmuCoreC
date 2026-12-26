// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

class decrypt_binaries_t
{
    std::vector<u128> m_klics;
    std::vector<std::string> m_modules;
    usz m_index = 0;

public:
    decrypt_binaries_t(std::vector<std::string> modules) noexcept
        : m_modules(std::move(modules))
    {
    }

    usz decrypt(std::string_view klic_input = {});

    bool done() const
    {
        return m_index >= m_modules.size();
    }

    const std::string& operator[](usz index) const
    {
        return ::at32(m_modules, index);
    }
};
