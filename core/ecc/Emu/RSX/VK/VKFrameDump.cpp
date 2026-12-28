// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "util/debug_tools.hpp"
#include "util/event_trace.hpp"
#include "VKGSRender.h"
#include "Emu/RSX/NV47/HW/context_accessors.define.h"
#include "VKRenderPass.h"
#include "vkutils/barriers.h"
#include "vkutils/buffer_object.h"
#include "vkutils/gpu_trail.h"
#include "vkutils/image_helpers.h"

#include "Emu/System.h"
#include "Emu/system_config.h"
#include "Emu/RSX/Overlays/overlay_message.h"
#include "Utilities/date_time.h"

#include <stb_image_write.h>

#include <bit>
#include <cmath>
#include <cstdlib>
#include <cstring>
#include <limits>
#include <thread>

// Frame dumps: see rsx_frame_dump.h for what they are and how they are asked for.

namespace rsx::frame_dump
{
	static atomic_t<u32> g_request{0};

	bool request(dump_mode mode)
	{
		// The Vulkan and OpenGL renderers implement this (GLFrameDump.cpp). Saying so is better than
		// arming a dump that never happens.
		if (mode == dump_mode::none ||
			(g_cfg.video.renderer != video_renderer::vulkan && g_cfg.video.renderer != video_renderer::opengl))
		{
			return false;
		}

		g_request = static_cast<u32>(mode);
		return true;
	}

	dump_mode take_request()
	{
		return static_cast<dump_mode>(g_request.exchange(0));
	}
}

namespace
{
	using rsx::frame_dump::dump_mode;

	// Limits, so a dump cannot fill the storage it writes to. A handheld's card can be a few GB from
	// full, and the first version of this tool, which had none, wrote 10 GB in ten minutes.
	constexpr u32 max_images = 400;
	constexpr u64 max_bytes = 1536ull << 20; // PNG data per dump
	constexpr u64 min_free = 1024ull << 20;  // left free on the card

	struct env_trigger
	{
		s64 flip = -1;
		bool by_file = false; // ECC_DUMP_PASSES=file: a file "dump_now" next to driver_env.txt with the number of frames to save
		dump_mode mode = dump_mode::every_pass;
	};

	// ECC_DUMP_PASSES=<flip> (and ECC_DUMP_PRESENT_ONLY=1), for scripted runs: the same
	// request the in-game menu makes, made at a fixed flip after boot.
	const env_trigger& get_env_trigger()
	{
		static const env_trigger trigger = []
		{
			env_trigger t;

			if (const char* env = ecc::debug_env("ECC_DUMP_PASSES"); env && *env)
			{
				t.by_file = std::strcmp(env, "file") == 0;
				t.flip = t.by_file ? -1 : std::strtoll(env, nullptr, 10);
			}

			if (const char* env = ecc::debug_env("ECC_DUMP_PRESENT_ONLY"); env && *env == '1')
			{
				t.mode = dump_mode::final_image;
			}

			if (t.flip >= 0)
			{
				rsx_log.warning("Frame dump: ECC_DUMP_PASSES asks for flip %d (%s)", t.flip,
					t.mode == dump_mode::final_image ? "final image" : "every pass");
			}

			return t;
		}();

		return trigger;
	}

	const char* mode_name(dump_mode mode)
	{
		return mode == dump_mode::every_pass ? "every render pass" : "final image";
	}

	// File names: the title ID, or the title, or "replay" for a capture replay, which has neither.
	std::string file_safe(std::string_view text)
	{
		std::string out;

		for (const char c : text)
		{
			const bool ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '.';
			out += ok ? c : '_';
		}

		return out;
	}

	f32 half_to_float(u16 h)
	{
		const u32 sign = (h & 0x8000u) << 16;
		const u32 exp = (h >> 10) & 0x1f;
		const u32 mant = h & 0x3ff;

		if (exp == 0)
		{
			const f32 v = std::ldexp(static_cast<f32>(mant), -24);
			return sign ? -v : v;
		}

		if (exp == 31)
		{
			return std::bit_cast<f32>(sign | 0x7f800000u | (mant << 13));
		}

		return std::bit_cast<f32>(sign | ((exp + 112) << 23) | (mant << 13));
	}

