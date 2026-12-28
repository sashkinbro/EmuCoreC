// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "util/atomic.hpp"

#include <cstring>

#ifdef ARCH_ARM64
#include <arm_neon.h>
#endif

// A PUTLLC that changes one 16-byte chunk of its 128-byte line, without stopping the PPU threads.
namespace spu_line
{
	// Stores the chunk of `desired` at `pos` if the whole line still equals `expected`. Once other threads can see
	// the store it stands: it must never be taken back. The PPU reads a job counter with a plain load, and a
	// counter that shows 0 for a moment and then 1 again makes one job of The Last of Us disappear, for good.
	//
	// On ARM64 the exclusive pair covers the chunk and, on the cores in use, the 64 bytes around it. A plain store
	// to the rest of the line in the few nanoseconds between the comparison and the store counts as a later one.
	inline bool commit_chunk(u8* line, const u8* expected, const u8* desired, usz pos)
	{
		u8* const chunk = line + pos * 16;

#ifdef ARCH_ARM64
		const uint8x16_t e0 = vld1q_u8(expected + 0x00), e1 = vld1q_u8(expected + 0x10), e2 = vld1q_u8(expected + 0x20), e3 = vld1q_u8(expected + 0x30);
		const uint8x16_t e4 = vld1q_u8(expected + 0x40), e5 = vld1q_u8(expected + 0x50), e6 = vld1q_u8(expected + 0x60), e7 = vld1q_u8(expected + 0x70);

		u64 want[2];
		std::memcpy(want, desired + pos * 16, sizeof(want));

		uint8x16_t t0, t1, t2, t3, t4, t5, t6, t7;
		u64 lo, hi;
		u32 failed;

		// Nothing but these reads may stand between the exclusive load and store, so the compiler gets no say
		__asm__ volatile(
			"1:\n"
			"ldaxp %x[lo], %x[hi], [%[chunk]]\n"
			"ldp %q[t0], %q[t1], [%[line]]\n"
			"ldp %q[t2], %q[t3], [%[line], #32]\n"
			"ldp %q[t4], %q[t5], [%[line], #64]\n"
			"ldp %q[t6], %q[t7], [%[line], #96]\n"
			"eor %[t0].16b, %[t0].16b, %[e0].16b\n"
			"eor %[t1].16b, %[t1].16b, %[e1].16b\n"
			"eor %[t2].16b, %[t2].16b, %[e2].16b\n"
			"eor %[t3].16b, %[t3].16b, %[e3].16b\n"
			"eor %[t4].16b, %[t4].16b, %[e4].16b\n"
			"eor %[t5].16b, %[t5].16b, %[e5].16b\n"
			"eor %[t6].16b, %[t6].16b, %[e6].16b\n"
			"eor %[t7].16b, %[t7].16b, %[e7].16b\n"
			"orr %[t0].16b, %[t0].16b, %[t1].16b\n"
			"orr %[t2].16b, %[t2].16b, %[t3].16b\n"
			"orr %[t4].16b, %[t4].16b, %[t5].16b\n"
			"orr %[t6].16b, %[t6].16b, %[t7].16b\n"
			"orr %[t0].16b, %[t0].16b, %[t2].16b\n"
			"orr %[t4].16b, %[t4].16b, %[t6].16b\n"
			"orr %[t0].16b, %[t0].16b, %[t4].16b\n"
			"umaxv %s[t0], %[t0].4s\n"
			"fmov %w[failed], %s[t0]\n"
			"cbnz %w[failed], 2f\n"
			"stlxp %w[failed], %x[want0], %x[want1], [%[chunk]]\n"
			"cbnz %w[failed], 1b\n"
			"b 3f\n"
			"2:\n"
			"clrex\n"
			"3:\n"
			: [t0] "=&w"(t0), [t1] "=&w"(t1), [t2] "=&w"(t2), [t3] "=&w"(t3), [t4] "=&w"(t4), [t5] "=&w"(t5), [t6] "=&w"(t6), [t7] "=&w"(t7),
			  [lo] "=&r"(lo), [hi] "=&r"(hi), [failed] "=&r"(failed)
			: [e0] "w"(e0), [e1] "w"(e1), [e2] "w"(e2), [e3] "w"(e3), [e4] "w"(e4), [e5] "w"(e5), [e6] "w"(e6), [e7] "w"(e7),
			  [chunk] "r"(chunk), [line] "r"(line), [want0] "r"(want[0]), [want1] "r"(want[1])
			: "memory");

		return !failed;
#else
		if (std::memcmp(line, expected, 128) != 0)
		{
			return false;
		}

		u128 old_value, new_value;
		std::memcpy(&old_value, expected + pos * 16, 16);
		std::memcpy(&new_value, desired + pos * 16, 16);
		return atomic_storage<u128>::compare_exchange(*reinterpret_cast<u128*>(chunk), old_value, new_value);
#endif
	}
}
