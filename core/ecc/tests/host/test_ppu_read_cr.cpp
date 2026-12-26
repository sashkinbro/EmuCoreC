// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/Cell/PPUReadCr.h"

#include <vector>

const ppu_decoder<ppu_itype> g_ppu_itype;

// A block does not store the CR bits that this analysis calls dead. One wrong "dead" is a guest
// branch that goes the wrong way, so every doubt has to come out as a read.
namespace
{
	constexpr u32 base = 0x10000;
	constexpr u32 all_volatile = 0xfff000ff;

	constexpr u32 cr(u32 field) { return 0xfu << (field * 4); }

	constexpr u32 nop = 0x60000000;
	constexpr u32 blr = 0x4e800020;
	constexpr u32 bctr = 0x4e800420;
	constexpr u32 sc = 0x44000002;
	constexpr u32 mfcr = 0x7c000026;

	constexpr u32 cmpwi(u32 field) { return 0x2c000000 | field << 23; }
	constexpr u32 b(s32 offset) { return 0x48000000 | (offset & 0x03fffffc); }
	constexpr u32 bl(s32 offset) { return b(offset) | 1; }
	constexpr u32 beq(u32 field, s32 offset) { return 0x40000000 | 12 << 21 | (field * 4 + 2) << 16 | (offset & 0xfffc); }

	// Writes every volatile field
	const std::vector<u32> write_all{cmpwi(0), cmpwi(1), cmpwi(5), cmpwi(6), cmpwi(7)};

	std::vector<u32> join(std::vector<u32> a, const std::vector<u32>& b)
	{
		a.insert(a.end(), b.begin(), b.end());
		return a;
	}

	u32 read_cr(const std::vector<u32>& code)
	{
		return ppu_find_read_cr(base, [&](u32 pc) -> std::optional<u32>
		{
			const u32 index = (pc - base) / 4;
			return pc >= base && index < code.size() ? std::optional<u32>{code[index]} : std::nullopt;
		});
	}
}

TEST(PPUReadCr, ReturnReadsNothing)
{
	EXPECT_EQ(read_cr({blr}), 0u);
}

TEST(PPUReadCr, WriteBeforeReadIsDead)
{
	EXPECT_EQ(read_cr({cmpwi(7), beq(7, 8), blr, blr}), 0u);
}

TEST(PPUReadCr, ReadBeforeWriteIsLive)
{
	// Only the bit the branch tests, although the field is written later
	EXPECT_EQ(read_cr({beq(7, 8), cmpwi(7), blr}), 1u << 30);
}

TEST(PPUReadCr, BothSidesOfABranchCount)
{
	// Taken: reads CR6. Not taken: returns.
	EXPECT_EQ(read_cr({cmpwi(7), beq(7, 8), blr, beq(6, 4), blr}), 1u << 26);
	// The other way round
	EXPECT_EQ(read_cr({cmpwi(7), beq(7, 12), beq(6, 4), blr, blr}), 1u << 26);
}

TEST(PPUReadCr, WriteOnOnePathDoesNotHideTheOther)
{
	// beq cr0 over the cmpwi cr7, then both paths read cr7
	EXPECT_EQ(read_cr({cmpwi(0), beq(0, 8), cmpwi(7), beq(7, 4), blr}), 1u << 30);
}

TEST(PPUReadCr, FollowsJumpsAndStopsInLoops)
{
	EXPECT_EQ(read_cr({b(8), mfcr, cmpwi(7), blr}), 0u);
	// Endless loop: nothing in it reads CR, but the walk gives up rather than claim so
	EXPECT_EQ(read_cr({b(0)}), all_volatile);
}

TEST(PPUReadCr, UnknownCodeReadsEverythingPending)
{
	for (u32 op : {bctr, sc, mfcr, 0u})
	{
		EXPECT_EQ(read_cr({op}), all_volatile) << "instruction " << op;
		EXPECT_EQ(read_cr({cmpwi(7), op}), all_volatile & ~cr(7)) << "instruction " << op;
		EXPECT_EQ(read_cr(join(write_all, {op})), 0u) << "instruction " << op;
	}
}

TEST(PPUReadCr, EndOfKnownCodeIsLive)
{
	EXPECT_EQ(read_cr({}), all_volatile);
	EXPECT_EQ(read_cr({cmpwi(0), nop}), all_volatile & ~cr(0));
	EXPECT_EQ(read_cr({b(0x100000)}), all_volatile);
}

TEST(PPUReadCr, LimitIsLive)
{
	std::vector<u32> code(100, nop);
	code.push_back(blr);
	EXPECT_EQ(read_cr(code), all_volatile);
}

TEST(PPUReadCr, CodeAfterACallMayStillReadTheOldValue)
{
	EXPECT_EQ(read_cr({bl(0x1000), beq(7, 4), blr}), 1u << 30);
}

TEST(PPUReadCr, NonVolatileFieldsAreNotReported)
{
	EXPECT_EQ(read_cr({beq(2, 4), beq(3, 4), beq(4, 4), blr}), 0u);
}
