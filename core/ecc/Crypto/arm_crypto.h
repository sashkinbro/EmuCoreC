// ECC - EmuCoreC Core. PlayStation 3 emulation for Android.
// SPDX-License-Identifier: GPL-2.0-only
// Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.

#pragma once

// AES, SHA-1 and SHA-256 with the ARMv8 cryptography instructions. The library is built for a
// baseline without them, so each function carries its own target and the callers ask the CPU first.

#if defined(__aarch64__) && (defined(__ANDROID__) || defined(__linux__))
#define ECC_ARM_CRYPTO 1

#include <arm_neon.h>
#include <asm/hwcap.h>
#include <sys/auxv.h>
#include <cstddef>
#include <cstdint>

namespace arm_crypto
{
	inline bool has_aes()
	{
		static const bool s_has = (getauxval(AT_HWCAP) & HWCAP_AES) != 0;
		return s_has;
	}

	inline bool has_sha1()
	{
		static const bool s_has = (getauxval(AT_HWCAP) & HWCAP_SHA1) != 0;
		return s_has;
	}

	inline bool has_sha256()
	{
		static const bool s_has = (getauxval(AT_HWCAP) & HWCAP_SHA2) != 0;
		return s_has;
	}

// The round keys are those of aes_setkey_enc/dec. The decryption schedule there is already the one
// of the equivalent inverse cipher, which is what AESD + AESIMC need.
#define ECC_AES_TARGET __attribute__((target("aes")))

	struct aes_keys
	{
		uint8x16_t k[15];
		int nr;
	};

	inline void load_keys(aes_keys& keys, const uint32_t* rk, int nr)
	{
		keys.nr = nr;

		for (int i = 0; i <= nr; i++)
		{
			keys.k[i] = vld1q_u8(reinterpret_cast<const uint8_t*>(rk + i * 4));
		}
	}

	template <int Blocks>
	ECC_AES_TARGET inline void encrypt(uint8x16_t (&b)[Blocks], const aes_keys& keys)
	{
		for (int i = 0; i < keys.nr - 1; i++)
		{
			const uint8x16_t k = keys.k[i];

			for (int n = 0; n < Blocks; n++)
			{
				b[n] = vaesmcq_u8(vaeseq_u8(b[n], k));
			}
		}

		for (int n = 0; n < Blocks; n++)
		{
			b[n] = veorq_u8(vaeseq_u8(b[n], keys.k[keys.nr - 1]), keys.k[keys.nr]);
		}
	}

	template <int Blocks>
	ECC_AES_TARGET inline void decrypt(uint8x16_t (&b)[Blocks], const aes_keys& keys)
	{
		for (int i = 0; i < keys.nr - 1; i++)
		{
			const uint8x16_t k = keys.k[i];

			for (int n = 0; n < Blocks; n++)
			{
				b[n] = vaesimcq_u8(vaesdq_u8(b[n], k));
			}
		}

		for (int n = 0; n < Blocks; n++)
		{
			b[n] = veorq_u8(vaesdq_u8(b[n], keys.k[keys.nr - 1]), keys.k[keys.nr]);
		}
	}

	ECC_AES_TARGET inline void aes_ecb(const uint32_t* rk, int nr, bool is_encrypt, const uint8_t* input, uint8_t* output)
	{
		aes_keys keys;
		load_keys(keys, rk, nr);
		uint8x16_t b[1] = {vld1q_u8(input)};

		if (is_encrypt)
		{
			encrypt(b, keys);
		}
		else
		{
			decrypt(b, keys);
		}

		vst1q_u8(output, b[0]);
	}

	// Whole blocks only. input may be output.
	ECC_AES_TARGET inline void aes_cbc(const uint32_t* rk, int nr, bool is_encrypt, size_t blocks, uint8_t* iv, const uint8_t* input, uint8_t* output)
	{
		aes_keys keys;
		load_keys(keys, rk, nr);
		uint8x16_t prev = vld1q_u8(iv);

		if (is_encrypt)
		{
			for (; blocks; blocks--, input += 16, output += 16)
			{
				uint8x16_t b[1] = {veorq_u8(vld1q_u8(input), prev)};
				encrypt(b, keys);
				prev = b[0];
				vst1q_u8(output, prev);
			}

			vst1q_u8(iv, prev);
			return;
		}

		for (; blocks >= 8; blocks -= 8, input += 128, output += 128)
		{
			uint8x16_t in[8];
			uint8x16_t b[8];

			for (int n = 0; n < 8; n++)
			{
				in[n] = vld1q_u8(input + n * 16);
				b[n] = in[n];
			}

			decrypt(b, keys);

			vst1q_u8(output, veorq_u8(b[0], prev));

			for (int n = 1; n < 8; n++)
			{
				vst1q_u8(output + n * 16, veorq_u8(b[n], in[n - 1]));
			}

			prev = in[7];
		}

		for (; blocks; blocks--, input += 16, output += 16)
		{
			const uint8x16_t in = vld1q_u8(input);
			uint8x16_t b[1] = {in};
			decrypt(b, keys);
			vst1q_u8(output, veorq_u8(b[0], prev));
			prev = in;
		}

		vst1q_u8(iv, prev);
	}

