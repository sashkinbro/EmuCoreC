// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

#include <QListWidget>
#include <vector>

class cpu_thread;
class CPUDisAsm;

class call_stack_list : public QListWidget
{
	Q_OBJECT

public:
	explicit call_stack_list(QWidget* parent);

protected:
	void mouseDoubleClickEvent(QMouseEvent* ev) override;

Q_SIGNALS:
	void RequestShowAddress(u32 addr, bool select_addr = true, bool force = false);
public Q_SLOTS:
	void HandleUpdate(const std::vector<std::pair<u32, u32>>& call_stack);

private Q_SLOTS:
	void ShowItemAddress();

private:
	void keyPressEvent(QKeyEvent* event) override;
};
