// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "Emu/Io/usb_device.h"

class usb_device_topshotfearmaster: public usb_device_emulated
{
public:
	usb_device_topshotfearmaster(u32 controller_index, const std::array<u8, 7>& location);
	~usb_device_topshotfearmaster();

	void control_transfer(u8 bmRequestType, u8 bRequest, u16 wValue, u16 wIndex, u16 wLength, u32 buf_size, u8* buf, UsbTransfer* transfer) override;
	void interrupt_transfer(u32 buf_size, u8* buf, u32 endpoint, UsbTransfer* transfer) override;

private:
	u32 m_controller_index;
	u8 m_mode;
};
