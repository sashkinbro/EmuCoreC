// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

// operator new and delete for this library, with a per-thread cache of small blocks in front of the system
// allocator. LLVM allocates and frees small objects all the time, on many threads at once, and Android's
// allocator takes a lock and checks a checksum for each: over a tenth of the time to compile a game.
//
// Every block still comes from malloc on its own, so blocks can move between threads, and memory from malloc
// or for free is fine too. Blocks beyond a thread's share go back to the system at once.

#include <cstddef>
#include <cstdlib>
#include <malloc.h>
#include <new>
#include <pthread.h>
#include <utility>

namespace
{
	constexpr std::size_t step = 16;
	constexpr std::size_t class_count = 32;              // Blocks up to 512 bytes
	constexpr std::size_t class_bytes = 32 * 1024;       // Kept per class and thread at most

	struct block
	{
		block* next;
	};

	struct block_cache
	{
		block* head[class_count + 1];
		unsigned room[class_count + 1];
		bool ready;
		bool closed;
	};

	constinit thread_local block_cache t_cache{};

	void close_cache(void* arg)
	{
		// Destructors that run after this one use the system allocator directly
		auto& cache = *static_cast<block_cache*>(arg);
		cache.closed = true;

		for (std::size_t i = 1; i <= class_count; i++)
		{
			cache.room[i] = 0;

			for (block* b = cache.head[i]; b;)
			{
				std::free(std::exchange(b, b->next));
			}

			cache.head[i] = nullptr;
		}
	}

	[[gnu::noinline]] bool open_cache(block_cache& cache)
	{
		if (cache.closed || cache.ready)
		{
			return false;
		}

		static const pthread_key_t s_key = []
		{
			pthread_key_t key{};
			return pthread_key_create(&key, close_cache) == 0 ? key : pthread_key_t(-1);
		}();

		if (s_key == pthread_key_t(-1) || pthread_setspecific(s_key, &cache) != 0)
		{
			cache.closed = true;
			return false;
		}

		for (std::size_t i = 1; i <= class_count; i++)
		{
			cache.room[i] = static_cast<unsigned>(class_bytes / (i * step));
		}

		cache.ready = true;
		return true;
	}

	[[gnu::noinline]] void* allocate_system(std::size_t size)
	{
		while (true)
		{
			if (void* p = std::malloc(size))
			{
				return p;
			}

			if (const auto handler = std::get_new_handler())
			{
				handler();
				continue;
			}

			throw std::bad_alloc();
		}
	}
}

void* operator new(std::size_t size)
{
	const std::size_t index = (size + step - 1) / step;

	if (index - 1 < class_count) [[likely]]
	{
		auto& cache = t_cache;

		if (block* b = cache.head[index]) [[likely]]
		{
			cache.head[index] = b->next;
			cache.room[index]++;
			return b;
		}

		// Whole classes only, so that the block can be reused for any size of its class
		return allocate_system(index * step);
	}

	return allocate_system(size ? size : 1);
}

void operator delete(void* p) noexcept
{
	if (!p)
	{
		return;
	}

	// Asked from the block itself: a block of another library may be smaller than its class
	if (const std::size_t index = malloc_usable_size(p) / step; index - 1 < class_count)
	{
		auto& cache = t_cache;

		if (cache.room[index] || (open_cache(cache) && cache.room[index])) [[likely]]
		{
			cache.room[index]--;
			auto* b = static_cast<block*>(p);
			b->next = cache.head[index];
			cache.head[index] = b;
			return;
		}
	}

	std::free(p);
}

void operator delete(void* p, std::size_t) noexcept
{
	operator delete(p);
}
