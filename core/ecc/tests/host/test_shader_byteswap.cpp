// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>

#include <cctype>
#include <cstdint>
#include <string>

namespace
{
	const std::string s_swap =
		#include "Emu/RSX/Program/GLSLSnippets/ByteSwap.glsl"
		;

	const std::string s_users[] =
	{
		#include "Emu/RSX/Program/GLSLSnippets/ShuffleBytes.glsl"
		,
		#include "Emu/RSX/Program/GLSLSnippets/GPUDeswizzle.glsl"
		,
		#include "Emu/RSX/Program/GLSLSnippets/CopyBufferToColorImage.glsl"
		,
		#include "Emu/RSX/Program/GLSLSnippets/CopyBufferToGenericImage.glsl"
		,
		#include "Emu/RSX/Program/GLSLSnippets/CopyD24x8ToBuffer.glsl"
	};

	std::string squeeze(std::string text)
	{
		std::erase_if(text, [](unsigned char c) { return std::isspace(c); });
		return text;
	}
}

// The same expressions as in the shader; SameTextAsTheShader holds the two together
#define bswap_u16_u32(bits) (((bits) << 16u) | ((bits) >> 16u))
#define bswap_u16(bits)     ((((bits) & 0x00FF00FFu) << 8u) | (((bits) >> 8u) & 0x00FF00FFu))
#define bswap_u32(bits)     bswap_u16_u32(bswap_u16(bits))
#define BODY_TEXT2(...) #__VA_ARGS__
#define BODY_TEXT(...) BODY_TEXT2(__VA_ARGS__)

TEST(ShaderByteSwap, SwapsBytes)
{
	for (const std::uint32_t v : {0x11223344u, 0xFF000000u, 0x000000FFu, 0x00FF0000u, 0x0000FF00u, 0x80017FFEu, 0u, ~0u})
	{
		const std::uint32_t b0 = v & 0xFF, b1 = (v >> 8) & 0xFF, b2 = (v >> 16) & 0xFF, b3 = v >> 24;
		EXPECT_EQ(bswap_u16(v), b1 | (b0 << 8) | (b3 << 16) | (b2 << 24));
		EXPECT_EQ(bswap_u32(v), b3 | (b2 << 8) | (b1 << 16) | (b0 << 24));
		EXPECT_EQ(bswap_u16_u32(v), b2 | (b3 << 8) | (b0 << 16) | (b1 << 24));
	}
}

TEST(ShaderByteSwap, SameTextAsTheShader)
{
	const std::string shader = squeeze(s_swap);
	EXPECT_NE(shader.find(squeeze("#define bswap_u16_u32(bits)" BODY_TEXT(bswap_u16_u32(bits)) "#")), std::string::npos);
	EXPECT_NE(shader.find(squeeze("#define bswap_u16(bits)" BODY_TEXT(bswap_u16(bits)) "#")), std::string::npos);
	EXPECT_NE(shader.find("#definebswap_u32(bits)bswap_u16_u32(bswap_u16(bits))"), std::string::npos);
}

// A copy of its own in one of these brings back the form the Adreno 750 cannot link
TEST(ShaderByteSwap, NoShaderHasItsOwn)
{
	for (const std::string& source : s_users)
	{
		EXPECT_NE(source.find(s_swap), std::string::npos);

		std::string rest = source;
		rest.erase(rest.find(s_swap), s_swap.size());
		EXPECT_EQ(rest.find("#define bswap"), std::string::npos);
		EXPECT_EQ(rest.find("0xFF000000"), std::string::npos) << rest;
	}
}