	// The unsigned 11- and 10-bit floats of B10G11R11: five exponent bits, no sign.
	f32 small_ufloat(u32 bits, u32 mant_bits)
	{
		const u32 exp = bits >> mant_bits;
		const f32 mant = static_cast<f32>(bits & ((1u << mant_bits) - 1)) / static_cast<f32>(1u << mant_bits);

		if (exp == 31)
		{
			return mant != 0.f ? std::numeric_limits<f32>::quiet_NaN() : std::numeric_limits<f32>::infinity();
		}

		return exp == 0 ? std::ldexp(mant, -14) : std::ldexp(1.f + mant, static_cast<int>(exp) - 15);
	}

	u8 unorm8(f32 v)
	{
		return v <= 0.f ? 0 : (v >= 1.f ? 255 : static_cast<u8>(v * 255.f + 0.5f));
	}

	struct rgb_image
	{
		std::vector<u8> rgb;
		u64 nan_or_inf = 0;
		const char* kind = "";
		bool decoded = true;
	};

	// One render target as something a person can look at: normalized formats as they are, floats
	// clamped to what a screen would show, alpha dropped. A NaN or infinity in any channel is painted
	// magenta and counted, since those are often the bug.
	rgb_image to_rgb8(VkFormat format, u32 bpp, const u8* src, u32 width, u32 height)
	{
		rgb_image out;
		const usz count = usz{width} * height;
		out.rgb.resize(count * 3);
		u8* dst = out.rgb.data();

		const auto put = [&](usz i, f32 r, f32 g, f32 b)
		{
			if (!std::isfinite(r) || !std::isfinite(g) || !std::isfinite(b))
			{
				out.nan_or_inf++;
				dst[i * 3 + 0] = 255;
				dst[i * 3 + 1] = 0;
				dst[i * 3 + 2] = 255;
				return;
			}

			dst[i * 3 + 0] = unorm8(r);
			dst[i * 3 + 1] = unorm8(g);
			dst[i * 3 + 2] = unorm8(b);
		};

		const auto read32 = [&](usz i)
		{
			u32 v;
			std::memcpy(&v, src + i * 4, 4);
			return v;
		};

		switch (format)
		{
		case VK_FORMAT_R8G8B8A8_UNORM:
		case VK_FORMAT_R8G8B8A8_SRGB:
		case VK_FORMAT_A8B8G8R8_UNORM_PACK32:
			out.kind = "RGBA8";
			for (usz i = 0; i < count; i++)
			{
				std::memcpy(dst + i * 3, src + i * 4, 3);
			}
			break;

		case VK_FORMAT_B8G8R8A8_UNORM:
		case VK_FORMAT_B8G8R8A8_SRGB:
			out.kind = "BGRA8";
			for (usz i = 0; i < count; i++)
			{
				dst[i * 3 + 0] = src[i * 4 + 2];
				dst[i * 3 + 1] = src[i * 4 + 1];
				dst[i * 3 + 2] = src[i * 4 + 0];
			}
			break;

		case VK_FORMAT_R16G16B16A16_SFLOAT:
		case VK_FORMAT_R16G16_SFLOAT:
		case VK_FORMAT_R16_SFLOAT:
		{
			const u32 n = format == VK_FORMAT_R16G16B16A16_SFLOAT ? 4 : (format == VK_FORMAT_R16G16_SFLOAT ? 2 : 1);
			out.kind = n == 4 ? "RGBA16F" : (n == 2 ? "RG16F" : "R16F");
			for (usz i = 0; i < count; i++)
			{
				u16 h[4]{};
				std::memcpy(h, src + i * n * 2, n * 2);
				const f32 r = half_to_float(h[0]);
				const f32 g = n > 1 ? half_to_float(h[1]) : r;
				const f32 b = n > 2 ? half_to_float(h[2]) : (n == 1 ? r : 0.f);
				put(i, r, g, b);
			}
			break;
		}

		case VK_FORMAT_R32G32B32A32_SFLOAT:
		case VK_FORMAT_R32_SFLOAT:
		{
			const u32 n = format == VK_FORMAT_R32G32B32A32_SFLOAT ? 4 : 1;
			out.kind = n == 4 ? "RGBA32F" : "R32F";
			for (usz i = 0; i < count; i++)
			{
				f32 f[4]{};
				std::memcpy(f, src + i * n * 4, n * 4);
				put(i, f[0], n > 1 ? f[1] : f[0], n > 1 ? f[2] : f[0]);
			}
			break;
		}

		case VK_FORMAT_B10G11R11_UFLOAT_PACK32:
			out.kind = "B10G11R11F";
			for (usz i = 0; i < count; i++)
			{
				const u32 v = read32(i);
				put(i, small_ufloat(v & 0x7ff, 6), small_ufloat((v >> 11) & 0x7ff, 6), small_ufloat(v >> 22, 5));
			}
			break;

		case VK_FORMAT_A2B10G10R10_UNORM_PACK32:
			out.kind = "A2B10G10R10";
			for (usz i = 0; i < count; i++)
			{
				const u32 v = read32(i);
				put(i, (v & 0x3ff) / 1023.f, ((v >> 10) & 0x3ff) / 1023.f, ((v >> 20) & 0x3ff) / 1023.f);
			}
			break;

		case VK_FORMAT_R5G6B5_UNORM_PACK16:
			out.kind = "R5G6B5";
			for (usz i = 0; i < count; i++)
			{
				u16 v;
				std::memcpy(&v, src + i * 2, 2);
				put(i, ((v >> 11) & 0x1f) / 31.f, ((v >> 5) & 0x3f) / 63.f, (v & 0x1f) / 31.f);
			}
			break;

		case VK_FORMAT_A1R5G5B5_UNORM_PACK16:
			out.kind = "A1R5G5B5";
			for (usz i = 0; i < count; i++)
			{
				u16 v;
				std::memcpy(&v, src + i * 2, 2);
				put(i, ((v >> 10) & 0x1f) / 31.f, ((v >> 5) & 0x1f) / 31.f, (v & 0x1f) / 31.f);
			}
			break;

		case VK_FORMAT_R8_UNORM:
			out.kind = "R8";
			for (usz i = 0; i < count; i++)
			{
				dst[i * 3 + 0] = dst[i * 3 + 1] = dst[i * 3 + 2] = src[i];
			}
			break;

		case VK_FORMAT_R8G8_UNORM:
			out.kind = "RG8";
			for (usz i = 0; i < count; i++)
			{
				dst[i * 3 + 0] = src[i * 2];
				dst[i * 3 + 1] = src[i * 2 + 1];
				dst[i * 3 + 2] = 0;
			}
			break;

		default:
			// Still worth a look: the first byte of each texel, as grey.
			out.kind = "undecoded";
			out.decoded = false;
			for (usz i = 0; i < count; i++)
			{
				dst[i * 3 + 0] = dst[i * 3 + 1] = dst[i * 3 + 2] = bpp ? src[i * bpp] : 0;
			}
			break;
		}

		return out;
	}

