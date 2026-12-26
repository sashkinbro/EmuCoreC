// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/RSX/Program/FragmentProgramMemo.h"

#include <array>

using program_hash_util::ucode_snapshot;

namespace
{
	// Instruction, instruction with a constant, the constant, last instruction
	std::array<u32, 16> s_program()
	{
		std::array<u32, 16> result{};

		for (u32 i = 0; i < 16; i++)
		{
			result[i] = 0x1010101 * (i + 1);
		}

		return result;
	}

	ucode_snapshot snapshot(const std::array<u32, 16>& program)
	{
		ucode_snapshot result;
		result.assign(program.data(), sizeof(program), [](u32 slot) { return slot == 2; });
		return result;
	}
}

TEST(FragmentProgramMemo, APatchedConstantIsTheSameProgram)
{
	auto program = s_program();
	const auto memo = snapshot(program);
	EXPECT_TRUE(memo.matches(program.data()));

	for (u32 i = 8; i < 12; i++)
	{
		program[i] = ~program[i];
	}

	EXPECT_TRUE(memo.matches(program.data()));
}

TEST(FragmentProgramMemo, AnyOtherBitIsAnotherProgram)
{
	const auto program = s_program();
	const auto memo = snapshot(program);

	for (u32 bit = 0; bit < 16 * 32; bit++)
	{
		if (bit / 128 == 2)
		{
			continue;
		}

		auto changed = program;
		changed[bit / 32] ^= 1u << (bit % 32);
		EXPECT_FALSE(memo.matches(changed.data())) << bit;
	}
}

TEST(FragmentProgramMemo, NothingMatchesAnEmptySnapshot)
{
	const auto program = s_program();
	EXPECT_FALSE(ucode_snapshot{}.matches(program.data()));
}
