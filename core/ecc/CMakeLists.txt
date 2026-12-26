# ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
# SPDX-License-Identifier: GPL-2.0-only
# Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

# Define GNU standard installation directories
include(GNUInstallDirs)

# Generate git-version.h at build time.
include(${CMAKE_CURRENT_SOURCE_DIR}/git-version.cmake)

# Check for a sufficient compiler and set build options
include(ConfigureCompiler)
include(CheckFunctionExists)

set(CMAKE_CXX_STANDARD 23)

# Off where there is no Qt desktop frontend.
option(BUILD_DESKTOP_FRONTEND "Build Qt, eccqt, ecc_lib and the ecc executable" ON)
if(ANDROID OR IOS)
    set(BUILD_DESKTOP_FRONTEND OFF CACHE BOOL
        "Build Qt, eccqt, ecc_lib and the ecc executable" FORCE)
endif()

# Tells sources built into ecc_emu whether Qt is available.
if(BUILD_DESKTOP_FRONTEND)
    add_compile_definitions(ECC_DESKTOP_FRONTEND)
endif()

if(UNIX AND NOT APPLE AND NOT ANDROID)
    add_compile_definitions(DATADIR="${CMAKE_INSTALL_FULL_DATADIR}/ecc")
    # Optionally enable X11 for window management
    find_package(X11)
    if(X11_FOUND)
        add_compile_definitions(HAVE_X11)
    endif()
    find_package(Wayland)
    if(WAYLAND_FOUND)
        add_compile_definitions(HAVE_WAYLAND)
    endif()
endif()

if (BUILD_DESKTOP_FRONTEND)
    # Qt
    # finds Qt libraries and setups custom commands for MOC and UIC
    # Must be done here because generated MOC and UIC targets cant
    # be found otherwise
    include(${CMAKE_SOURCE_DIR}/3rdparty/qt6.cmake)
endif()

# subdirectories
add_subdirectory(Emu)

if (BUILD_DESKTOP_FRONTEND)
    add_subdirectory(eccqt)
endif()

gen_git_version(${CMAKE_CURRENT_SOURCE_DIR})

