// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "stdafx.h"
#include "Emu/RSX/VK/flush_request.h"

#include <atomic>
#include <chrono>
#include <mutex>
#include <thread>
#include <vector>

using namespace std::chrono_literals;

// The guest asks, the RSX thread submits, the guest waits for the GPU, and only then the RSX thread goes on
TEST(FlushRequest, BothSidesWaitForEachOther)
{
	vk::flush_request_task task;
	std::atomic<bool> submitted{false}, copied{false};

	std::thread guest([&]
	{
		task.post(false);
		task.producer_wait();
		EXPECT_TRUE(submitted);
		std::this_thread::sleep_for(20ms); // long past the spinning
		copied = true;
		task.remove_one();
	});

	while (!task.pending())
	{
		std::this_thread::yield();
	}

	std::this_thread::sleep_for(20ms);
	submitted = true;
	task.clear_pending_flag();
	EXPECT_FALSE(task.pending());
	task.consumer_wait();
	EXPECT_TRUE(copied);
	guest.join();
}

TEST(FlushRequest, TheRsxThreadWaitsForTheLastOne)
{
	vk::flush_request_task task;
	std::atomic<int> done{0};
	std::vector<std::thread> guests;

	for (int i = 0; i < 6; i++)
	{
		task.post(false);
	}

	for (int i = 0; i < 6; i++)
	{
		guests.emplace_back([&, i]
		{
			std::this_thread::sleep_for(i * 3ms);
			done++;
			task.remove_one();
		});
	}

	task.consumer_wait();
	EXPECT_EQ(done, 6);

	for (auto& guest : guests)
	{
		guest.join();
	}
}

// Posted without a waiter: a mere hint to submit. Nobody may be left asleep.
TEST(FlushRequest, AHintIsNotWaitedFor)
{
	vk::flush_request_task task;
	task.post(true);
	task.remove_one();
	EXPECT_TRUE(task.pending());
	EXPECT_TRUE(task.hard_sync);
	task.consumer_wait();
	task.clear_pending_flag();
	EXPECT_FALSE(task.hard_sync);
	task.producer_wait();
}

// As in VKGSRender: a request is posted under a mutex, and the RSX thread holds it until the last waiter is done.
// Without it a new request could come before the RSX thread saw that the last one was over.
TEST(FlushRequest, NoWakeIsLost)
{
	vk::flush_request_task task;
	std::mutex queue;
	constexpr int rounds = 3000;

	std::thread rsx([&]
	{
		for (int i = 0; i < rounds; i++)
		{
			while (!task.pending())
			{
				std::this_thread::yield();
			}

			std::lock_guard lock(queue);
			task.clear_pending_flag();
			task.consumer_wait();
		}
	});

	for (int i = 0; i < rounds; i++)
	{
		{
			std::lock_guard lock(queue);
			task.post(false);
		}

		task.producer_wait();
		task.remove_one();
	}

	rsx.join();
	EXPECT_EQ(task.num_waiters.load(), 0u);
}
