// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "gpu_trail.h"
#include "buffer_object.h"
#include "commands.h"
#include "device.h"
#include "shared.h"

#include "util/logs.hpp"
#include "Utilities/File.h"

#include <array>
#include <memory>
#include <atomic>
#include <chrono>
#include <mutex>
#include <thread>
#include <unordered_map>

namespace vk
{
	const vk::render_device* get_current_renderer();
}

namespace vk::gpu_trail
{
	// More than there are passes in the frames that can be on their way to the GPU
	static constexpr u32 s_entries = 8192;

	struct entry
	{
		u32 serial = 0;
		std::string what;
	};

	static std::mutex s_lock;
	static std::array<entry, s_entries> s_trail;
	static std::unordered_map<std::string, std::string> s_sources;
	static std::unique_ptr<vk::buffer> s_buffer;
	static volatile u32* s_marks = nullptr;
	static u32 s_serial = 0;
	static bool s_open = false;
	static bool s_reported = false;
	static std::thread s_watch;
	static std::atomic<bool> s_watching{false};

	// The driver can block in vkQueueSubmit for as long as the GPU is stuck, so that the thread that submits
	// only gets to report once the driver has killed the work and marked it as finished.
	static void watch()
	{
		u32 last = 0, still = 0;

		while (s_watching)
		{
			std::this_thread::sleep_for(std::chrono::milliseconds(250));
			u32 started = 0, finished = 0;

			for (u32 i = 0; i < s_entries; i++)
			{
				started = std::max(started, +s_marks[i * 2]);
				finished = std::max(finished, +s_marks[i * 2 + 1]);
			}

			still = started > finished && finished == last ? still + 1 : 0;
			last = finished;

			if (still == 6)
			{
				report();
			}
		}
	}

	bool enabled_slow()
	{
		static const bool s_on = !!ecc::debug_env("ECC_GPU_TRAIL");
		return s_on;
	}

	static void mark(const vk::command_buffer& cmd, u32 slot, bool after)
	{
		if (after)
		{
			// The mark waits for the work, nothing waits for the mark
			const VkMemoryBarrier barrier{ VK_STRUCTURE_TYPE_MEMORY_BARRIER, nullptr, VK_ACCESS_MEMORY_WRITE_BIT, VK_ACCESS_TRANSFER_WRITE_BIT };
			vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 1, &barrier, 0, nullptr, 0, nullptr);
		}

		vkCmdFillBuffer(cmd, s_buffer->value, slot * 8 + (after ? 4 : 0), 4, s_serial);
	}

	void begin(const vk::command_buffer& cmd, std::string what)
	{
		std::lock_guard lock(s_lock);

		if (!s_buffer)
		{
			const auto& dev = *vk::get_current_renderer();
			s_buffer = std::make_unique<vk::buffer>(dev, s_entries * 8, dev.get_memory_mapping().host_visible_coherent,
				VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT, VK_BUFFER_USAGE_TRANSFER_DST_BIT, 0, VMM_ALLOCATION_POOL_SYSTEM);
			s_marks = static_cast<volatile u32*>(s_buffer->map(0, VK_WHOLE_SIZE));

			for (u32 i = 0; i < s_entries * 2; i++)
			{
				s_marks[i] = 0;
			}

			s_watching = true;
			s_watch = std::thread(watch);
		}

		const u32 slot = ++s_serial % s_entries;
		s_trail[slot].serial = s_serial;
		s_trail[slot].what = std::move(what);
		s_open = true;
		mark(cmd, slot, false);
	}

	void end(const vk::command_buffer& cmd)
	{
		std::lock_guard lock(s_lock);

		if (s_open)
		{
			mark(cmd, s_serial % s_entries, true);
			s_open = false;
		}
	}

	void note(std::string_view text)
	{
		std::lock_guard lock(s_lock);

		if (s_open)
		{
			auto& what = s_trail[s_serial % s_entries].what;

			if (what.size() < 6000)
			{
				what += text;
			}
		}
	}

	void keep_source(const std::string& name, const std::string& source)
	{
		std::lock_guard lock(s_lock);
		s_sources.try_emplace(name, source);
	}

	void report()
	{
		std::lock_guard lock(s_lock);

		if (!s_buffer || s_reported)
		{
			return;
		}

		s_reported = true;
		u32 started = 0, finished = 0;

		for (u32 i = 0; i < s_entries; i++)
		{
			started = std::max(started, +s_marks[i * 2]);
			finished = std::max(finished, +s_marks[i * 2 + 1]);
		}

		rsx_log.error("GPU trail: recorded %u, begun %u, finished %u", s_serial, started, finished);

		// The work before it as well: an earlier pass can still be shading when the next one begins
		for (u32 serial = std::max<u32>(finished, 6) - 5, lines = 0; serial <= s_serial && lines < 24; serial++, lines++)
		{
			const u32 slot = serial % s_entries;
			const bool is_begun = s_marks[slot * 2] == serial, is_finished = s_marks[slot * 2 + 1] == serial;
			rsx_log.error("GPU trail %u: %s: %s", serial, is_finished ? "done" : is_begun ? "NOT FINISHED" : "not begun", s_trail[slot].what);

			if (is_begun && !is_finished)
			{
				const std::string dir = fs::get_config_dir() + "captures/gpu_trail/";
				fs::create_path(dir);

				for (const auto& [name, source] : s_sources)
				{
					if (s_trail[slot].what.find(name + " ") != umax)
					{
						fs::write_file(dir + name + ".glsl", fs::rewrite, source);
					}
				}
			}
		}
	}

	void destroy()
	{
		s_watching = false;

		if (s_watch.joinable())
		{
			s_watch.join();
		}

		std::lock_guard lock(s_lock);

		if (s_buffer)
		{
			s_buffer->unmap();
			s_buffer.reset();
			s_marks = nullptr;
			s_open = false;
		}
	}
}
