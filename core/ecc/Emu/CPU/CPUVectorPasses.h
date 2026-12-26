// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

namespace llvm
{
	class AAResults;
	class Function;
}

// Rewrites of finished IR for guests that keep vectors in the opposite byte order of the host.
// Everything here depends on LLVM alone and is tested on the PC, see core/ecc/tests/host.
namespace ecc::jit
{
	// Writing one element of a vector in memory: load, reverse, insert, reverse and store become one
	// store of the element. Returns the number of vector stores that are gone.
	unsigned narrow_element_stores(llvm::Function& f, llvm::AAResults& aa);

	// Reading single elements only: they are taken from memory order directly, and from memory itself
	// if there is just one. Returns the number of vector reversals that are gone.
	unsigned narrow_element_loads(llvm::Function& f);

	// AArch64 reverses 16 bytes with two instructions, or with one and a constant that takes two to
	// load. Must run after InstCombine, which undoes it. Also drops reversals that cancel out.
	unsigned reverse_with_table(llvm::Function& f);
}
