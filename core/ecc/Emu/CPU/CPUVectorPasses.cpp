// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#include "CPUVectorPasses.h"

#ifdef _MSC_VER
#pragma warning(push, 0)
#else
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wall"
#pragma GCC diagnostic ignored "-Wextra"
#pragma GCC diagnostic ignored "-Wold-style-cast"
#pragma GCC diagnostic ignored "-Wunused-parameter"
#pragma GCC diagnostic ignored "-Wstrict-aliasing"
#pragma GCC diagnostic ignored "-Wredundant-decls"
#endif
#include <llvm/Analysis/AliasAnalysis.h>
#include <llvm/IR/Constants.h>
#include <llvm/IR/Function.h>
#include <llvm/IR/IRBuilder.h>
#include <llvm/IR/Instructions.h>
#include <llvm/IR/IntrinsicInst.h>
#include <llvm/IR/IntrinsicsAArch64.h>
#include <llvm/IR/PatternMatch.h>
#include <llvm/IR/ValueHandle.h>
#include <llvm/Transforms/Utils/Local.h>
#ifdef _MSC_VER
#pragma warning(pop)
#else
#pragma GCC diagnostic pop
#endif

#include <cstdint>
#include <vector>

namespace ecc::jit
{
	using namespace llvm;

	// The vector that is reversed byte by byte, or null
	static Value* match_reverse(Value* v)
	{
		auto* shuffle = dyn_cast<ShuffleVectorInst>(v);

		if (!shuffle || !shuffle->getType()->getElementType()->isIntegerTy(8))
		{
			return nullptr;
		}

		const auto mask = shuffle->getShuffleMask();

		if (mask.size() != 16 || shuffle->getOperand(0)->getType() != shuffle->getType())
		{
			return nullptr;
		}

		for (int i = 0; i < 16; i++)
		{
			// InstCombine forgets the lanes that nobody reads
			if (mask[i] != PoisonMaskElem && mask[i] != 15 - i)
			{
				return nullptr;
			}
		}

		return shuffle->getOperand(0);
	}

	// Looks through casts and reversals
	static Value* peel(Value* v, bool& reversed)
	{
		while (true)
		{
			if (auto* cast = dyn_cast<BitCastInst>(v); cast && cast->getSrcTy()->isVectorTy())
			{
				v = cast->getOperand(0);
			}
			else if (Value* source = match_reverse(v))
			{
				v = source;
				reversed = !reversed;
			}
			else
			{
				return v;
			}
		}
	}

	// lanes - 1 - index, for an index that is in range
	static Value* mirror_index(IRBuilder<>& ir, Value* index, unsigned lanes)
	{
		using namespace PatternMatch;

		const std::uint64_t last = lanes - 1;
		Value* x = nullptr;
		const APInt* shift = nullptr;

		if (match(index, m_And(m_LShr(m_Not(m_Value(x)), m_APInt(shift)), m_SpecificInt(last))))
		{
			return ir.CreateAnd(ir.CreateLShr(x, ConstantInt::get(x->getType(), *shift)), last);
		}

		if (match(index, m_And(m_Not(m_Value(x)), m_SpecificInt(last))))
		{
			return ir.CreateAnd(x, last);
		}

		if (match(index, m_Xor(m_Value(x), m_SpecificInt(last))))
		{
			return ir.CreateAnd(x, last);
		}

		return ir.CreateXor(ir.CreateAnd(index, last), last);
	}

