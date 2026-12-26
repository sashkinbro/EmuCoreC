#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

"""PS3 P3T (P3TF theme container) parser & extractor.

Extracts all icons, pointers, and metadata from dev_flash/vsh/resource/theme/01.p3t.
"""
from __future__ import annotations

import struct
import zlib
from pathlib import Path


def parse_p3t(data: bytes) -> dict[str, bytes]:
    if data[:4] != b"P3TF":
        raise ValueError(f"Not a P3TF file: {data[:4]!r}")
    (
        _magic, _ver,
        tree_off, tree_sz,
        id_off, id_sz,
        _hash_off, _hash_sz,
        str_off, str_sz,
        _flt_off, _flt_sz,
        file_off, file_sz,
    ) = struct.unpack_from(">4sIIIIIIIIIIIII", data, 0)

    def cstr(buf: bytes, off: int) -> str:
        end = buf.find(b"\x00", off)
        return buf[off:end if end >= 0 else len(buf)].decode("utf-8", errors="replace")

    # Walk the tree directly to capture element names, id attributes, and file blobs
    out: dict[str, bytes] = {}
    id_map: dict[int, str] = {}
    pos = 0
    while pos + 4 < id_sz:
        elem_off = struct.unpack_from(">I", data, id_off + pos)[0]
        pos += 4
        end = data.find(b"\x00", id_off + pos, id_off + id_sz)
        if end < 0:
            break
        name = data[id_off + pos:end].decode("utf-8", errors="replace")
        pos = end - id_off + 1
        id_map[elem_off] = name

    def walk(rel_off: int) -> None:
        if rel_off == 0xFFFFFFFF or rel_off + 0x1C > tree_sz:
            return
        abs_off = tree_off + rel_off
        _name_off, attr_cnt, _parent, _prev, next_s, first_c, _last_c = struct.unpack_from(">IIIIIII", data, abs_off)
        aoff = abs_off + 0x1C
        elem_id = id_map.get(rel_off, f"elem_{rel_off:#x}")
        file_rel = None
        file_len = None
        for _ in range(attr_cnt):
            if aoff + 16 > tree_off + tree_sz:
                break
            _an, atype, aval, asz = struct.unpack_from(">IIII", data, aoff)
            aoff += 16
            if atype == 6:  # file reference in PS3 CXML/QRCF/P3TF
                file_rel = aval
                file_len = asz
        if file_rel is not None and file_len is not None and file_len > 0:
            blob = data[file_off + file_rel: file_off + file_rel + file_len]
            if blob[:2] in (b"\x78\xda", b"\x78\x9c", b"\x78\x01"):
                try:
                    blob = zlib.decompress(blob)
                except zlib.error:
                    pass
            out[elem_id] = blob
        c = first_c
        while c != 0xFFFFFFFF:
            walk(c)
            if c + 0x14 > tree_sz:
                break
            c = struct.unpack_from(">I", data, tree_off + c + 0x10)[0]

    walk(0)
    return out


if __name__ == "__main__":
    p3t = Path(r"P:\AndroidStudioProjects\EmuCoreC\native-ui\firmware\dev_flash\dev_flash\vsh\resource\theme\01.p3t")
    entries = parse_p3t(p3t.read_bytes())
    print(f"01.p3t: {len(entries)} file entries")
    for k in sorted(entries):
        v = entries[k]
        print(f"  {k:40s} len={len(v):7d} sig={v[:12]!r}")