	std::vector<u8> encode_png(const rgb_image& image, u32 width, u32 height)
	{
		std::vector<u8> png;

		stbi_write_png_to_func([](void* context, void* data, int size)
		{
			auto& out = *static_cast<std::vector<u8>*>(context);
			const u8* bytes = static_cast<const u8*>(data);
			out.insert(out.end(), bytes, bytes + size);
		}, &png, static_cast<int>(width), static_cast<int>(height), 3, image.rgb.data(), static_cast<int>(width * 3));

		return png;
	}
}

void VKGSRender::frame_dump_on_flip(const rsx::display_flip_info_t& info)
{
	m_frame_dump_flips++;

	if (m_frame_dump_flips == 1)
	{
		// A request left over from before this renderer existed: asked for in a game that was
		// closed before it drew a frame. Not for this one.
		rsx::frame_dump::take_request();
	}

	if (const auto& env = get_env_trigger(); env.flip >= 0 && m_frame_dump_flips == static_cast<u64>(env.flip))
	{
		rsx::frame_dump::request(env.mode);
	}
	else if (env.by_file)
	{
		static u32 s_left = 0;
		static bool s_done = false; // once per boot: the file can belong to a user whose files we may not remove

		if (const std::string path = fs::get_config_dir() + "../dump_now"; !s_done && fs::is_file(path))
		{
			s_done = true;
			s_left = static_cast<u32>(std::strtoul(fs::file(path).to_string().c_str(), nullptr, 10));
		}

		if (s_left && !m_frame_dump.armed && !m_frame_dump.active && !m_frame_dump.take_final && !m_frame_dump.take_screen)
		{
			s_left--;
			rsx::frame_dump::request(env.mode);
		}
	}

	auto& d = m_frame_dump;

	// Copies the previous flip recorded and then returned without submitting (a failed swapchain
	// acquire): wait for them here, at the start of a flip, where nothing is half-presented yet.
	if (!m_frame_dump_pending.empty())
	{
		vk::insert_global_memory_barrier(*m_current_command_buffer, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT,
			VK_ACCESS_TRANSFER_WRITE_BIT, VK_ACCESS_HOST_READ_BIT);
		flush_command_queue(true);
		frame_dump_write_pending();
	}

	// The previous flip was to save the final image or read the screen back and never got that far:
	// it skipped the frame, or had nothing to show. Close the dump with what it has.
	if (d.take_final || d.take_screen)
	{
		d.index += "The flip that was to show the dumped frame ended before saving it.\n";
		d.take_final = d.take_screen = false;
		frame_dump_finish();
	}

	// A request is taken at whatever flip comes next, but the dump starts at the game's next flip, so
	// the frame it covers is whole even when the button was pressed mid-frame or while paused.
	if (!d.armed && !d.active)
	{
		if (const dump_mode mode = rsx::frame_dump::take_request(); mode != dump_mode::none)
		{
			d = {};
			d.mode = mode;
			d.armed = true;
		}
	}

	// Only the game's own flips mark frames. The rest are native UI refreshes, which the emulator
	// presents whenever an overlay asks, in the middle of a frame too: a capture replay makes dozens
	// of them per frame while it copies memory between command chunks, and the performance overlay
	// asks for them in game. Taking those for frame ends cut the frame into pieces.
	if (!info.emu_flip)
	{
		return;
	}

	if (d.armed)
	{
		std::string title = Emu.GetTitleID();

		if (title.empty())
		{
			title = Emu.GetTitle().empty() ? "replay" : Emu.GetTitle();
		}

		d.armed = false;
		d.dir = fs::get_config_dir() + "captures/" + file_safe(title) + "_" + date_time::current_time_narrow() + (get_env_trigger().by_file ? fmt::format("_%u", m_frame_dump_flips) : std::string()) + "_frame/";

		if (!fs::create_path(d.dir))
		{
			rsx_log.error("Frame dump: could not create %s (%s)", d.dir, fs::g_tls_error);
			rsx::overlays::queue_message(fmt::format("Frame dump: could not create %s", d.dir), 8'000'000);
			d = {};
			return;
		}

		d.active = true;
		ecc::event_trace::start();
		d.fb_desc = "(bound before the frame started)";
		d.index = fmt::format("ECC frame dump\nGame: %s\nMode: %s\n\n",
			Emu.GetTitleID().empty() && Emu.GetTitle().empty() ? std::string("(capture replay)") : fmt::format("%s %s", Emu.GetTitleID(), Emu.GetTitle()),
			mode_name(d.mode));
		rsx_log.notice("Frame dump: dumping the next frame (%s) to %s", mode_name(d.mode), d.dir);
		return;
	}

	if (!d.active)
	{
		return;
	}

	// The frame ended here. In every_pass mode its last target is still bound, so save it.
	if (d.mode == dump_mode::every_pass && m_draw_fbo && d.draws)
	{
		frame_dump_capture("end of frame");
	}

	d.frame_draws += d.draws;
	d.draws = 0;

	// This flip shows that frame: save what it shows, then what reached the screen.
	fmt::append(d.index, "The frame had %u draws.\n\n", d.frame_draws);
	d.active = false;
	d.take_final = true;
	d.take_screen = true;
}

