// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "AudioBackend.h"
#include "Emu/IdManager.h"
#include "Emu//Cell/Modules/cellAudioOut.h"
#include "util/simd.hpp"
#include <cstring>
#include <cmath>

AudioBackend::AudioBackend() {}

void AudioBackend::SetWriteCallback(std::function<u32(u32 /* byte_cnt */, void* /* buffer */)> cb)
{
	std::lock_guard lock(m_cb_mutex);
	m_write_callback = cb;
}

void AudioBackend::SetStateCallback(std::function<void(AudioStateEvent)> cb)
{
	std::lock_guard lock(m_state_cb_mutex);
	m_state_callback = cb;
}

/*
 * Helper methods
 */
u32 AudioBackend::get_sampling_rate() const
{
	return static_cast<std::underlying_type_t<decltype(m_sampling_rate)>>(m_sampling_rate);
}

u32 AudioBackend::get_sample_size() const
{
	return static_cast<std::underlying_type_t<decltype(m_sample_size)>>(m_sample_size);
}

u32 AudioBackend::get_channels() const
{
	return m_channels;
}

audio_channel_layout AudioBackend::get_channel_layout() const
{
	return m_layout;
}

bool AudioBackend::get_convert_to_s16() const
{
	return m_sample_size == AudioSampleSize::S16;
}

void AudioBackend::convert_to_s16(u32 cnt, const f32* src, void* dst)
{
	u32 i = 0;

#ifdef ARCH_ARM64
	for (; i + 8 <= cnt; i += 8)
	{
		// src and dst may be the same buffer: read both halves first. The conversions saturate.
		const int32x4_t lo = vcvtq_s32_f32(vmulq_n_f32(vld1q_f32(src + i + 0), 32768.5f));
		const int32x4_t hi = vcvtq_s32_f32(vmulq_n_f32(vld1q_f32(src + i + 4), 32768.5f));
		vst1q_s16(static_cast<s16*>(dst) + i, vqmovn_high_s32(vqmovn_s32(lo), hi));
	}
#endif

	for (; i < cnt; i++)
	{
		static_cast<s16*>(dst)[i] = static_cast<s16>(std::clamp(src[i] * 32768.5f, -32768.0f, 32767.0f));
	}
}

f32 AudioBackend::apply_volume(const VolumeParam& param, u32 sample_cnt, const f32* src, f32* dst)
{
	ensure(param.ch_cnt > 1 && param.ch_cnt % 2 == 0); // Tends to produce faster code

	// Fast path when no volume change is needed
	if (param.current_volume == param.target_volume)
	{
		apply_volume_static(param.target_volume, sample_cnt, src, dst);
		return param.target_volume;
	}

	const f32 vol_incr = (param.target_volume - param.initial_volume) / (VOLUME_CHANGE_DURATION * param.freq);
	f32 crnt_vol = param.current_volume;
	u32 sample_idx = 0;

	// Use epsilon for float comparison to avoid infinite loops
	constexpr f32 epsilon = 1e-6f;

	if (vol_incr >= 0)
	{
		for (sample_idx = 0; sample_idx < sample_cnt && (param.target_volume - crnt_vol) > epsilon; sample_idx += param.ch_cnt)
		{
			crnt_vol = std::min(crnt_vol + vol_incr, param.target_volume);

			for (u32 i = 0; i < param.ch_cnt; i++)
			{
				dst[sample_idx + i] = src[sample_idx + i] * crnt_vol;
			}
		}
	}
	else
	{
		for (sample_idx = 0; sample_idx < sample_cnt && (crnt_vol - param.target_volume) > epsilon; sample_idx += param.ch_cnt)
		{
			crnt_vol = std::max(crnt_vol + vol_incr, param.target_volume);

			for (u32 i = 0; i < param.ch_cnt; i++)
			{
				dst[sample_idx + i] = src[sample_idx + i] * crnt_vol;
			}
		}
	}

	if (sample_cnt > sample_idx)
	{
		apply_volume_static(param.target_volume, sample_cnt - sample_idx, &src[sample_idx], &dst[sample_idx]);
	}

	return crnt_vol;
}

void AudioBackend::apply_volume_static(f32 vol, u32 sample_cnt, const f32* src, f32* dst)
{
	// Improved volume application with better precision
	if (vol == 1.0f)
	{
		// Fast path for unity gain - no multiplication needed
		if (src != dst)
		{
			std::memcpy(dst, src, sample_cnt * sizeof(f32));
		}
		return;
	}

	if (vol == 0.0f)
	{
		// Fast path for mute
		std::memset(dst, 0, sample_cnt * sizeof(f32));
		return;
	}

	// Process samples with improved precision
	for (u32 i = 0; i < sample_cnt; i++)
	{
		dst[i] = src[i] * vol;
	}
}

