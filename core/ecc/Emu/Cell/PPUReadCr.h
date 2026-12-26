// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "PPUAnalyser.h"

#include <array>
#include <optional>

extern const ppu_decoder<ppu_itype> g_ppu_itype;

// Volatile CR bits (bit n = CR bit n) that the code at this address may read before writing them.
// Follows a few dozen instructions; anything it cannot see through counts as a read.
// fetch(pc) returns the instruction there, or nothing if it is not known guest code.
template <typename F>
u32 ppu_find_read_cr(u32 addr, F&& fetch)
{
	// CR0, CR1, CR5, CR6 and CR7. The others outlive calls, so hardly any path writes them.
	constexpr u32 volatile_cr = 0xfff000ff;
	constexpr u32 max_insts = 48;

	const auto field = [](u32 n) { return 0xfu << (n * 4); };

	struct path_t
	{
		u32 addr;
		u32 pending; // Neither read nor written yet
	};

	std::array<path_t, 8> paths{{{addr, volatile_cr}}};
	usz count = 1;
	u32 result = 0;

	for (u32 insts = 0; count;)
	{
		auto [pc, pending] = paths[--count];

		while (pending &= ~result)
		{
			const std::optional<u32> inst = ++insts > max_insts || pc % 4 ? std::nullopt : fetch(pc);

			if (!inst)
			{
				result |= pending;
				break;
			}

			const ppu_opcode_t op{*inst};

			u32 read = 0;
			u32 written = 0;
			u32 next = pc + 4;
			bool ends = false;

			const auto branch_to = [&](u32 target)
			{
				if (count == paths.size())
				{
					read = umax;
					return;
				}

				paths[count++] = {target, pending & ~read};
			};

			switch (g_ppu_itype.decode(op.opcode))
			{
			case ppu_itype::CMP:
			case ppu_itype::CMPL:
			case ppu_itype::CMPI:
			case ppu_itype::CMPLI:
			case ppu_itype::FCMPU:
			case ppu_itype::FCMPO:
			{
				written = field(op.crfd);
				break;
			}
			case ppu_itype::ADDIC:
			{
				written = op.main & 1 ? field(0) : 0;
				break;
			}
			case ppu_itype::ANDI:
			case ppu_itype::ANDIS:
			case ppu_itype::STWCX:
			case ppu_itype::STDCX:
			{
				written = field(0);
				break;
			}
			case ppu_itype::MCRF:
			{
				read = field(op.crfs);
				written = field(op.crfd);
				break;
			}
			case ppu_itype::CRNOR:
			case ppu_itype::CRANDC:
			case ppu_itype::CRXOR:
			case ppu_itype::CRNAND:
			case ppu_itype::CRAND:
			case ppu_itype::CREQV:
			case ppu_itype::CRORC:
			case ppu_itype::CROR:
			{
				read = 1u << op.crba | 1u << op.crbb;
				written = 1u << op.crbd;
				break;
			}
			case ppu_itype::MFOCRF:
			case ppu_itype::UNK:
			case ppu_itype::SC:
			case ppu_itype::TW:
			case ppu_itype::TWI:
			case ppu_itype::TD:
			case ppu_itype::TDI:
			{
				read = umax;
				break;
			}
			case ppu_itype::B:
			{
				// A call: arguments are not passed in CR
				if (!op.lk)
				{
					next = (op.aa ? 0 : pc) + s32{op.bt24};
				}

				break;
			}
			case ppu_itype::BC:
			{
				if ((op.bo & 0x10) == 0)
				{
					read = 1u << op.bi;
				}

				if (!op.lk)
				{
					const u32 target = (op.aa ? 0 : pc) + s32{op.bt14};

					if ((op.bo & 0x14) == 0x14)
					{
						next = target;
					}
					else
					{
						branch_to(target);
					}
				}

				break;
			}
			case ppu_itype::BCLR:
			{
				if ((op.bo & 0x10) == 0)
				{
					read = 1u << op.bi;
				}

				ends = !op.lk && (op.bo & 0x14) == 0x14;
				break;
			}
			case ppu_itype::BCCTR:
			{
				if ((op.bo & 0x10) == 0)
				{
					read = 1u << op.bi;
				}

				if (!op.lk)
				{
					// A jump table
					read = umax;
				}

				break;
			}
			default:
			{
				break;
			}
			}

			result |= pending & read;
			pending &= ~written;
			pc = next;

			if (ends)
			{
				break;
			}
		}
	}

	return result;
}