void VKGSRender::frame_dump_capture(const char* why)
{
	std::vector<vk::image*> images;

	for (const auto& attachment : m_draw_fbo->attachments)
	{
		images.push_back(attachment->image());
	}

	frame_dump_save(images, why, m_frame_dump.fb_desc);

	// What this pass read. Each picture once, the first time it is used.
	if (auto textures = std::exchange(m_frame_dump.pass_textures, {}); !textures.empty())
	{
		frame_dump_record(textures, "tex", "texture", "read by the pass above");
		vk::insert_global_memory_barrier(*m_current_command_buffer, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT,
			VK_ACCESS_TRANSFER_WRITE_BIT, VK_ACCESS_HOST_READ_BIT);
		flush_command_queue(true);
		frame_dump_write_pending();
	}
}

void VKGSRender::frame_dump_save(const std::vector<vk::image*>& images, const char* why, const std::string& desc)
{
	// Mid-frame, between passes: record, wait for the GPU, write. The wait is what makes every_pass
	// slow, and why it can hide races: every pass has finished before the next begins.
	frame_dump_record(images, "pass", why, desc);

	if (!m_frame_dump_pending.empty())
	{
		vk::insert_global_memory_barrier(*m_current_command_buffer, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT,
			VK_ACCESS_TRANSFER_WRITE_BIT, VK_ACCESS_HOST_READ_BIT);
		flush_command_queue(true);
		frame_dump_write_pending();
	}

	m_frame_dump.frame_draws += m_frame_dump.draws;
	m_frame_dump.draws = 0;
}

