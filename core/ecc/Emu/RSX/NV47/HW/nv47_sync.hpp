// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include <util/types.hpp>
#include "Emu/RSX/RSXThread.h"
#include "Emu/RSX/Host/MM.h"
#include "util/event_trace.hpp"

#include "context_accessors.define.h"

namespace rsx
{
	namespace util
	{
		template <bool FlushDMA, bool FlushPipe>
		static void write_gcm_label(context* ctx, u32 type, u32 address, u32 data)
		{
			// Ensure atomic seq-cst memory ordering for FIFO GET updates
			atomic_fence_seq_cst();
			ecc::event_trace::add(ecc::event_trace::kind::label, address, 0, data);

			const bool is_flip_sema = (address == (ctx->fw.label_addr + 0x10) || address == (RSX(ctx)->device_addr + 0x30));
			if (!is_flip_sema)
			{
				if (auto& display = RSX(ctx)->display_ctrl(); display.has_flip_event() || display.has_flip_request(display_engine::flip_request::emu_requested))
				{
					RSX(ctx)->fifo_ctrl->watch_put_from_label();
				}

				// First, queue the GPU work. If it flushes the queue for us, the following routines will be faster.
				const bool handled = RSX(ctx)->get_backend_config().supports_host_gpu_labels && RSX(ctx)->renderer()->release_GCM_label(type, address, data);

				if (vm::_ref<RsxSemaphore>(address) == data && !RSX(ctx)->zcull().has_deferred_labels())
				{
					// It's a no-op to write the same value (although there is a delay in real-hw so it's more accurate to allow GPU label in this case)
					// There is no possible way for the guest to know that the label has been processed so we can skip MM sync here.
					return;
				}

				if constexpr (FlushDMA || FlushPipe)
				{
					if constexpr (FlushDMA)
					{
						// Release op must be acoompanied by MM flush.
						// FlushPipe implicitly does a MM flush but FlushDMA does not. Trigger the flush here
						rsx::mm_flush();

						// If the backend handled the request, this call will basically be a NOP.
						// run_here: this is a FIFO method, outside command submission, so the RSX
						// thread may run the queued copies itself rather than wait for the
						// offloader to wake (see dma_manager::sync).
						g_fxo->get<rsx::dma_manager>().sync(true);
					}

					if constexpr (FlushPipe)
					{
						// Syncronization point, may be associated with memory changes without actually changing addresses
						ctx->graphics_state |= rsx::pipeline_state::fragment_program_needs_rehash;

						if (!handled)
						{
							// Everything sync() does except the wait for the reports: the label follows them instead
							RSX(ctx)->eng_interrupt_mask.clear(rsx::pipe_flush_interrupt);
							rsx::mm_flush();
							ctx->graphics_state |= rsx::pipeline_state::fragment_constants_dirty;

							if (RSX(ctx)->zcull().defer_label(RSX(ctx), address, data))
							{
								return;
							}
						}

						// Manually flush the pipeline.
						// It is possible to stream report writes using the host GPU, but that generates too much submit traffic.
						RSX(ctx)->sync();
					}
				}

				if (RSX(ctx)->zcull().has_deferred_labels())
				{
					// Labels become visible in order
					if (!handled && RSX(ctx)->zcull().defer_label(RSX(ctx), address, data))
					{
						return;
					}

					RSX(ctx)->zcull().sync(RSX(ctx));
				}

				if (handled)
				{
					// Backend will handle it, nothing to write.
					return;
				}
			}

			vm::write<atomic_t<RsxSemaphore>>(address, data);
		}
	}
}

#include "context_accessors.undef.h"
