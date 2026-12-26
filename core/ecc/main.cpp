// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "stdafx.h"
#include "ecc.h"

LOG_CHANNEL(sys_log, "SYS");

int main(int argc, char** argv)
{
	const int exit_code = run_ecc(argc, argv);
	sys_log.notice("ECC terminated with exit code %d", exit_code);
	return exit_code;
}
