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