if (BUILD_DESKTOP_FRONTEND)
    # Build ecc_lib
    add_library(ecc_lib STATIC)

    if(WIN32)
        target_compile_definitions(ecc_lib PRIVATE UNICODE _UNICODE)
    endif()

    set_target_properties(ecc_lib
        PROPERTIES
            AUTOMOC ON
            AUTOUIC ON)

    target_link_libraries(ecc_lib
        PUBLIC
            3rdparty::stblib
            3rdparty::libevdev
            ecc_emu
        PRIVATE
            ecc_ui
            3rdparty::discordRPC
            3rdparty::qt6
            3rdparty::hidapi
            3rdparty::libusb
            3rdparty::wolfssl
            3rdparty::libcurl
            3rdparty::zlib
            3rdparty::opencv
            3rdparty::fusion)

    if(CMAKE_SYSTEM_NAME STREQUAL "Linux")
        #on some Linux distros shm_unlink and similar functions are in librt only
        target_link_libraries(ecc_lib PRIVATE rt)
    elseif(NOT WIN32 AND NOT CMAKE_CXX_FLAGS MATCHES "LIBICONV_PLUG")
        #it seems like glibc includes the iconv functions we use but other libc
        #implementations like the one on OSX don't seem implement them
        target_link_libraries(ecc_lib PRIVATE iconv)
    endif()

    # Unix display manager
    if(X11_FOUND)
        target_link_libraries(ecc_lib PRIVATE X11::X11 xkbcommon-x11)
    elseif(USE_VULKAN AND UNIX AND NOT WAYLAND_FOUND AND NOT APPLE AND NOT ANDROID)
        # Wayland has been checked in 3rdparty/CMakeLists.txt already.
        message(FATAL_ERROR "ECC requires either X11 or Wayland (or both) for Vulkan.")
    endif()

    if(WIN32)
        target_link_libraries(ecc_lib PRIVATE ws2_32 Iphlpapi Winmm Psapi gdi32 setupapi)
    else()
        target_link_libraries(ecc_lib PRIVATE ${CMAKE_DL_LIBS})
    endif()

    if(USE_PRECOMPILED_HEADERS)
        target_precompile_headers(ecc_lib PRIVATE stdafx.h)
    endif()

    # Build ecc executable
    add_executable(ecc WIN32 MACOSX_BUNDLE)
    if(WIN32)
        target_sources(ecc PRIVATE ecc.rc)
        target_compile_definitions(ecc PRIVATE UNICODE _UNICODE)
    elseif(APPLE)
        target_sources(ecc PRIVATE ecc.icns update_helper.sh)
        set_source_files_properties(update_helper.sh PROPERTIES MACOSX_PACKAGE_LOCATION Resources)
        set_target_properties(ecc
            PROPERTIES
                MACOSX_BUNDLE_INFO_PLIST "${CMAKE_CURRENT_SOURCE_DIR}/ecc.plist.in")
    endif()

    target_sources(ecc
        PRIVATE
            main.cpp
    )

    target_link_libraries(ecc
        PRIVATE
            ecc_lib
    )

    if(USE_PRECOMPILED_HEADERS)
        target_precompile_headers(ecc PRIVATE stdafx.h)
    endif()

    # Copy icons to executable directory
    if(APPLE)
        qt_finalize_target(ecc)
        add_custom_command(TARGET ecc POST_BUILD
            COMMAND ${CMAKE_COMMAND} -E copy ${CMAKE_CURRENT_SOURCE_DIR}/ecc.icns $<TARGET_FILE_DIR:ecc>/../Resources/ecc.icns
            COMMAND ${CMAKE_COMMAND} -E copy_directory ${CMAKE_SOURCE_DIR}/bin/Icons $<TARGET_FILE_DIR:ecc>/../Resources/Icons
            COMMAND ${CMAKE_COMMAND} -E copy_directory ${CMAKE_SOURCE_DIR}/bin/GuiConfigs $<TARGET_FILE_DIR:ecc>/../Resources/GuiConfigs
            COMMAND "${MACDEPLOYQT_EXECUTABLE}" "${PROJECT_BINARY_DIR}/bin/ecc.app" "$<$<CONFIG:Debug,RelWithDebInfo>:-no-strip>")
    elseif(UNIX)
        add_custom_command(TARGET ecc POST_BUILD
            COMMAND ${CMAKE_COMMAND} -E copy_directory ${CMAKE_SOURCE_DIR}/bin/Icons $<TARGET_FILE_DIR:ecc>/Icons
            COMMAND ${CMAKE_COMMAND} -E copy_directory ${CMAKE_SOURCE_DIR}/bin/GuiConfigs $<TARGET_FILE_DIR:ecc>/GuiConfigs)
    elseif(WIN32)
        add_custom_command(TARGET ecc POST_BUILD
            COMMAND ${CMAKE_COMMAND} -E copy_directory ${CMAKE_SOURCE_DIR}/bin/Icons $<TARGET_FILE_DIR:ecc>/Icons
            COMMAND ${CMAKE_COMMAND} -E copy_directory ${CMAKE_SOURCE_DIR}/bin/GuiConfigs $<TARGET_FILE_DIR:ecc>/GuiConfigs
            COMMAND ${CMAKE_COMMAND} -E copy_directory ${CMAKE_SOURCE_DIR}/bin/test $<TARGET_FILE_DIR:ecc>/test
            COMMAND "${WINDEPLOYQT_EXECUTABLE}" --no-compiler-runtime --no-opengl-sw --no-patchqt
                --no-system-d3d-compiler --no-system-dxc-compiler --no-quick-import
                --plugindir "$<IF:$<CXX_COMPILER_ID:MSVC>,$<TARGET_FILE_DIR:ecc>/plugins,$<TARGET_FILE_DIR:ecc>/share/qt6/plugins>"
                --translationdir "$<IF:$<CXX_COMPILER_ID:MSVC>,$<TARGET_FILE_DIR:ecc>/translations,$<TARGET_FILE_DIR:ecc>/share/qt6/translations>"
                --verbose 0 "$<TARGET_FILE:ecc>")
    endif()

    # Unix installation
    if(UNIX AND NOT APPLE)
        # Install the binary
        install(TARGETS ecc RUNTIME DESTINATION ${CMAKE_INSTALL_BINDIR})
        # Install the application icon and menu item
        install(FILES ecc.svg
            DESTINATION ${CMAKE_INSTALL_DATAROOTDIR}/icons/hicolor/scalable/apps)
        install(FILES ecc.png
            DESTINATION ${CMAKE_INSTALL_DATAROOTDIR}/icons/hicolor/48x48/apps)
        install(FILES ecc.desktop
            DESTINATION ${CMAKE_INSTALL_DATAROOTDIR}/applications)
        install(FILES ecc.metainfo.xml
            DESTINATION ${CMAKE_INSTALL_DATAROOTDIR}/metainfo)
        # Install other files
        install(DIRECTORY ../bin/Icons
            DESTINATION ${CMAKE_INSTALL_DATADIR}/ecc)
        install(DIRECTORY ../bin/GuiConfigs
            DESTINATION ${CMAKE_INSTALL_DATADIR}/ecc)
        install(DIRECTORY ../bin/test
            DESTINATION ${CMAKE_INSTALL_DATADIR}/ecc)
    endif()
