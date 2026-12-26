// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "NullGSRender.h"

#include "Emu/system_config.h"
#include "Emu/RSX/Core/RSXRendererFactory.h"

NullGSRender::NullGSRender(rsx::context* ctx, rsx::display_output* output) noexcept
	: render_backend(ctx, output)
{
}

void NullGSRender::on_init()
{
	create_frame_context();
}

void NullGSRender::on_shutdown()
{
	destroy_frame_context();
}

std::string NullGSRender::configured_logical_id() const
{
	return (rsx::resolve_render_backend_type(g_cfg.video.renderer) == video_renderer::null)
		? "Null"
		: "";
}

bool NullGSRender::present_frame(const rsx::display_flip_info_t&)
{
	if (m_frame)
	{
		m_frame->flip(m_context);
	}

	return false;
}
