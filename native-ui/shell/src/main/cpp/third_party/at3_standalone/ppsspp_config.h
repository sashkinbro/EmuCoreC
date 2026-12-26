#pragma once

#define PPSSPP_ARCH_X86 0
#define PPSSPP_ARCH_AMD64 0
#define PPSSPP_ARCH_SSE2 0
#if defined(__aarch64__)
#define PPSSPP_ARCH_ARM64 1
#define PPSSPP_ARCH_ARM_NEON 1
#else
#define PPSSPP_ARCH_ARM64 0
#define PPSSPP_ARCH_ARM_NEON 0
#endif

#define PPSSPP_ARCH(x) PPSSPP_ARCH_##x
