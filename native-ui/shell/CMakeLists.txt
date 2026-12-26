# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

cmake_minimum_required(VERSION 3.22)
project(emucorec_ps3_shell LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_subdirectory(${CMAKE_CURRENT_SOURCE_DIR}/../extract ${CMAKE_CURRENT_BINARY_DIR}/extract)

add_library(emucorec_ps3_packjni SHARED
    src/main/cpp/pack_jni.cpp
)
target_link_libraries(emucorec_ps3_packjni PRIVATE emucorec_extract log)
target_link_options(emucorec_ps3_packjni PRIVATE "-Wl,-z,max-page-size=16384")

add_library(emucorec_ps3_shell SHARED
    src/main/cpp/ps3_gl.cpp
    src/main/cpp/ps3_wave_renderer.cpp
    src/main/cpp/ps3_text_renderer.cpp
    src/main/cpp/ps3_xmb_renderer.cpp
    src/main/cpp/ps3_xmb_jni.cpp
    src/main/cpp/third_party/at3_standalone/at3_decoder.cpp
    src/main/cpp/third_party/at3_standalone/at3_compat.cpp
    src/main/cpp/third_party/at3_standalone/atrac.cpp
    src/main/cpp/third_party/at3_standalone/atrac3.cpp
    src/main/cpp/third_party/at3_standalone/atrac3plus.cpp
    src/main/cpp/third_party/at3_standalone/atrac3plusdec.cpp
    src/main/cpp/third_party/at3_standalone/atrac3plusdsp.cpp
    src/main/cpp/third_party/at3_standalone/get_bits.cpp
    src/main/cpp/third_party/at3_standalone/fft.cpp
)
target_include_directories(emucorec_ps3_shell PRIVATE
    src/main/cpp
    src/main/cpp/third_party/at3_standalone
)
target_compile_options(emucorec_ps3_shell PRIVATE -Wno-unused-parameter -Wno-sign-compare)
target_link_libraries(emucorec_ps3_shell PRIVATE GLESv3 EGL android log z)
target_link_options(emucorec_ps3_shell PRIVATE "-Wl,-z,max-page-size=16384")