void AudioBackend::normalize(u32 sample_cnt, const f32* src, f32* dst)
{
	// Samples up to the knee pass unchanged. Above it the curve bends towards 1 without a step in value or
	// slope: with x = (|s| - knee) / (1 - knee), the output is knee + (1 - knee) * x / (1 + x).
	constexpr f32 knee = 0.95f;
	constexpr f32 room = 1.0f - knee;

	u32 i = 0;

#ifdef ARCH_ARM64
	const float32x4_t v_knee = vdupq_n_f32(knee);
	const float32x4_t v_room = vdupq_n_f32(room);

	for (; i + 4 <= sample_cnt; i += 4)
	{
		const float32x4_t sample = vld1q_f32(src + i);
		const uint32x4_t over = vcagtq_f32(sample, v_knee);

		if (!vmaxvq_u32(over)) [[likely]]
		{
			vst1q_f32(dst + i, sample);
			continue;
		}

		// (1 - knee) * x / (1 + x) = room * e / (room + e), e = |s| - knee
		const float32x4_t excess = vsubq_f32(vabsq_f32(sample), v_knee);
		const float32x4_t bent = vaddq_f32(v_knee, vdivq_f32(vmulq_f32(v_room, excess), vaddq_f32(v_room, excess)));
		const float32x4_t with_sign = vbslq_f32(vdupq_n_u32(0x8000'0000u), sample, bent);
		vst1q_f32(dst + i, vbslq_f32(over, with_sign, sample));
	}
#endif

	for (; i < sample_cnt; i++)
	{
		const f32 sample = src[i];
		const f32 excess = std::abs(sample) - knee;

		dst[i] = excess > 0.0f ? std::copysign(knee + room * excess / (room + excess), sample) : sample;
	}
}

std::pair<AudioChannelCnt, AudioChannelCnt> AudioBackend::get_channel_count_and_downmixer(u32 device_index)
{
	audio_out_configuration& audio_out_cfg = g_fxo->get<audio_out_configuration>();
	std::lock_guard lock(audio_out_cfg.mtx);
	const audio_out_configuration::audio_out& out = ::at32(audio_out_cfg.out, device_index);
	return out.get_channel_count_and_downmixer();
}

AudioChannelCnt AudioBackend::get_max_channel_count(u32 device_index)
{
	audio_out_configuration& audio_out_cfg = g_fxo->get<audio_out_configuration>();
	std::lock_guard lock(audio_out_cfg.mtx);
	const audio_out_configuration::audio_out& out = ::at32(audio_out_cfg.out, device_index);

	AudioChannelCnt count = AudioChannelCnt::STEREO;

	for (const CellAudioOutSoundMode& mode : out.sound_modes)
	{
		switch (mode.channel)
		{
		case 6:
			count = AudioChannelCnt::SURROUND_5_1;
			break;
		case 8:
			return AudioChannelCnt::SURROUND_7_1; // Max possible count. So let's return immediately.
		default:
			break;
		}
	}

	return count;
}

u32 AudioBackend::default_layout_channel_count(audio_channel_layout layout)
{
	switch (layout)
	{
	case audio_channel_layout::mono: return 1;
	case audio_channel_layout::stereo: return 2;
	case audio_channel_layout::stereo_lfe: return 3;
	case audio_channel_layout::quadraphonic: return 4;
	case audio_channel_layout::quadraphonic_lfe: return 5;
	case audio_channel_layout::surround_5_1: return 6;
	case audio_channel_layout::surround_7_1: return 8;
	default: fmt::throw_exception("Unsupported layout %d", static_cast<u32>(layout));
	}
}

u32 AudioBackend::layout_channel_count(u32 channels, audio_channel_layout layout)
{
	if (channels == 0)
	{
		fmt::throw_exception("Unsupported channel count");
	}

	return std::min(channels, default_layout_channel_count(layout));
}

audio_channel_layout AudioBackend::default_layout(u32 channels)
{
	switch (channels)
	{
	case 1: return audio_channel_layout::mono;
	case 2: return audio_channel_layout::stereo;
	case 3: return audio_channel_layout::stereo_lfe;
	case 4: return audio_channel_layout::quadraphonic;
	case 5: return audio_channel_layout::quadraphonic_lfe;
	case 6: return audio_channel_layout::surround_5_1;
	case 7: return audio_channel_layout::surround_5_1;
	case 8: return audio_channel_layout::surround_7_1;
	default: return audio_channel_layout::stereo;
	}
}

void AudioBackend::setup_channel_layout(u32 input_channel_count, u32 output_channel_count, audio_channel_layout layout, logs::channel& log)
{
	const u32 channels = std::min(input_channel_count, output_channel_count);

	if (layout != audio_channel_layout::automatic && output_channel_count > input_channel_count)
	{
		log.warning("Mixing from %d to %d channels is not implemented. Falling back to automatic layout.", input_channel_count, output_channel_count);
		layout = audio_channel_layout::automatic;
	}

	if (layout != audio_channel_layout::automatic && channels < default_layout_channel_count(layout))
	{
		log.warning("Can't use layout %s with %d channels. Falling back to automatic layout.", layout, channels);
		layout = audio_channel_layout::automatic;
	}

	m_layout = layout == audio_channel_layout::automatic ? default_layout(channels) : layout;
	m_channels = layout_channel_count(channels, m_layout);
}
