// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include <gtest/gtest.h>
#include "Emu/CPU/CPUVectorPasses.h"

#pragma warning(push, 0)
#include <llvm/Analysis/AliasAnalysis.h>
#include <llvm/Analysis/CGSCCPassManager.h>
#include <llvm/Analysis/LoopAnalysisManager.h>
#include <llvm/AsmParser/Parser.h>
#include <llvm/IR/LegacyPassManager.h>
#include <llvm/IR/Module.h>
#include <llvm/IR/PassManager.h>
#include <llvm/IR/Verifier.h>
#include <llvm/MC/TargetRegistry.h>
#include <llvm/Passes/PassBuilder.h>
#include <llvm/Support/SourceMgr.h>
#include <llvm/Support/TargetSelect.h>
#include <llvm/Support/raw_ostream.h>
#include <llvm/Target/TargetMachine.h>
#include <llvm/Transforms/InstCombine/InstCombine.h>
#include <llvm/Transforms/Scalar/EarlyCSE.h>
#pragma warning(pop)

#include <memory>
#include <string>

using namespace llvm;

namespace
{
	struct compiled
	{
		unsigned stores = 0;
		unsigned loads = 0;
		unsigned tables = 0;
		unsigned instructions = 0;
		std::string code;
	};

	// The SPU pipeline in short: the usual passes, then ours, then AArch64 code
	compiled compile(std::string body, bool ours = true)
	{
		static const std::string head = R"(
target triple = "aarch64-linux-android"
declare <16 x i8> @llvm.aarch64.neon.tbl1.v16i8(<16 x i8>, <16 x i8>)
declare void @other(ptr)
!0 = distinct !{!0}
!1 = distinct !{!1, !0}
!2 = distinct !{!2, !0}
!3 = !{!1}
!4 = !{!2}
)";
		const auto replace = [&](const std::string& from, const std::string& to)
		{
			for (size_t at = 0; (at = body.find(from, at)) != std::string::npos; at += to.size())
			{
				body.replace(at, from.size(), to);
			}
		};

		// What the recompiler emits to reverse a vector
		std::string mask = "<16 x i8> <";

		for (int i = 15; i >= 0; i--)
		{
			mask += "i8 " + std::to_string(i) + (i ? ", " : ">)");
		}

		replace("REVERSE(", "call <16 x i8> @llvm.aarch64.neon.tbl1.v16i8(<16 x i8> ");
		replace(" ESREVER", ", " + mask);

		static const bool ready = []
		{
			LLVMInitializeAArch64TargetInfo();
			LLVMInitializeAArch64Target();
			LLVMInitializeAArch64TargetMC();
			LLVMInitializeAArch64AsmPrinter();
			return true;
		}();
		(void)ready;

		compiled result;
		LLVMContext context;
		SMDiagnostic error;
		auto module = parseAssemblyString(head + body, error, context);

		if (!module)
		{
			ADD_FAILURE() << error.getMessage().str() << "\n" << error.getLineContents().str();
			return result;
		}

		LoopAnalysisManager lam;
		FunctionAnalysisManager fam;
		CGSCCAnalysisManager cgam;
		ModuleAnalysisManager mam;
		PassBuilder pb;
		pb.registerModuleAnalyses(mam);
		pb.registerCGSCCAnalyses(cgam);
		pb.registerFunctionAnalyses(fam);
		pb.registerLoopAnalyses(lam);
		pb.crossRegisterProxies(lam, fam, cgam, mam);

		Function& f = *module->getFunction("f");
		FunctionPassManager fpm;
		fpm.addPass(EarlyCSEPass(true));
		fpm.addPass(InstCombinePass());
		fpm.run(f, fam);

		if (ours)
		{
			result.stores = ecc::jit::narrow_element_stores(f, fam.getResult<AAManager>(f));
			result.loads = ecc::jit::narrow_element_loads(f);
			result.tables = ecc::jit::reverse_with_table(f);
		}

		std::string log;
		raw_string_ostream out(log);
		EXPECT_FALSE(verifyModule(*module, &out)) << log;

		std::string message;
		const Triple triple("aarch64-linux-android");
		const auto* target = TargetRegistry::lookupTarget(triple, message);
		std::unique_ptr<TargetMachine> machine(target->createTargetMachine(triple, "cortex-a78", "", {}, Reloc::Static, CodeModel::Small, CodeGenOptLevel::Aggressive));
		module->setDataLayout(machine->createDataLayout());