void VKGSRender::frame_dump_record(const std::vector<vk::image*>& images, const char* tag, const char* why, const std::string& desc)
{
	auto& d = m_frame_dump;

	if (!d.stop_reason.empty())
	{
		return;
	}

	auto& cmd = *m_current_command_buffer;

	if (vk::is_renderpass_open(cmd))
	{
		vk::end_renderpass(cmd);
	}

	for (u32 i = 0; i < images.size(); ++i)
	{
		vk::image* img = images[i];
		const VkFormat format = img->format();

		// Colour, single sample: depth and MSAA targets are listed but not saved.
		if (vk::get_aspect_flags(format) != VK_IMAGE_ASPECT_COLOR_BIT || img->samples() > 1)
		{
			fmt::append(d.index, "  (attachment %u: %s, VkFormat %d, not saved)\n", i,
				vk::get_aspect_flags(format) != VK_IMAGE_ASPECT_COLOR_BIT ? "depth" : "multisampled", static_cast<int>(format));
			continue;
		}

		if (img->current_layout == VK_IMAGE_LAYOUT_UNDEFINED || img->current_layout == VK_IMAGE_LAYOUT_PREINITIALIZED)
		{
			// Nothing in it yet, and no way back to such a layout after the copy
			fmt::append(d.index, "  (%s %u: empty, not saved)\n", tag, i);
			continue;
		}

		frame_dump_copy copy;
		copy.width = img->width();
		copy.height = img->height();
		copy.bpp = vk::get_format_texel_width(format);
		copy.format = format;
		copy.size = u64{copy.width} * copy.height * copy.bpp;
		copy.why = why;
		copy.desc = desc;
		copy.draws = std::strcmp(tag, "pass") == 0 ? d.draws : umax;
		copy.name = fmt::format("%03u_%s_a%u_%ux%u.png", d.images + static_cast<u32>(m_frame_dump_pending.size()), tag, i, copy.width, copy.height);
		copy.buf = std::make_unique<vk::buffer>(*m_device, copy.size,
			m_device->get_memory_mapping().host_visible_coherent, VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT,
			VK_BUFFER_USAGE_TRANSFER_DST_BIT, 0, VMM_ALLOCATION_POOL_SYSTEM);

		img->push_layout(cmd, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);

		VkBufferImageCopy region{};
		region.imageSubresource = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1 };
		region.imageExtent = { copy.width, copy.height, 1 };
		vkCmdCopyImageToBuffer(cmd, img->value, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, copy.buf->value, 1, &region);

		img->pop_layout(cmd);
		m_frame_dump_pending.push_back(std::move(copy));
	}
}

void VKGSRender::frame_dump_write_pending()
{
	// Caller's job: the GPU has finished the copies, and a TRANSFER -> HOST barrier made them visible.
	for (auto& p : m_frame_dump_pending)
	{
		frame_dump_write(p, p.buf->map(0, p.size));
		p.buf->unmap();
	}

	m_frame_dump_pending.clear();
}

