// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/RSX/VK/vkutils/chip_class.h"

using vk::driver_vendor;

namespace
{
	constexpr u32 version(u32 major, u32 minor, u32 patch)
	{
		return (major << 22) | (minor << 12) | patch;
	}
}

// Native half floats: a driver allowed by mistake refuses every pipeline and the game stays black, one left out
// by mistake pays about 32 operations for each value a pixel shader writes
TEST(DriverRules, NativeHalfFloats)
{
	EXPECT_TRUE(vk::has_working_native_fp16(driver_vendor::TURNIP, version(25, 99, 99)));

	EXPECT_TRUE(vk::has_working_native_fp16(driver_vendor::ADRENO, version(512, 676, 53)));
	EXPECT_FALSE(vk::has_working_native_fp16(driver_vendor::ADRENO, version(512, 676, 52)));

	EXPECT_TRUE(vk::has_working_native_fp16(driver_vendor::ARM_MALI, version(40, 0, 0)));
	EXPECT_FALSE(vk::has_working_native_fp16(driver_vendor::ARM_MALI, version(38, 1, 0)));

	EXPECT_FALSE(vk::has_working_native_fp16(driver_vendor::POWERVR, version(999, 0, 0)));
	EXPECT_FALSE(vk::has_working_native_fp16(driver_vendor::unknown, version(999, 0, 0)));
}

// Letting the interpreter through on ARM's driver ends the app with a crash inside the driver
TEST(DriverRules, ShaderInterpreter)
{
	EXPECT_FALSE(vk::can_compile_shader_interpreter(driver_vendor::ARM_MALI));
	EXPECT_TRUE(vk::can_compile_shader_interpreter(driver_vendor::ADRENO));
	EXPECT_TRUE(vk::can_compile_shader_interpreter(driver_vendor::TURNIP));
}

// Allowing it on ARM's driver loses the GPU a few minutes into Red Dead Redemption
TEST(DriverRules, ExtendedDynamicState)
{
	EXPECT_FALSE(vk::has_working_extended_dynamic_state(driver_vendor::ARM_MALI));
	EXPECT_TRUE(vk::has_working_extended_dynamic_state(driver_vendor::ADRENO));
	EXPECT_TRUE(vk::has_working_extended_dynamic_state(driver_vendor::TURNIP));
}

// Red Dead Redemption was black on Mali: its vertex shaders asked a buffer that nothing had filled
TEST(DriverRules, OcclusionResultsInTheVertexShader)
{
	for (const auto vendor : {driver_vendor::ARM_MALI, driver_vendor::PANVK, driver_vendor::ADRENO, driver_vendor::TURNIP,
		driver_vendor::POWERVR, driver_vendor::XCLIPSE, driver_vendor::MVK, driver_vendor::unknown})
	{
		EXPECT_FALSE(vk::can_emulate_conditional_rendering(vendor));
	}

	EXPECT_TRUE(vk::can_emulate_conditional_rendering(driver_vendor::NVIDIA));
	EXPECT_TRUE(vk::can_emulate_conditional_rendering(driver_vendor::RADV));
}