		SmallString<4096> assembly;
		raw_svector_ostream stream(assembly);
		legacy::PassManager codegen;
		machine->addPassesToEmitFile(codegen, stream, nullptr, CodeGenFileType::AssemblyFile);
		codegen.run(*module);
		result.code = assembly.str().str();

		SmallVector<StringRef, 64> lines;
		StringRef(result.code).split(lines, '\n');
		bool inside = false;

		for (StringRef line : lines)
		{
			inside |= line.starts_with("f:");
			inside &= !line.starts_with(".Lfunc_end");
			line = line.trim();
			result.instructions += inside && !line.empty() && !line.starts_with(".") && !line.starts_with("//") && !line.contains(':') && line != "ret";
		}

		return result;
	}

	// lqd, cwd, shufb, stqd: how an SPU writes one word
	const std::string s_store_word = R"(
define void @f(ptr %ls, i32 %a, i32 %v) {
  %q = and i32 %a, 262128
  %z = zext i32 %q to i64
  %p = getelementptr i8, ptr %ls, i64 %z
  %l = load <16 x i8>, ptr %p, align 1
  %r = REVERSE(%l ESREVER
  %w = bitcast <16 x i8> %r to <4 x i32>
  %n = xor i32 %a, -1
  %s = lshr i32 %n, 2
  %i = and i32 %s, 3
  %e = insertelement <4 x i32> %w, i32 %v, i32 %i
  %b = bitcast <4 x i32> %e to <16 x i8>
  %o = REVERSE(%b ESREVER
  MIDDLE
  store <16 x i8> %o, ptr %p, align 1
  ret void
}
)";

	std::string with(std::string text, const std::string& middle)
	{
		return text.replace(text.find("MIDDLE"), 6, middle);
	}
}

TEST(VectorPasses, OneWordIsOneStore)
{
	const auto before = compile(with(s_store_word, ""), false);
	const auto after = compile(with(s_store_word, ""));

	EXPECT_EQ(after.stores, 1u);
	EXPECT_GT(before.instructions, 9u) << before.code;
	// Four guest instructions
	EXPECT_LE(after.instructions, 6u) << after.code;
	EXPECT_EQ(after.code.find("ldr\tq"), std::string::npos) << after.code;
}

TEST(VectorPasses, AWriteInBetweenKeepsTheVectorStore)
{
	EXPECT_EQ(compile(with(s_store_word, "call void @other(ptr %ls)")).stores, 0u);
	EXPECT_EQ(compile(with(s_store_word, "store i32 0, ptr %ls")).stores, 0u);
}

TEST(VectorPasses, AWriteToTheContextDoesNotMatter)
{
	std::string text = with(s_store_word, "store i32 0, ptr %ctx, !alias.scope !3, !noalias !4");
	text.replace(text.find("ptr %ls, i32"), 12, "ptr %ls, ptr %ctx, i32");
	const std::string store = "store <16 x i8> %o, ptr %p, align 1";
	text.replace(text.find(store), store.size(), store + ", !alias.scope !4, !noalias !3");
	EXPECT_EQ(compile(text).stores, 1u);
}

TEST(VectorPasses, AnotherAddressKeepsTheVectorStore)
{
	std::string text = with(s_store_word, "%p2 = getelementptr i8, ptr %p, i64 16");
	const std::string store = "%o, ptr %p,";
	text.replace(text.find(store), store.size(), "%o, ptr %p2,");
	EXPECT_EQ(compile(text).stores, 0u);
}

TEST(VectorPasses, TheElementLandsWhereTheVectorPutsIt)
{
	// Every element of every size, against the byte it has in guest memory
	for (int bytes : {1, 2, 4, 8})
	{
		const int lanes = 16 / bytes;

		for (int lane = 0; lane < lanes; lane++)
		{
			const std::string type = "<" + std::to_string(lanes) + " x i" + std::to_string(bytes * 8) + ">";
			const std::string item = "i" + std::to_string(bytes * 8);
			const auto result = compile("define void @f(ptr %p, " + item + " %v) {\n"
				"  %l = load <16 x i8>, ptr %p, align 1\n  %r = REVERSE(%l ESREVER\n"
				"  %w = bitcast <16 x i8> %r to " + type + "\n"
				"  %e = insertelement " + type + " %w, " + item + " %v, i32 " + std::to_string(lane) + "\n"
				"  %b = bitcast " + type + " %e to <16 x i8>\n  %o = REVERSE(%b ESREVER\n"
				"  store <16 x i8> %o, ptr %p, align 1\n  ret void\n}\n");

			const int offset = 16 - (lane + 1) * bytes;
			const std::string place = offset ? "[x0, #" + std::to_string(offset) + "]" : "[x0]";

			EXPECT_EQ(result.stores, 1u) << type << lane;
			EXPECT_NE(result.code.find(place), std::string::npos) << type << lane << result.code;
			EXPECT_LE(result.instructions, bytes == 1 ? 1u : 3u) << result.code;
		}
	}
}