bool VKGSRender::frame_dump_write(const frame_dump_copy& copy, const void* data)
{
	auto& d = m_frame_dump;

	if (!d.stop_reason.empty())
	{
		return false;
	}

	if (d.images >= max_images)
	{
		d.stop_reason = fmt::format("reached the limit of %u images", max_images);
		return false;
	}

	if (fs::device_stat stat{}; fs::statfs(d.dir, stat) && stat.avail_free < min_free)
	{
		d.stop_reason = fmt::format("less than %u MB would have been left free", static_cast<u32>(min_free >> 20));
		return false;
	}

	const rgb_image image = to_rgb8(copy.format, copy.bpp, static_cast<const u8*>(data), copy.width, copy.height);
	const std::vector<u8> png = encode_png(image, copy.width, copy.height);

	if (png.empty())
	{
		fmt::append(d.index, "%s: could not be encoded\n", copy.name);
		return false;
	}

	if (d.bytes + png.size() > max_bytes)
	{
		d.stop_reason = fmt::format("reached the limit of %u MB", static_cast<u32>(max_bytes >> 20));
		return false;
	}

	fs::file out(d.dir + copy.name, fs::rewrite);

	if (!out)
	{
		d.stop_reason = fmt::format("could not write %s (%s)", copy.name, fs::g_tls_error);
		return false;
	}

	out.write(png.data(), png.size());
	d.bytes += png.size();

	// ECC_DUMP_RAW=1: large pictures also as they are, with alpha and all bits
	static const bool s_raw = !!ecc::debug_env("ECC_DUMP_RAW");

	if (const usz size = usz{copy.width} * copy.height * copy.bpp; s_raw && copy.width >= 640 && d.bytes + size <= max_bytes)
	{
		fs::file(d.dir + copy.name + ".raw", fs::rewrite).write(data, size);
		d.bytes += size;
	}
	d.images++;

	if (copy.draws != umax)
	{
		fmt::append(d.index, "%s  %s: %u draw(s) into %s", copy.name, copy.why, copy.draws, copy.desc);
	}
	else
	{
		fmt::append(d.index, "%s  %s: %s", copy.name, copy.why, copy.desc);
	}

	fmt::append(d.index, "; %ux%u %s (VkFormat %d)", copy.width, copy.height, image.kind, static_cast<int>(copy.format));

	if (image.nan_or_inf)
	{
		fmt::append(d.index, ", %u NaN or infinite texels shown in magenta", image.nan_or_inf);
	}

	if (!image.decoded)
	{
		d.index += ", format not decoded: the first byte of each texel as grey";
	}

	d.index += "\n";
	return true;
}

// One line per draw for draws.txt, and the source of each shader the frame uses
void VKGSRender::frame_dump_draw(bool drawn)
{
	auto& d = m_frame_dump;
	const auto regs = REGS(m_ctx);
	const auto& clause = regs->current_draw_clause;

	const auto shader_name = [&](const char* prefix, const auto* program) -> std::string
	{
		if (!program)
		{
			return fmt::format("%s-", prefix);
		}

		const std::string name = fmt::format("%s%u", prefix, program->id);

		if (d.shaders.emplace(name).second)
		{
			fs::write_file(d.dir + name + ".glsl", fs::rewrite, program->shader.get_source());
		}

		return name;
	};

	// A skipped draw was never begun, so it has no range to count
	fmt::append(d.draw_list, "%u%s prim %u, %u elements, %s %s", d.frame_draws + d.draws, drawn ? "" : " SKIPPED", static_cast<u32>(clause.primitive),
		drawn ? clause.get_elements_count() : 0, shader_name("vp", m_vertex_prog), shader_name("fp", m_fragment_prog));
	fmt::append(d.draw_list, ", scissor %u,%u %ux%u", regs->scissor_origin_x(), regs->scissor_origin_y(), regs->scissor_width(), regs->scissor_height());
	fmt::append(d.draw_list, ", viewport scale %g %g %g offset %g %g %g", regs->viewport_scale_x(), regs->viewport_scale_y(), regs->viewport_scale_z(),
		regs->viewport_offset_x(), regs->viewport_offset_y(), regs->viewport_offset_z());
	fmt::append(d.draw_list, ", mask %d%d%d%d", regs->color_mask_r(0), regs->color_mask_g(0), regs->color_mask_b(0), regs->color_mask_a(0));

	if (regs->blend_enabled())
	{
		fmt::append(d.draw_list, ", blend %u %u", static_cast<u32>(regs->blend_func_sfactor_rgb()), static_cast<u32>(regs->blend_func_dfactor_rgb()));
	}

	if (regs->alpha_test_enabled())
	{
		fmt::append(d.draw_list, ", alpha test %u %g", static_cast<u32>(regs->alpha_func()), regs->alpha_ref());
	}

	fmt::append(d.draw_list, "%s%s%s", regs->depth_test_enabled() ? ", depth test" : "", regs->stencil_test_enabled() ? ", stencil test" : "",
		regs->cull_face_enabled() ? ", cull" : "");

	if (const u32 clip = regs->clip_planes_mask())
	{
		fmt::append(d.draw_list, ", clip planes 0x%x", clip);
	}

	for (u32 i = 0; i < rsx::limits::fragment_textures_count; i++)
	{
		if (const auto& tex = regs->fragment_textures[i]; tex.enabled())
		{
			const auto* state = static_cast<vk::texture_cache::sampled_image_descriptor*>(m_fs_sampler_descriptors[i].get());

			// A frame with more pictures than the limit is cut off before its last passes: ECC_DUMP_TEXTURES=0 saves only the targets
			static const bool s_textures = [] { const char* v = ecc::debug_env("ECC_DUMP_TEXTURES"); return !v || *v != '0'; }();

			// ECC_DUMP_TEXTURE=<offset> (hex): this one is saved in any case, also when it is a render target
			static const u32 s_texture = [] { const char* v = ecc::debug_env("ECC_DUMP_TEXTURE"); return v ? static_cast<u32>(std::strtoul(v, nullptr, 16)) : umax; }();

			if ((s_textures || tex.offset() == s_texture) && state && state->image_handle && (state->upload_context != rsx::texture_upload_context::framebuffer_storage || tex.offset() == s_texture) && !(state->image_handle->image()->aspect() & VK_IMAGE_ASPECT_DEPTH_BIT))
			{
				if (vk::image* img = state->image_handle->image(); d.textures.emplace(img->value).second)
				{
					d.pass_textures.push_back(img);
					fmt::append(d.draw_list, "\n    new texture %u: 0x%x", ::size32(d.textures), tex.offset());
				}
			}
			ecc::event_trace::add(ecc::event_trace::kind::bind, tex.offset(), tex.location(), i, state ? static_cast<u32>(state->upload_context) : 9);
			fmt::append(d.draw_list, "\n    t%u 0x%x:%u %ux%u format 0x%x remap 0x%x%s", i, tex.offset(), tex.location(), tex.width(), tex.height(),
				tex.format(), tex.remap(), state && state->image_handle ? fmt::format(", VkFormat %d", static_cast<int>(state->image_handle->image()->format())) : "");
		}
	}

	d.draw_list += "\n";
}

