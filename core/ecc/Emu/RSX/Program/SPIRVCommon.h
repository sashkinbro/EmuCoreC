// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

namespace glsl
{
	enum program_domain : unsigned char;
	enum glsl_rules : unsigned char;
}

namespace spirv
{
	bool compile_glsl_to_spv(std::vector<u32>& spv, std::string& shader, ::glsl::program_domain domain, ::glsl::glsl_rules rules);
	void embed_debug_info(std::vector<u32>& spv, std::string_view text);

#ifdef __ANDROID__
	// ECC: desktop GLSL from the OpenGL renderer, to SPIR-V under OpenGL rules, for SPIRV-Cross
	// to write back out as GLSL ES (Emu/RSX/GL/GLSLES.cpp). Does not log: the reason a shader
	// failed goes to `error`, for the caller to decide what it is worth.
	bool compile_glsl_to_spv_for_es(std::vector<u32>& spv, const std::string& shader, ::glsl::program_domain domain, std::string& error);
#endif

	void initialize_compiler_context();
	void finalize_compiler_context();
}
