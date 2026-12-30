# Unit tests of logic that needs neither a guest nor a GPU. Unlike ecc_test they do not link the
# emulator, so they build and run on the PC in seconds: see run.ps1.
cmake_minimum_required(VERSION 3.22)
project(ecc_host_test CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(ECC_CORE ${CMAKE_CURRENT_SOURCE_DIR}/../../..)
set(GTEST_DIR ${ECC_CORE}/3rdparty/llvm/llvm/third-party/unittest)

add_library(host_gtest STATIC
    ${GTEST_DIR}/googletest/src/gtest-all.cc
    ${GTEST_DIR}/googletest/src/gtest_main.cc)
target_include_directories(host_gtest
    PUBLIC ${GTEST_DIR}/googletest/include
    PRIVATE ${GTEST_DIR}/googletest)
target_compile_definitions(host_gtest PUBLIC GTEST_NO_LLVM_SUPPORT=1 GTEST_HAS_RTTI=1)

add_executable(ecc_host_test
    support.cpp
    test_arm_core_masks.cpp
    test_draw_env.cpp
    test_driver_rules.cpp
    test_flush_request.cpp
    test_fragment_program_memo.cpp
    test_framebuffer_layout_state.cpp
    test_guest_writes.cpp
    test_ppu_read_cr.cpp
    test_present_pacer.cpp
    test_rsx_display_queue.cpp
    test_rsx_flip_event.cpp
    test_rsx_report_queue.cpp
    test_mobile_memory_budget.cpp
    test_ppu_compile_budget.cpp
    test_shader_byteswap.cpp
    test_spu_idle_poll.cpp
    test_spu_keep_step.cpp
    test_spu_line_commit.cpp
    test_spu_object_links.cpp
    test_submit_serial.cpp
    test_tiled_texture.cpp)
target_include_directories(ecc_host_test PRIVATE ${ECC_CORE}/ecc ${ECC_CORE})
target_link_libraries(ecc_host_test PRIVATE host_gtest)

if(MSVC)
    target_compile_options(ecc_host_test PRIVATE /Zc:preprocessor /Zc:__cplusplus /permissive- /bigobj /utf-8)
    target_compile_definitions(ecc_host_test PRIVATE NOMINMAX _CRT_SECURE_NO_WARNINGS)
endif()

# Code generation tests need an LLVM for this PC, built once by build_llvm.ps1
set(ECC_HOST_LLVM ${ECC_CORE}/../app/build/host-llvm/lib/cmake/llvm)

if(EXISTS ${ECC_HOST_LLVM}/LLVMConfig.cmake)
    set(CMAKE_MSVC_RUNTIME_LIBRARY MultiThreaded)
    set_target_properties(host_gtest ecc_host_test PROPERTIES MSVC_RUNTIME_LIBRARY MultiThreaded)
    find_package(LLVM REQUIRED CONFIG PATHS ${ECC_HOST_LLVM} NO_DEFAULT_PATH)

    target_sources(ecc_host_test PRIVATE test_vector_passes.cpp ${ECC_CORE}/ecc/Emu/CPU/CPUVectorPasses.cpp)
    target_include_directories(ecc_host_test SYSTEM PRIVATE ${LLVM_INCLUDE_DIRS})
    llvm_map_components_to_libnames(ECC_LLVM_LIBS AArch64 AsmParser Passes)
    target_link_libraries(ecc_host_test PRIVATE ${ECC_LLVM_LIBS})
else()
    message(WARNING "No ${ECC_HOST_LLVM}: the code generation tests are left out. Run build_llvm.ps1 for them.")
endif()

enable_testing()
add_test(NAME ecc_host_test COMMAND ecc_host_test)