void VKGSRender::frame_dump_geometry(u32 id, const vk::vertex_upload_info& info)
{
	auto& d = m_frame_dump;

	if (d.draws > 4)
	{
		return;
	}

	const auto dump = [&](const char* what, vk::data_heap& heap, u64 offset, u32 size, bool floats)
	{
		const auto* src = static_cast<const u32*>(heap.map(offset, size));
		fmt::append(d.draw_list, "    %s at 0x%x:", what, offset);

		for (u32 i = 0; i < size / 4; i++)
		{
			floats ? fmt::append(d.draw_list, " %g", std::bit_cast<f32>(src[i])) : fmt::append(d.draw_list, " %08x", src[i]);
		}

		d.draw_list += "\n";
		heap.unmap();
	};

	fmt::append(d.draw_list, "    geometry: draws %u of %u vertices, base %u, index offset %u, persistent 0x%x, volatile 0x%x, view 0x%x, parameters %u\n",
		info.vertex_draw_count, info.allocated_vertex_count, info.first_vertex, info.vertex_index_offset, info.persistent_window_offset, info.volatile_window_offset,
		m_texbuffer_view_size, m_draw_parameters_index);
	dump("parameters", m_vertex_layout_ring_info, m_vertex_layout_dynamic_offset + 168u * id, 168, false);

	if (info.volatile_window_offset != umax && m_volatile_attribute_storage)
	{
		dump("volatile", m_attrib_ring_info, m_volatile_attribute_storage->info.offset + info.volatile_window_offset, 128, false);
	}

	// The offsets count from the start of the bound range
	dump("constants", m_transform_constants_ring_info, m_vertex_constants_buffer_info.offset + m_xform_constants_dynamic_offset, 80, true);
	dump("context", m_vertex_env_ring_info, m_vertex_env_buffer_info.offset + m_vertex_env_dynamic_offset, 96, true);
	dump("fragment constants", m_fragment_constants_ring_info, m_fragment_constants_buffer_info.offset + m_fragment_constants_dynamic_offset, 64, true);
	dump("fragment context", m_fragment_env_ring_info, m_fragment_env_buffer_info.offset + m_fragment_env_dynamic_offset, 32, false);
	dump("texture parameters", m_fragment_texture_params_ring_info, m_fragment_texture_params_buffer_info.offset + m_texture_parameters_dynamic_offset, 48, false);
}

