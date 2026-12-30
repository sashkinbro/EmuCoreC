// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

#include "util/types.hpp"

#include <charconv>
#include <mutex>
#include <shared_mutex>
#include <string>
#include <string_view>
#include <unordered_map>

// Compiled SPU programs are kept on disk, and call functions of the core by name. Which name is which function was
// only known to the code generator, so each start of a game went through all of it again, 16 000 programs for The Last
// of Us, just to give LLVM the names for code that was already there.
//
// This list goes with the objects: the names they use, and how far into the library of the core each one is. The
// library moves in memory from start to start, what is in it does not: the folder of the objects belongs to one build
// of it.
class spu_object_links
{
	mutable std::shared_mutex m_mutex;
	std::unordered_map<std::string, u64> m_offsets;

	// Two addresses under one name: whoever uses it goes the long way
	static constexpr u64 ambiguous = umax;

	// Returns whether the list has changed
	bool put(std::string name, u64 offset)
	{
		const auto [found, added] = m_offsets.try_emplace(std::move(name), offset);

		if (added)
		{
			return true;
		}

		if (found->second == offset || found->second == ambiguous)
		{
			return false;
		}

		found->second = ambiguous;
		return true;
	}

public:
	// Lines of "<offset, hex> <name>". A line cut off at the end, by a full disk or an app that was closed, is left out.
	void load(std::string_view text)
	{
		std::lock_guard lock(m_mutex);

		for (usz end; (end = text.find('\n')) != umax; text.remove_prefix(end + 1))
		{
			const std::string_view line = text.substr(0, end);
			const usz space = line.find(' ');
			u64 offset = 0;

			if (space == umax || space + 1 == line.size())
			{
				continue;
			}

			if (const auto [last, error] = std::from_chars(line.data(), line.data() + space, offset, 16); error != std::errc() || last != line.data() + space)
			{
				continue;
			}

			put(std::string(line.substr(space + 1)), offset);
		}
	}

	// Returns the line to add to the file, empty if it has the name already
	std::string add(std::string_view name, u64 offset)
	{
		std::string key(name);
		{
			std::shared_lock lock(m_mutex);

			if (const auto found = m_offsets.find(key); found != m_offsets.end() && (found->second == offset || found->second == ambiguous))
			{
				return {};
			}
		}

		std::lock_guard lock(m_mutex);

		if (!put(key, offset))
		{
			return {};
		}

		char number[16];
		return std::string(number, std::to_chars(number, number + sizeof(number), offset, 16).ptr) + ' ' + key + '\n';
	}

	bool find(const std::string& name, u64& offset) const
	{
		std::shared_lock lock(m_mutex);
		const auto found = m_offsets.find(name);

		if (found == m_offsets.end() || found->second == ambiguous)
		{
			return false;
		}

		offset = found->second;
		return true;
	}
};
