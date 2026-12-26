// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"
#include "Emu/Io/MouseHandler.h"

#include <QWindow>
#include <QMouseEvent>
#include <QWheelEvent>

namespace cfg
{
	class string;
}

class basic_mouse_handler final : public MouseHandlerBase, public QObject
{
	using MouseHandlerBase::MouseHandlerBase;

public:
	void Init(const u32 max_connect) override;

	void SetTargetWindow(QWindow* target);
	void Key(QKeyEvent* event, bool pressed);
	void MouseButton(QMouseEvent* event, bool pressed);
	void MouseScroll(QWheelEvent* event);
	void MouseMove(QMouseEvent* event);
	void MouseMove(const QPoint& e_pos);

	bool eventFilter(QObject* obj, QEvent* ev) override;
private:
	void reload_config();
	bool get_mouse_lock_state() const;

	struct mouse_button
	{
		int code = Qt::MouseButton::NoButton;
		bool is_key = false;
	};
	static mouse_button get_mouse_button(const cfg::string& button);

	QWindow* m_target = nullptr;
	std::map<u8, mouse_button> m_buttons;
};