TEST(VectorPasses, AnAddressIsReadAsOneWord)
{
	const std::string text = R"(
define i32 @f(ptr %p) {
  %l = load <16 x i8>, ptr %p, align 1
  %r = REVERSE(%l ESREVER
  %w = bitcast <16 x i8> %r to <4 x i32>
  %e = extractelement <4 x i32> %w, i32 3
  store i32 0, ptr %p
  ret i32 %e
}
)";
	const auto result = compile(text);
	EXPECT_EQ(result.loads, 1u);
	// ldr and rev, the write itself and a move to the return register
	EXPECT_LE(result.instructions, 4u) << result.code;
	EXPECT_LT(result.code.find("ldr\tw"), result.code.find("str\twzr")) << "read after the write\n" << result.code;
}

namespace
{
	// lvx, vadduwm, stvx again and again
	std::string add_words(int count)
	{
		std::string text = "define void @f(ptr %p, <4 x i32> %a) {\n";

		for (int i = 0; i < count; i++)
		{
			std::string line = R"(
  %pN = getelementptr i8, ptr %p, i64 OFFSET
  %lN = load volatile <16 x i8>, ptr %pN, align 16
  %rN = REVERSE(%lN ESREVER
  %wN = bitcast <16 x i8> %rN to <4 x i32>
  %sN = add <4 x i32> %wN, %a
  %bN = bitcast <4 x i32> %sN to <16 x i8>
  %oN = REVERSE(%bN ESREVER
  store volatile <16 x i8> %oN, ptr %pN, align 16
)";
			for (size_t at; (at = line.find("OFFSET")) != std::string::npos;)
			{
				line.replace(at, 6, std::to_string(i * 16));
			}

			for (size_t at = 0; (at = line.find('N', at)) != std::string::npos; at++)
			{
				// Not the names of the two macros
				if (at && std::string("plrwsbo").find(line[at - 1]) != std::string::npos)
				{
					line.replace(at, 1, std::to_string(i));
				}
			}

			text += line;
		}

		return text + "  ret void\n}\n";
	}
}

TEST(VectorPasses, ReversalsShareATable)
{
	const auto result = compile(add_words(4));
	EXPECT_EQ(result.tables, 8u);
	EXPECT_EQ(result.code.find("rev64"), std::string::npos) << result.code;
	// Twelve guest instructions: ldr, tbl, add, tbl, str for three of them, and the table
	EXPECT_LE(result.instructions, 4 * 5 + 2u) << result.code;
}

TEST(VectorPasses, ATableIsNotLoadedForOneUse)
{
	const auto result = compile(add_words(1));
	EXPECT_EQ(result.tables, 0u);
	EXPECT_EQ(result.code.find("adrp"), std::string::npos) << result.code;
}

TEST(VectorPasses, ACopyDoesNotReverse)
{
	const auto result = compile(R"(
define void @f(ptr %p, ptr %q) {
  %l = load volatile <16 x i8>, ptr %p, align 16
  %r = shufflevector <16 x i8> %l, <16 x i8> poison, <16 x i32> <i32 15, i32 14, i32 13, i32 12, i32 11, i32 10, i32 9, i32 8, i32 7, i32 6, i32 5, i32 4, i32 3, i32 2, i32 1, i32 0>
  %w = bitcast <16 x i8> %r to <4 x i32>
  %b = bitcast <4 x i32> %w to <16 x i8>
  %o = shufflevector <16 x i8> %b, <16 x i8> poison, <16 x i32> <i32 15, i32 14, i32 13, i32 12, i32 11, i32 10, i32 9, i32 8, i32 7, i32 6, i32 5, i32 4, i32 3, i32 2, i32 1, i32 0>
  store volatile <16 x i8> %o, ptr %q, align 16
  ret void
}
)");
	EXPECT_EQ(result.instructions, 2u) << result.code;
}
