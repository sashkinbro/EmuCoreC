#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

"""PS3 Big-Endian GIM decoder (.GIM1.00\\0PSP with BE chunks).

Supports all pixel formats observed in PS3 4.93 dev_flash RCOs and 01.p3t:
- pfmt 3: RGBA8888 (32 bpp)
- pfmt 8: DXT1 (4 bpp)
- pfmt 9: DXT3 (8 bpp)
- pfmt 10: DXT5 (8 bpp)
"""
from __future__ import annotations

import struct
from pathlib import Path
from PIL import Image


def _rgb565_to_rgb888(c: int) -> tuple[int, int, int]:
    r = (c >> 11) & 0x1F
    g = (c >> 5) & 0x3F
    b = c & 0x1F
    return (
        (r << 3) | (r >> 2),
        (g << 2) | (g >> 4),
        (b << 3) | (b >> 2),
    )


def _decode_dxt_block_color(c0: int, c1: int, idx_bits: int, is_dxt1: bool) -> list[tuple[int, int, int, int]]:
    r0, g0, b0 = _rgb565_to_rgb888(c0)
    r1, g1, b1 = _rgb565_to_rgb888(c1)
    if c0 > c1 or not is_dxt1:
        pal = [
            (r0, g0, b0, 255),
            (r1, g1, b1, 255),
            ((2 * r0 + r1) // 3, (2 * g0 + g1) // 3, (2 * b0 + b1) // 3, 255),
            ((r0 + 2 * r1) // 3, (g0 + 2 * g1) // 3, (b0 + 2 * b1) // 3, 255),
        ]
    else:
        pal = [
            (r0, g0, b0, 255),
            (r1, g1, b1, 255),
            ((r0 + r1) // 2, (g0 + g1) // 2, (b0 + b1) // 2, 255),
            (0, 0, 0, 0),
        ]
    return [pal[(idx_bits >> (i * 2)) & 3] for i in range(16)]


def _decode_dxt1(src: bytes, w: int, h: int) -> bytearray:
    out = bytearray(w * h * 4)
    bw = (w + 3) // 4
    bh = (h + 3) // 4
    pos = 0
    for by in range(bh):
        for bx in range(bw):
            if pos + 8 > len(src):
                return out
            c0, c1, idx = struct.unpack_from("<HHI", src, pos)
            pos += 8
            px = _decode_dxt_block_color(c0, c1, idx, True)
            for py in range(4):
                yy = by * 4 + py
                if yy >= h:
                    break
                for pxx in range(4):
                    xx = bx * 4 + pxx
                    if xx >= w:
                        break
                    r, g, b, a = px[py * 4 + pxx]
                    di = (yy * w + xx) * 4
                    out[di:di + 4] = bytes((r, g, b, a))
    return out


def _decode_dxt3(src: bytes, w: int, h: int) -> bytearray:
    out = bytearray(w * h * 4)
    bw = (w + 3) // 4
    bh = (h + 3) // 4
    pos = 0
    for by in range(bh):
        for bx in range(bw):
            if pos + 16 > len(src):
                return out
            alpha_bits = int.from_bytes(src[pos:pos + 8], "little")
            c0, c1, idx = struct.unpack_from("<HHI", src, pos + 8)
            pos += 16
            px = _decode_dxt_block_color(c0, c1, idx, False)
            for py in range(4):
                yy = by * 4 + py
                if yy >= h:
                    break
                for pxx in range(4):
                    xx = bx * 4 + pxx
                    if xx >= w:
                        break
                    pi = py * 4 + pxx
                    r, g, b, _ = px[pi]
                    a4 = (alpha_bits >> (pi * 4)) & 0xF
                    a = (a4 << 4) | a4
                    di = (yy * w + xx) * 4
                    out[di:di + 4] = bytes((r, g, b, a))
    return out


def _decode_dxt5(src: bytes, w: int, h: int) -> bytearray:
    out = bytearray(w * h * 4)
    bw = (w + 3) // 4
    bh = (h + 3) // 4
    pos = 0
    for by in range(bh):
        for bx in range(bw):
            if pos + 16 > len(src):
                return out
            a0 = src[pos]
            a1 = src[pos + 1]
            abits = int.from_bytes(src[pos + 2:pos + 8], "little")
            if a0 > a1:
                apal = [
                    a0, a1,
                    (6 * a0 + 1 * a1) // 7,
                    (5 * a0 + 2 * a1) // 7,
                    (4 * a0 + 3 * a1) // 7,
                    (3 * a0 + 4 * a1) // 7,
                    (2 * a0 + 5 * a1) // 7,
                    (1 * a0 + 6 * a1) // 7,
                ]
            else:
                apal = [
                    a0, a1,
                    (4 * a0 + 1 * a1) // 5,
                    (3 * a0 + 2 * a1) // 5,
                    (2 * a0 + 3 * a1) // 5,
                    (1 * a0 + 4 * a1) // 5,
                    0, 255,
                ]
            c0, c1, idx = struct.unpack_from("<HHI", src, pos + 8)
            pos += 16
            px = _decode_dxt_block_color(c0, c1, idx, False)
            for py in range(4):
                yy = by * 4 + py
                if yy >= h:
                    break
                for pxx in range(4):
                    xx = bx * 4 + pxx
                    if xx >= w:
                        break
                    pi = py * 4 + pxx
                    r, g, b, _ = px[pi]
                    a = apal[(abits >> (pi * 3)) & 7]
                    di = (yy * w + xx) * 4
                    out[di:di + 4] = bytes((r, g, b, a))
    return out


def decode_gim(data: bytes) -> Image.Image:
    if data[:4] != b".GIM" and data[:4] != b"MIG.":
        raise ValueError(f"Not a GIM file: {data[:12]!r}")
    pos = 16
    end = len(data)
    while pos + 16 <= end:
        bid_be, _, _bsize_be, bnext_be, bdata_be = struct.unpack_from(">HHIII", data, pos)
        bid_le, _, _bsize_le, bnext_le, bdata_le = struct.unpack_from("<HHIII", data, pos)
        if bid_be in (2, 3, 4, 5, 0xFF):
            bid, bnext, bdata, endian = bid_be, bnext_be, bdata_be, ">"
        else:
            bid, bnext, bdata, endian = bid_le, bnext_le, bdata_le, "<"
        if bid in (2, 3):
            pos += bdata
            continue
        if bid == 4:
            dh = pos + bdata
            # Verified PS3 BE GIM image header (0x40 bytes):
            # 0x00 hdr_sz(2), 0x02 ref(2), 0x04 pfmt(2), 0x06 order(2),
            # 0x08 width(2), 0x0A height(2), 0x0C bpp(2), 0x0E pitch_align(2),
            # 0x10 height_align(2), 0x12 dim_count(2), 0x14 reserved(4),
            # 0x18 offsets_off(4), 0x1C pixels_off(4), 0x20 pixels_end(4)
            hdr_sz, _ref, pfmt, order, w, h, bpp, pitch_align, height_align = struct.unpack_from(
                endian + "HHHHHHHHH", data, dh
            )
            pixels_off = struct.unpack_from(endian + "I", data, dh + 0x1C)[0]
            px_start = dh + pixels_off
            if pfmt == 3:  # RGBA8888 (32 bpp)
                pitch = (w * bpp + 7) // 8
                if pitch_align > 0:
                    pitch = ((pitch + pitch_align - 1) // pitch_align) * pitch_align
                out = bytearray(w * h * 4)
                for y in range(h):
                    row = data[px_start + y * pitch: px_start + y * pitch + w * 4]
                    out[y * w * 4: y * w * 4 + len(row)] = row
                return Image.frombytes("RGBA", (w, h), bytes(out))
            elif pfmt == 8:  # DXT1 (4 bpp)
                px = _decode_dxt1(data[px_start:], w, h)
                return Image.frombytes("RGBA", (w, h), bytes(px))
            elif pfmt == 9:  # DXT3 (8 bpp)
                px = _decode_dxt3(data[px_start:], w, h)
                return Image.frombytes("RGBA", (w, h), bytes(px))
            elif pfmt == 10:  # DXT5 (8 bpp)
                px = _decode_dxt5(data[px_start:], w, h)
                return Image.frombytes("RGBA", (w, h), bytes(px))
            else:
                raise ValueError(f"Unsupported GIM pfmt={pfmt} bpp={bpp} order={order} ({w}x{h})")
        if bnext == 0:
            break
        pos += bnext
    raise ValueError("No image block found in GIM")


def decode_gim_raw_hdr_check(data: bytes, label: str = "") -> None:
    pos = 16
    while pos + 16 <= len(data):
        bid, _, bsz, bnext, bdata = struct.unpack_from(">HHIII", data, pos)
        if bid in (2, 3):
            pos += bdata
            continue
        if bid == 4:
            dh = pos + bdata
            print(f"{label}: block@{pos:#x} bsz={bsz:#x} dh={dh:#x} hdr={data[dh:dh+0x40].hex()}")
            return
        if bnext == 0:
            break
        pos += bnext
