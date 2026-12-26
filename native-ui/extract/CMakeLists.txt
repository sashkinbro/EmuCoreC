# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

cmake_minimum_required(VERSION 3.22)
project(emucorec_extract LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(ZLIB REQUIRED)

add_library(emucorec_extract STATIC
    src/rco_reader.cpp
    src/gim_decoder.cpp
    src/audio_decoder.cpp
    src/pack_extractor.cpp
)
target_include_directories(emucorec_extract PUBLIC include)
target_link_libraries(emucorec_extract PUBLIC ZLIB::ZLIB)

if(NOT ANDROID)
    add_executable(ps3_extract_pack ../tools/extract_pack.cpp)
    target_link_libraries(ps3_extract_pack PRIVATE emucorec_extract)
endif()