	// Whole blocks only, big-endian counter. Leaves the counter after the last block, as the C code does.
	ECC_AES_TARGET inline void aes_ctr(const uint32_t* rk, int nr, size_t blocks, uint8_t* counter, const uint8_t* input, uint8_t* output)
	{
		aes_keys keys;
		load_keys(keys, rk, nr);

		uint64_t hi, lo;
		__builtin_memcpy(&hi, counter, 8);
		__builtin_memcpy(&lo, counter + 8, 8);
		hi = __builtin_bswap64(hi);
		lo = __builtin_bswap64(lo);

		const auto next = [&]() -> uint8x16_t
		{
			const uint64x2_t value = vcombine_u64(vcreate_u64(__builtin_bswap64(hi)), vcreate_u64(__builtin_bswap64(lo)));
			hi += (++lo == 0);
			return vreinterpretq_u8_u64(value);
		};

		for (; blocks >= 8; blocks -= 8, input += 128, output += 128)
		{
			uint8x16_t b[8];

			for (auto& block : b)
			{
				block = next();
			}

			encrypt(b, keys);

			for (int n = 0; n < 8; n++)
			{
				vst1q_u8(output + n * 16, veorq_u8(vld1q_u8(input + n * 16), b[n]));
			}
		}

		for (; blocks; blocks--, input += 16, output += 16)
		{
			uint8x16_t b[1] = {next()};
			encrypt(b, keys);
			vst1q_u8(output, veorq_u8(vld1q_u8(input), b[0]));
		}

		hi = __builtin_bswap64(hi);
		lo = __builtin_bswap64(lo);
		__builtin_memcpy(counter, &hi, 8);
		__builtin_memcpy(counter + 8, &lo, 8);
	}

#undef ECC_AES_TARGET

	__attribute__((target("sha2"))) inline void sha1_block(uint32_t state[5], const uint8_t* data)
	{
		const uint32x4_t k[4] = {vdupq_n_u32(0x5a827999), vdupq_n_u32(0x6ed9eba1), vdupq_n_u32(0x8f1bbcdc), vdupq_n_u32(0xca62c1d6)};

		uint32x4_t abcd = vld1q_u32(state);
		const uint32x4_t abcd0 = abcd;
		uint32_t e = state[4];

		uint32x4_t w[4];

		for (int i = 0; i < 4; i++)
		{
			w[i] = vreinterpretq_u32_u8(vrev32q_u8(vld1q_u8(data + i * 16)));
		}

		for (int i = 0; i < 20; i++)
		{
			const uint32x4_t wk = vaddq_u32(w[i & 3], k[i / 5]);
			const uint32_t next_e = vsha1h_u32(vgetq_lane_u32(abcd, 0));

			if (i < 5)
			{
				abcd = vsha1cq_u32(abcd, e, wk);
			}
			else if (i >= 10 && i < 15)
			{
				abcd = vsha1mq_u32(abcd, e, wk);
			}
			else
			{
				abcd = vsha1pq_u32(abcd, e, wk);
			}

			e = next_e;
			w[i & 3] = vsha1su1q_u32(vsha1su0q_u32(w[i & 3], w[(i + 1) & 3], w[(i + 2) & 3]), w[(i + 3) & 3]);
		}

		vst1q_u32(state, vaddq_u32(abcd, abcd0));
		state[4] += e;
	}

	__attribute__((target("sha2"))) inline void sha256_block(uint32_t state[8], const uint8_t* data, const uint32_t* k)
	{
		uint32x4_t s0 = vld1q_u32(state);
		uint32x4_t s1 = vld1q_u32(state + 4);
		const uint32x4_t s0_in = s0;
		const uint32x4_t s1_in = s1;

		uint32x4_t w[4];

		for (int i = 0; i < 4; i++)
		{
			w[i] = vreinterpretq_u32_u8(vrev32q_u8(vld1q_u8(data + i * 16)));
		}

		for (int i = 0; i < 16; i++)
		{
			const uint32x4_t wk = vaddq_u32(w[i & 3], vld1q_u32(k + i * 4));
			const uint32x4_t prev = s0;
			s0 = vsha256hq_u32(s0, s1, wk);
			s1 = vsha256h2q_u32(s1, prev, wk);
			w[i & 3] = vsha256su1q_u32(vsha256su0q_u32(w[i & 3], w[(i + 1) & 3]), w[(i + 2) & 3], w[(i + 3) & 3]);
		}

		vst1q_u32(state, vaddq_u32(s0, s0_in));
		vst1q_u32(state + 4, vaddq_u32(s1, s1_in));
	}
}
#endif
