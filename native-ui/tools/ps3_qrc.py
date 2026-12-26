#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

"""PS3 QRC (QRCC/QRCF) parser and extractor.

Handles both zlib-compressed QRCC and raw QRCF containers used in
dev_flash/vsh/resource/qgl/*.qrc (lines.qrc, icons.qrc, icontex.qrc, etc.).
"""
from __future__ import annotations

import struct
import zlib
from dataclasses import dataclass
from pathlib import Path


@dataclass
class QrcEntry:
    name: str
    data: bytes
    raw_offset: int
    raw_size: int
    codec: int  # 0=raw, 1=zlib (usually indicated by src attribute)


def _read_cstr(buf: bytes, offset: int) -> str:
    end = buf.find(b"\x00", offset)
    if end < 0:
        end = len(buf)
    return buf[offset:end].decode("utf-8", errors="replace")


def parse_qrc(data: bytes) -> dict[str, bytes]:
    if data[:4] == b"QRCC":
        _uncomp_sz = struct.unpack_from(">I", data, 4)[0]
        data = zlib.decompress(data[8:])
    if data[:4] != b"QRCF":
        raise ValueError(f"Not a QRCF container: {data[:4]!r}")

    (
        _magic,
        _ver,
        tree_off,
        tree_sz,
        id_off,
        id_sz,
        _hash_off,
        _hash_sz,
        str_off,
        _str_sz,
        _flt_off,
        _flt_sz,
        file_off,
        _file_sz,
    ) = struct.unpack_from(">4sIIIIIIIIIIIII", data, 0)

    # Walk id table: pairs of (uint32 element_offset, cstring name)
    entries: dict[str, bytes] = {}
    pos = 0
    while pos + 4 < id_sz:
        elem_off = struct.unpack_from(">I", data, id_off + pos)[0]
        pos += 4
        name_end = data.find(b"\x00", id_off + pos, id_off + id_sz)
        if name_end < 0:
            break
        name = data[id_off + pos:name_end].decode("utf-8", errors="replace")
        pos = name_end - id_off + 1

        if elem_off >= tree_sz:
            continue
        abs_elem = tree_off + elem_off
        _name_off, attr_count, _parent, _prev, _next, _first_c, _last_c = struct.unpack_from(">IIIIIII", data, abs_elem)
        # Element header is 28 bytes (0x1c) followed by attr_count * 16 bytes
        aoff = abs_elem + 0x1c
        # Actually check QRCF element layout:
        # name_off(4), attr_count(4), parent(4), prev(4), next(4), first_c(4), last_c(4) = 28 bytes
        # Each attr: name_off(4), type(4), val(4), size(4)
        file_rel = None
        file_len = None
        uncomp_len = None
        comp_flag = 0
        for _ in range(attr_count):
            if aoff + 16 > len(data):
                break
            aname_off, atype, aval, asize = struct.unpack_from(">IIII", data, aoff)
            aoff += 16
            aname = _read_cstr(data, str_off + aname_off) if str_off + aname_off < len(data) else ""
            if atype == 5 or atype == 6 or (asize > 0 and aval + asize <= len(data) - file_off):
                # File reference: type 5 in CXML
                if file_rel is None:
                    file_rel = aval
                    file_len = asize
            elif atype == 1:
                if aname == "codec" or comp_flag == 0:
                    pass
        if file_rel is None or file_len is None:
            continue
        blob = data[file_off + file_rel:file_off + file_rel + file_len]
        if blob[:2] in (b"\x78\xda", b"\x78\x9c", b"\x78\x01"):
            try:
                blob = zlib.decompress(blob)
            except zlib.error:
                pass
        entries[name] = blob

    return entries


def parse_qrc_raw_dump(data: bytes, max_show: int = 100) -> list[tuple[str, int, int, int, int]]:
    """Diagnostic dump of all elements and their raw attributes in a QRCF."""
    if data[:4] == b"QRCC":
        data = zlib.decompress(data[8:])
    (
        _magic, _ver, tree_off, tree_sz, id_off, id_sz,
        _hash_off, _hash_sz, str_off, str_sz, _flt_off, _flt_sz,
        file_off, file_sz,
    ) = struct.unpack_from(">4sIIIIIIIIIIIII", data, 0)
    print(f"str_sz={str_sz} file_off={file_off:#x} file_sz={file_sz:#x}")
    # Inspect element 0, 1, 2
    out = []
    pos = 0
    while pos + 4 < id_sz and len(out) < max_show:
        elem_off = struct.unpack_from(">I", data, id_off + pos)[0]
        pos += 4
        name_end = data.find(b"\x00", id_off + pos, id_off + id_sz)
        if name_end < 0:
            break
        name = data[id_off + pos:name_end].decode("utf-8", errors="replace")
        pos = name_end - id_off + 1
        abs_elem = tree_off + elem_off
        hdr = struct.unpack_from(">IIIIIII", data, abs_elem)
        # In QRCF, element header is 0x1c bytes; check attrs right after
        aoff = abs_elem + 0x1c
        # Check if 0x1c or 0x20
        attrs = []
        for i in range(min(hdr[1], 10)):
            attrs.append(struct.unpack_from(">IIII", data, aoff + i * 16))
        out.append((name, elem_off, hdr[1], attrs[0][2] if attrs else 0, attrs[0][3] if attrs else 0))
        if len(out) <= 5:
            print(f"  {name}: hdr={hdr} attrs={attrs[:4]}")
    return out


if __name__ == "__main__":
    import sys
    p = Path(sys.argv[1])
    raw = p.read_bytes()
    if len(sys.argv) > 2 and sys.argv[2] == "--diag":
        parse_qrc_raw_dump(raw)
    else:
        entries = parse_qrc(raw)
        print(f"{p.name}: {len(entries)} entries")
        for k, v in sorted(entries.items())[:40]:
            sig = v[:8]
            print(f"  {k:40s} len={len(v):7d} sig={sig!r}")