// ECC_GPU_STEP=<flip>: from that flip on, the GPU finishes each draw before the next one is recorded. A driver that
// loses the device says nothing about the reason; this names the draw and saves its shaders.
void VKGSRender::gpu_step_after_draw()
{
	if (vk::gpu_trail::enabled())
	{
		if (m_vertex_prog) vk::gpu_trail::keep_source(fmt::format("vp%u", m_vertex_prog->id), m_vertex_prog->shader.get_source());
		if (m_fragment_prog) vk::gpu_trail::keep_source(fmt::format("fp%u", m_fragment_prog->id), m_fragment_prog->shader.get_source());

		const auto& clause = REGS(m_ctx)->current_draw_clause;
		vk::gpu_trail::note(fmt::format(" [vp%u fp%u prim %u n %u target 0x%x]", m_vertex_prog ? m_vertex_prog->id : 0, m_fragment_prog ? m_fragment_prog->id : 0,
			static_cast<u32>(clause.primitive), clause.get_elements_count(), m_ctx->fb.layout.color_addresses[0]));
	}

	static const s64 s_from = [] { const char* v = ecc::debug_env("ECC_GPU_STEP"); return v && *v ? std::strtoll(v, nullptr, 10) : -1; }();

	// Screens of text have a thousand small draws and no depth buffer. Waiting for each takes half a second a frame.
	if (s_from < 0 || static_cast<s64>(m_frame_dump_flips) < s_from || !m_ctx->fb.layout.zeta_address)
	{
		return;
	}

	const auto regs = REGS(m_ctx);
	const std::string dir = fs::get_config_dir() + "captures/gpu_step/";
	const u32 vp = m_vertex_prog ? m_vertex_prog->id : 0;
	const u32 fp = m_fragment_prog ? m_fragment_prog->id : 0;
	const std::string what = fmt::format("flip %u, vp%u fp%u, prim %u, scissor %ux%u, target 0x%x", m_frame_dump_flips, vp, fp,
		static_cast<u32>(regs->current_draw_clause.primitive), regs->scissor_width(), regs->scissor_height(), m_ctx->fb.layout.color_addresses[0]);

	// Before the wait: a lost device ends the emulation inside it
	static atomic_t<u64> s_started{0};
	static std::string s_what, s_vp, s_fp;
	static const std::jthread s_watch([dir]
	{
		while (true)
		{
			std::this_thread::sleep_for(std::chrono::milliseconds(200));

			if (const u64 started = s_started; started && get_system_time() - started > 1'500'000)
			{
				fs::create_path(dir);
				fs::write_file(dir + "draw.txt", fs::rewrite, s_what);
				fs::write_file(dir + "vp.glsl", fs::rewrite, s_vp);
				fs::write_file(dir + "fp.glsl", fs::rewrite, s_fp);
				rsx_log.error("GPU step: the GPU does not finish %s", s_what);
				return;
			}
		}
	});

	s_what = what;
	s_vp = m_vertex_prog ? m_vertex_prog->shader.get_source() : std::string();
	s_fp = m_fragment_prog ? m_fragment_prog->shader.get_source() : std::string();
	s_started = get_system_time();
	flush_command_queue(true);
	s_started = 0;
}

void VKGSRender::frame_dump_finish()
{
	auto& d = m_frame_dump;

	fs::write_file(d.dir + "events.bin", fs::rewrite, ecc::event_trace::stop());

	if (const u32 first = ecc::event_trace::g_memory_first, size = ecc::event_trace::g_memory_end - first; size)
	{
		fs::write_file(d.dir + "memory.bin", fs::rewrite, std::string(static_cast<const char*>(static_cast<const void*>(vm::get_super_ptr(first))), size));
		fs::write_file(d.dir + "flushed.bin", fs::rewrite, ecc::event_trace::g_flushed);
		fs::write_file(d.dir + "loaded.bin", fs::rewrite, ecc::event_trace::g_loaded);
	}

	if (!d.draw_list.empty())
	{
		fs::write_file(d.dir + "draws.txt", fs::rewrite, d.draw_list);
	}

	if (!d.stop_reason.empty())
	{
		fmt::append(d.index, "\nStopped early: %s.\n", d.stop_reason);
	}

	if (!fs::write_file(d.dir + "frame.txt", fs::rewrite, d.index))
	{
		rsx_log.error("Frame dump: could not write %sframe.txt (%s)", d.dir, fs::g_tls_error);
	}

	// Shown relative to the data folder, which is how a user finds it.
	std::string shown = d.dir;

	if (const std::string root = fs::get_config_dir(); shown.starts_with(root))
	{
		shown = "config/" + shown.substr(root.size());
	}

	rsx_log.notice("Frame dump: %u image(s), %u KB in %s%s", d.images, static_cast<u32>(d.bytes >> 10), d.dir,
		d.stop_reason.empty() ? std::string() : fmt::format(" (stopped early: %s)", d.stop_reason));
	rsx::overlays::queue_message(fmt::format("Frame dump saved: %u image(s) in %s", d.images, shown), 8'000'000);

	d = {};
}