	static bool narrow_store(StoreInst* store, AAResults& aa)
	{
		if (!store->isSimple())
		{
			return false;
		}

		// Elements that are written, the last one first
		SmallVector<InsertElementInst*, 4> inserts;
		SmallVector<bool, 4> orders;
		bool reversed = false;
		bool constant_index = false;
		Value* v = peel(store->getValueOperand(), reversed);

		while (auto* insert = dyn_cast<InsertElementInst>(v))
		{
			const auto* type = cast<FixedVectorType>(insert->getType());
			const unsigned bits = type->getElementType()->getPrimitiveSizeInBits();

			if (bits < 8 || bits * type->getNumElements() != 128)
			{
				return false;
			}

			constant_index |= isa<Constant>(insert->getOperand(2));
			inserts.push_back(insert);
			orders.push_back(reversed);
			v = peel(insert->getOperand(0), reversed);
		}

		// Placing an element in a register costs one instruction if its place is known, several otherwise
		if (inserts.empty() || inserts.size() > (constant_index ? 1u : 3u) || reversed)
		{
			return false;
		}

		auto* load = dyn_cast<LoadInst>(v);

		if (!load || !load->isSimple() || load->getParent() != store->getParent() ||
			load->getPointerOperand() != store->getPointerOperand() ||
			load->getType()->getPrimitiveSizeInBits() != 128)
		{
			return false;
		}

		// The rest of the vector must still be what is in memory
		const auto location = MemoryLocation::get(store);

		for (auto it = std::next(load->getIterator()); &*it != store; ++it)
		{
			if (it == load->getParent()->end())
			{
				return false;
			}

			if (it->mayWriteToMemory() && isModSet(aa.getModRefInfo(&*it, location)))
			{
				return false;
			}
		}

		IRBuilder<> ir(store);

		for (unsigned i = inserts.size(); i--;)
		{
			auto* insert = inserts[i];
			const unsigned lanes = cast<FixedVectorType>(insert->getType())->getNumElements();
			const unsigned bytes = 16 / lanes;

			Value* element = insert->getOperand(1);
			Value* index = insert->getOperand(2);

			element = ir.CreateBitCast(element, ir.getIntNTy(bytes * 8));

			if (orders[i])
			{
				index = mirror_index(ir, index, lanes);

				if (bytes > 1)
				{
					element = ir.CreateUnaryIntrinsic(Intrinsic::bswap, element);
				}
			}
			else
			{
				index = ir.CreateAnd(index, lanes - 1);
			}

			index = ir.CreateMul(ir.CreateZExtOrTrunc(index, ir.getInt64Ty()), ir.getInt64(bytes), "", true, true);

			auto* narrow = ir.CreateAlignedStore(element, ir.CreatePtrAdd(store->getPointerOperand(), index), Align(1));
			narrow->setMetadata(LLVMContext::MD_alias_scope, store->getMetadata(LLVMContext::MD_alias_scope));
			narrow->setMetadata(LLVMContext::MD_noalias, store->getMetadata(LLVMContext::MD_noalias));
		}

		Value* old = store->getValueOperand();
		store->eraseFromParent();
		RecursivelyDeleteTriviallyDeadInstructions(old);
		return true;
	}

	unsigned narrow_element_stores(Function& f, AAResults& aa)
	{
		std::vector<StoreInst*> stores;

		for (auto& bb : f)
		{
			for (auto& inst : bb)
			{
				if (auto* store = dyn_cast<StoreInst>(&inst); store && store->getValueOperand()->getType()->isVectorTy())
				{
					stores.push_back(store);
				}
			}
		}

		unsigned count = 0;

		for (auto* store : stores)
		{
			count += narrow_store(store, aa);
		}

		return count;
	}

