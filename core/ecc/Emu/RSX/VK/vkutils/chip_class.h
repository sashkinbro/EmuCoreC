// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include <unordered_map>

namespace vk
{
	// Chip classes grouped by vendor in order of release
	enum class chip_class
	{
		unknown,

		// AMD
		AMD_gcn_generic,
		AMD_polaris,
		AMD_vega,
		AMD_navi1x,
		AMD_navi2x,
		AMD_navi3x,
		_AMD_ENUM_MAX_, // Do not insert AMD enums beyond this point

		// NVIDIA
		NV_generic,
		NV_kepler,
		NV_maxwell,
		NV_pascal,
		NV_volta,
		NV_turing,
		NV_ampere,
		NV_lovelace,
		NV_blackwell,
		_NV_ENUM_MAX_, // Do not insert NV enums beyond this point

		// APPLE
		APPLE_HK_generic,
		APPLE_MVK,
		_APPLE_ENUM_MAX, // Do not insert APPLE enums beyond this point

		// INTEL
		INTEL_generic,
		INTEL_alchemist,
		_INTEL_ENUM_MAX_, // Do not insert INTEL enums beyond this point
	};

	enum class driver_vendor
	{
		unknown,
		AMD,
		NVIDIA,
		RADV,
		INTEL,
		ANV,
		MVK,
		DOZEN,
		LAVAPIPE,
		NVK,
		V3DV,
		HONEYKRISP,
		PANVK,
		ARM_MALI,

		// ECC: mobile vendors. Upstream stops at ARM_MALI and sends everything
		// else to `unknown` (its own comment in device.cpp says "// Mobile?"),
		// which means the entire Android install base except Mali gets generic
		// desktop behaviour. Adreno alone is most of it.
		ADRENO,      // Qualcomm proprietary
		TURNIP,      // Mesa's open Adreno driver, the one adrenotools installs
		POWERVR,     // Imagination, proprietary or Mesa
		XCLIPSE,     // Samsung, RDNA-derived
		BROADCOM,
		VERISILICON
	};

	driver_vendor get_driver_vendor();

	struct chip_family_table
	{
		chip_class default_ = chip_class::unknown;
		std::unordered_map<u32, chip_class> lut;

		void add(u32 first, u32 last, chip_class family);
		void add(u32 id, chip_class family);

		chip_class find(u32 device_id) const;
	};

	chip_class get_chip_family();
	chip_class get_chip_family(u32 vendor_id, u32 device_id);

	static inline bool is_NVIDIA(chip_class chip) { return chip >= chip_class::NV_generic && chip < chip_class::_NV_ENUM_MAX_; }
	static inline bool is_AMD(chip_class chip) { return chip >= chip_class::AMD_gcn_generic && chip < chip_class::_AMD_ENUM_MAX_; }
	static inline bool is_INTEL(chip_class chip) { return chip >= chip_class::INTEL_generic && chip < chip_class::_INTEL_ENUM_MAX_; }

	static constexpr bool is_NVIDIA(driver_vendor vendor) { return vendor == driver_vendor::NVIDIA || vendor == driver_vendor::NVK; }
	static constexpr bool is_AMD(driver_vendor vendor) { return vendor == driver_vendor::AMD || vendor == driver_vendor::RADV; }
	static constexpr bool is_INTEL(driver_vendor vendor) { return vendor == driver_vendor::INTEL || vendor == driver_vendor::ANV; }

	/// Adreno, either driver. Turnip and the proprietary stack differ in
	/// extension support but share the same tiler architecture, so most tuning
	/// applies to both -- gate on the specific vendor only where a driver bug is
	/// involved, not where the hardware is.
	static inline bool is_ADRENO(driver_vendor vendor) { return vendor == driver_vendor::ADRENO || vendor == driver_vendor::TURNIP; }

	/// Mali, proprietary or Panfrost.
	static inline bool is_MALI(driver_vendor vendor) { return vendor == driver_vendor::ARM_MALI || vendor == driver_vendor::PANVK; }

	/// Any tile-based mobile GPU. These share the properties that matter for RSX
	/// emulation: tile memory instead of a wide bus, expensive render-target
	/// reloads, and no free framebuffer readback.
	static inline bool is_MOBILE(driver_vendor vendor)
	{
		return is_ADRENO(vendor) || is_MALI(vendor) ||
		       vendor == driver_vendor::POWERVR || vendor == driver_vendor::XCLIPSE ||
		       vendor == driver_vendor::BROADCOM || vendor == driver_vendor::VERISILICON ||
		       vendor == driver_vendor::V3DV;
	}

	// Mobile drivers whose compiler takes shaders with half floats. Others report the feature and then refuse
	// every pipeline. The versions are the oldest ones seen working; each vendor numbers its own way.
	constexpr bool has_working_native_fp16(driver_vendor vendor, u32 driver_version)
	{
		switch (vendor)
		{
		case driver_vendor::TURNIP: return true;
		case driver_vendor::ADRENO: return driver_version >= ((512u << 22) | (676u << 12) | 53u); // 512.676.53
		case driver_vendor::ARM_MALI: return driver_version >= (40u << 22);                       // r40p0
		default: return false;
		}
	}

	// The shader that interprets every RSX program at once is too much for the compiler of ARM's own driver: it
	// crashes, and the whole app with it. Seen on r40p0 (Mali-G57), three seconds into any game.
	constexpr bool can_compile_shader_interpreter(driver_vendor vendor)
	{
		return vendor != driver_vendor::ARM_MALI;
	}

	// ARM's own driver takes cull mode, depth test and the like as dynamic state, and the GPU then hangs in the middle
	// of an ordinary pass: Red Dead Redemption on r40p0 (Mali-G57) lost the device after one to four minutes
	// in most runs. With the same state in the pipelines it never did.
	constexpr bool has_working_extended_dynamic_state(driver_vendor vendor)
	{
		return vendor != driver_vendor::ARM_MALI;
	}

	// Without VK_EXT_conditional_rendering the vertex shader can read the occlusion result itself. That takes a
	// buffer that is filled, with barriers, before the draws. Each barrier ends a render pass, which costs a tiler
	// more than the draws it saves, and MoltenVK cannot build the buffer at all. The draws are then simply done.
	constexpr bool can_emulate_conditional_rendering(driver_vendor vendor)
	{
		return is_AMD(vendor) || is_NVIDIA(vendor) || is_INTEL(vendor) || vendor == driver_vendor::DOZEN || vendor == driver_vendor::LAVAPIPE;
	}
}