endif()

# Unit tests
if(BUILD_ECC_TESTS)
    find_package(GTest REQUIRED)

    message(STATUS "Building unit tests...")

    add_executable(ecc_test)

    target_sources(ecc_test
        PRIVATE
            tests/test.cpp
            tests/test_address_range.cpp
            tests/test_bit_set.cpp
            tests/test_cctype.cpp
            tests/test_dmux_pamf.cpp
            tests/test_fmt.cpp
            tests/test_iso_open.cpp
            tests/test_iso_extent.cpp
            tests/test_pair.cpp
            tests/test_pad_config.cpp
            tests/test_rsx_cfg.cpp
            tests/test_rsx_fp_asm.cpp
            tests/test_rsx_mm_queue.cpp
            tests/test_simple_array.cpp
            tests/test_spu_analyser.cpp
            tests/test_sys_fs.cpp
            tests/test_tuple.cpp
            tests/test_types_util.cpp
            tests/test_vk_memory_budget.cpp
    )

    target_link_libraries(ecc_test
        PRIVATE
            ecc_lib
            ecc_emu
            GTest::gtest
            GTest::gmock
    )

    target_include_directories(ecc_test
        PUBLIC
            ${CMAKE_CURRENT_SOURCE_DIR}
            ${CMAKE_CURRENT_SOURCE_DIR}/..
    )

    include(GoogleTest)
    gtest_discover_tests(ecc_test)

    if(RUN_ECC_TESTS)
        add_custom_target(run_tests
            ALL
            COMMAND ${CMAKE_CTEST_COMMAND} -j -VV --output-on-failure
            DEPENDS ecc_test
     )
    endif()
endif()

# Udev rules, per platform
if (BUNDLE_UDEV_RULES)
    if(CMAKE_SYSTEM_NAME MATCHES "Linux")
        install(FILES ../config/udev/udev.rules
            DESTINATION ${CMAKE_INSTALL_LIBDIR}/udev/rules.d/ RENAME 99-ecc.rules)
    elseif(CMAKE_SYSTEM_NAME MATCHES "FreeBSD")
        install(FILES ../config/udev/devd.conf
            DESTINATION ${CMAKE_INSTALL_SYSCONFDIR}/devd/ RENAME ecc.conf)
    endif()
endif()