	unsigned narrow_element_loads(Function& f)
	{
		std::vector<ShuffleVectorInst*> reversals;

		for (auto& bb : f)
		{
			for (auto& inst : bb)
			{
				if (match_reverse(&inst))
				{
					reversals.push_back(cast<ShuffleVectorInst>(&inst));
				}
			}
		}

		unsigned count = 0;

		for (auto* reversal : reversals)
		{
			SmallVector<ExtractElementInst*, 8> extracts;
			SmallVector<Instruction*, 8> casts;
			SmallVector<Instruction*, 8> queue{reversal};
			bool only_extracts = true;

			while (!queue.empty() && only_extracts)
			{
				auto* source = queue.pop_back_val();

				for (User* user : source->users())
				{
					if (auto* cast = dyn_cast<BitCastInst>(user); cast && cast->getDestTy()->isVectorTy())
					{
						casts.push_back(cast);
						queue.push_back(cast);
					}
					else if (auto* extract = dyn_cast<ExtractElementInst>(user);
						extract && isa<ConstantInt>(extract->getIndexOperand()) && extract->getType()->getPrimitiveSizeInBits() >= 8)
					{
						extracts.push_back(extract);
					}
					else
					{
						only_extracts = false;
						break;
					}
				}
			}

			if (!only_extracts || extracts.empty())
			{
				continue;
			}

			Value* source = reversal->getOperand(0);
			auto* load = dyn_cast<LoadInst>(source);
			const bool from_memory = load && load->isSimple() && load->hasOneUse() && extracts.size() == 1;

			for (auto* extract : extracts)
			{
				const auto* type = cast<FixedVectorType>(extract->getVectorOperandType());
				const unsigned lanes = type->getNumElements();
				const unsigned bits = 128 / lanes;
				const std::uint64_t index = cast<ConstantInt>(extract->getIndexOperand())->getZExtValue();

				if (index >= lanes)
				{
					continue;
				}

				const std::uint64_t mirrored = lanes - 1 - index;
				Value* element = nullptr;

				if (from_memory)
				{
					// In place of the vector load: something may write there before the element is used
					IRBuilder<> ir(load);
					auto* narrow = ir.CreateAlignedLoad(ir.getIntNTy(bits), ir.CreatePtrAdd(load->getPointerOperand(), ir.getInt64(mirrored * bits / 8)), Align(1));
					narrow->setMetadata(LLVMContext::MD_alias_scope, load->getMetadata(LLVMContext::MD_alias_scope));
					narrow->setMetadata(LLVMContext::MD_noalias, load->getMetadata(LLVMContext::MD_noalias));
					element = narrow;
				}
				else
				{
					IRBuilder<> ir(extract);
					element = ir.CreateExtractElement(ir.CreateBitCast(source, FixedVectorType::get(ir.getIntNTy(bits), lanes)), mirrored);
				}

				IRBuilder<> ir(extract);

				if (bits > 8)
				{
					element = ir.CreateUnaryIntrinsic(Intrinsic::bswap, element);
				}

				extract->replaceAllUsesWith(ir.CreateBitCast(element, extract->getType()));
				extract->eraseFromParent();
			}

			while (!casts.empty())
			{
				if (auto* cast = casts.pop_back_val(); cast->use_empty())
				{
					cast->eraseFromParent();
				}
			}

			if (reversal->use_empty())
			{
				RecursivelyDeleteTriviallyDeadInstructions(reversal);
				count++;
			}
		}

		return count;
	}

	unsigned reverse_with_table(Function& f)
	{
		std::vector<WeakVH> reversals;
		std::vector<Instruction*> copies;

		for (auto& bb : f)
		{
			for (auto& inst : bb)
			{
				if (Value* source = match_reverse(&inst))
				{
					// A copy from memory to memory
					bool reversed = true;

					if (Value* base = peel(source, reversed); !reversed && base->getType()->getPrimitiveSizeInBits() == 128)
					{
						inst.replaceAllUsesWith(IRBuilder<>(&inst).CreateBitCast(base, inst.getType()));
						copies.push_back(&inst);
						continue;
					}

					reversals.push_back(&inst);
				}
			}
		}

		for (auto* copy : copies)
		{
			RecursivelyDeleteTriviallyDeadInstructions(copy);
		}

		llvm::erase_if(reversals, [](const WeakVH& reversal) { return !reversal; });

		if (reversals.size() < 3)
		{
			return 0;
		}

		SmallVector<std::uint8_t, 16> mask;

		for (int i = 15; i >= 0; i--)
		{
			mask.push_back(static_cast<std::uint8_t>(i));
		}

		auto* indices = ConstantDataVector::get(f.getContext(), mask);

		for (auto& handle : reversals)
		{
			auto* reversal = cast<Instruction>(handle);
			IRBuilder<> ir(reversal);
			auto* result = ir.CreateIntrinsic(Intrinsic::aarch64_neon_tbl1, {reversal->getType()}, {reversal->getOperand(0), indices});
			reversal->replaceAllUsesWith(result);
			reversal->eraseFromParent();
		}

		return reversals.size();
	}
}
