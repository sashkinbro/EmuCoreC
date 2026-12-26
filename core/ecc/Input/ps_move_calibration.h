// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "ps_move_handler.h"

bool psmove_parse_calibration(const reports::ps_move_calibration_blob& calibration, ps_move_device& device);
