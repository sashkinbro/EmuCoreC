// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/Cell/SPULineCommit.h"

#include <array>
#include <atomic>
#include <chrono>
#include <thread>
#include <vector>

namespace
{
	struct alignas(128) line_t
	{
		std::array<u8, 128> data{};

		u8* get() { return data.data(); }
		const u8* get() const { return data.data(); }
		bool operator==(const line_t&) const = default;
	};

	line_t numbered()
	{
		line_t line;

		for (usz i = 0; i < 128; i++)
		{
			line.data[i] = static_cast<u8>(i + 1);
		}

		return line;
	}
}

TEST(SpuLineCommit, StoresOnlyItsChunk)
{
	for (usz pos = 0; pos < 8; pos++)
	{
		const line_t before = numbered();
		line_t after = before, live = before;
		after.data[pos * 16 + 5] ^= 0x80;
		after.data[pos * 16 + 15] ^= 0x01;

		EXPECT_TRUE(spu_line::commit_chunk(live.get(), before.get(), after.get(), pos));
		EXPECT_EQ(live, after);
	}
}

TEST(SpuLineCommit, AnyChangedByteOfTheLineRefusesTheStore)
{
	for (usz pos = 0; pos < 8; pos++)
	{
		for (usz byte = 0; byte < 128; byte++)
		{
			const line_t before = numbered();
			line_t after = before, live = before;
			after.data[pos * 16] ^= 0xff;
			live.data[byte] ^= 0x10;
			const line_t changed = live;

			EXPECT_FALSE(spu_line::commit_chunk(live.get(), before.get(), after.get(), pos));
			EXPECT_EQ(live, changed);
		}
	}
}

// The job counter of The Last of Us. A PPU thread sets it and fills in the rest of the line with plain stores, SPUs
// count it down with PUTLLC, and the PPU thread goes on as soon as it reads 0. The commit used to be taken back when
// the rest of the line had changed meanwhile: the PPU thread had seen the 0 already, and both ended up waiting.
TEST(SpuLineCommit, AStoreThatWasSeenIsNeverTakenBack)
{
	constexpr u32 rounds = 20000;
	constexpr u32 jobs = 6;

	line_t line;
	auto& counter = *reinterpret_cast<std::atomic<u32>*>(line.get());
	auto& other_near = *reinterpret_cast<std::atomic<u32>*>(line.get() + 48);
	auto& other_far = *reinterpret_cast<std::atomic<u32>*>(line.get() + 112);

	std::atomic<u64> reservation{0};
	std::atomic<u64> done{0};
	std::atomic<bool> stop{false};
	std::vector<std::thread> spus;

	for (u32 i = 0; i < 3; i++)
	{
		spus.emplace_back([&]
		{
			while (!stop)
			{
				// GETLLAR
				line_t seen;
				const u64 time = reservation;

				if (time & 1)
				{
					continue;
				}

				for (usz word = 0; word < 128; word += 4)
				{
					const u32 value = reinterpret_cast<std::atomic<u32>*>(line.get() + word)->load();
					std::memcpy(seen.get() + word, &value, 4);
				}

				u32 left;
				std::memcpy(&left, seen.get(), 4);

				if (reservation != time || !left)
				{
					std::this_thread::yield();
					continue;
				}

				// PUTLLC
				line_t next = seen;
				left--;
				std::memcpy(next.get(), &left, 4);

				if (u64 expected = time; reservation.compare_exchange_strong(expected, time + 1))
				{
					const bool ok = spu_line::commit_chunk(line.get(), seen.get(), next.get(), 0);
					reservation = ok ? time + 2 : time;
					done += ok;
				}
			}
		});
	}

	u32 came_back = 0;
	bool stuck = false;

	for (u32 round = 0; round < rounds && !stuck; round++)
	{
		counter = jobs;

		const auto start = std::chrono::steady_clock::now();

		for (u32 i = 0; counter != 0; i++)
		{
			// Now and then, or no PUTLLC would ever succeed
			if (i % 16 == 0)
			{
				(i % 32 ? other_near : other_far)++;
			}

			if (i % 4096 == 4095)
			{
				std::this_thread::yield();

				if (std::chrono::steady_clock::now() - start > std::chrono::seconds(5))
				{
					stuck = true;
					break;
				}
			}
		}

		for (u32 i = 0; i < 64 && !stuck; i++)
		{
			came_back += counter != 0;
		}
	}

	stop = true;

	for (auto& spu : spus)
	{
		spu.join();
	}

	EXPECT_FALSE(stuck);
	EXPECT_EQ(came_back, 0u);
	EXPECT_EQ(done, u64{rounds} * jobs);
}
