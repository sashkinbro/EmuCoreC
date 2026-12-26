# ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
# SPDX-License-Identifier: GPL-2.0-only
# Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

# Keep our ARM64 GHC changes to LLVM reproducible on fresh submodule checkouts.
# source_file is the file the patch changes, marker a regex that matches once it is applied.
function(emucorec_apply_llvm_patch llvm_root patch_file source_file marker)
    file(READ "${llvm_root}/${source_file}" patched_source)
    if(patched_source MATCHES "${marker}")
        return()
    endif()

    get_filename_component(patch_name "${patch_file}" NAME)
    find_program(EMUCOREC_PATCH_GIT NAMES git REQUIRED)
    execute_process(
        COMMAND "${EMUCOREC_PATCH_GIT}" apply --check --ignore-whitespace --whitespace=nowarn "${patch_file}"
        WORKING_DIRECTORY "${llvm_root}"
        RESULT_VARIABLE patch_check
        ERROR_VARIABLE patch_error
    )
    if(NOT patch_check EQUAL 0)
        message(FATAL_ERROR "Cannot apply ${patch_name} to this LLVM revision: ${patch_error}")
    endif()
    execute_process(
        COMMAND "${EMUCOREC_PATCH_GIT}" apply --ignore-whitespace --whitespace=nowarn "${patch_file}"
        WORKING_DIRECTORY "${llvm_root}"
        RESULT_VARIABLE patch_result
        ERROR_VARIABLE patch_error
    )
    if(NOT patch_result EQUAL 0)
        message(FATAL_ERROR "Failed to apply ${patch_name}: ${patch_error}")
    endif()
    message(STATUS "LLVM: applied ${patch_name}")
endfunction()
