#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

"""Minimal standalone PS3UPDAT.PUP unpacker (extracts dev_flash/* locally).

Uses standard public PS3 PUP/PKG keys (matching RPCS3 key_vault.h) to unpack
update_files.tar -> dev_flash_*.tar.* -> dev_flash/ for local reverse engineering.
Never commits or bundles firmware data.
"""
import argparse
import io
import os
import struct
import tarfile
import zlib
from pathlib import Path

from Crypto.Cipher import AES
from Crypto.Util import Counter

SCEPKG_ERK = bytes([
    0xA9, 0x78, 0x18, 0xBD, 0x19, 0x3A, 0x67, 0xA1,
    0x6F, 0xE8, 0x3A, 0x85, 0x5E, 0x1B, 0xE9, 0xFB,
    0x56, 0x40, 0x93, 0x8D, 0x4D, 0xBC, 0xB2, 0xCB,
    0x52, 0xC5, 0xA2, 0xF8, 0xB0, 0x2B, 0x10, 0x31,
])
SCEPKG_RIV = bytes([
    0x4A, 0xCE, 0xF0, 0x12, 0x24, 0xFB, 0xEE, 0xDF,
    0x82, 0x45, 0xF8, 0xFF, 0x10, 0x21, 0x1E, 0x6E,
])


def aes_ctr_decrypt(key: bytes, iv: bytes, data: bytes) -> bytes:
    ctr = Counter.new(128, initial_value=int.from_bytes(iv, "big"))
    return AES.new(key, AES.MODE_CTR, counter=ctr).decrypt(data)


def decrypt_sce_pkg(data: bytes) -> list[bytes]:
    # SceHeader (0x20 bytes): se_magic(4), se_hver(4), se_flags(2), se_type(2), se_meta(4), se_hsize(8), se_esize(8)
    magic, _ver, attr, _cat, _ehsize, file_off, _file_sz = struct.unpack_from(">IIHHIQQ", data, 0)
    if magic != 0x53434500:
        raise ValueError(f"Bad SCE magic: {magic:#x}")
    meta_off = _ehsize + 0x20
    # MetadataInfo (0x40 bytes): key(16), key_pad(16), iv(16), iv_pad(16)
    meta_info = data[meta_off:meta_off + 0x40]
    if (attr & 0x8000) == 0:
        meta_info = AES.new(SCEPKG_ERK, AES.MODE_CBC, SCEPKG_RIV).decrypt(meta_info)
    key = meta_info[0x00:0x10]
    key_pad = meta_info[0x10:0x20]
    iv = meta_info[0x20:0x30]
    iv_pad = meta_info[0x30:0x40]
    if key_pad[0] != 0 or iv_pad[0] != 0:
        raise ValueError("Failed to decrypt SCE metadata info (bad padding)")

    meta_hdrs_off = meta_off + 0x40
    meta_hdrs = aes_ctr_decrypt(key, iv, data[meta_hdrs_off:file_off])
    # MetadataHeader (0x20): sig_input_len(8), unk1(4), section_count(4), key_count(4), opt_hdr_size(4), unk2(4), unk3(4)
    _sig_len, _unk1, sec_count, key_count, _opt_sz, _unk2, _unk3 = struct.unpack_from(">QIIIIII", meta_hdrs, 0)

    # MetadataSectionHeader (0x30 each): data_offset(8), data_size(8), type(4), prog_idx(4),
    # hashed(4), sha1_idx(4), encrypted(4), key_idx(4), iv_idx(4), compressed(4)
    shdrs = []
    pos = 0x20
    for _ in range(sec_count):
        shdrs.append(struct.unpack_from(">QQIIIIIIII", meta_hdrs, pos))
        pos += 0x30
    keys_off = pos
    data_keys = [meta_hdrs[keys_off + i * 16:keys_off + (i + 1) * 16] for i in range(key_count)]

    outputs = []
    for d_off, d_sz, _stype, _pidx, _hashed, _sha_idx, enc, k_idx, iv_idx, comp in shdrs:
        sec = data[d_off:d_off + d_sz]
        if enc == 3:
            sec = aes_ctr_decrypt(data_keys[k_idx], data_keys[iv_idx], sec)
        if comp == 2:
            sec = zlib.decompress(sec)
        outputs.append(sec)
    return outputs


def unpack_pup(pup_path: Path, out_dir: Path, keep_all: bool = False) -> None:
    with pup_path.open("rb") as f:
        hdr = f.read(48)
        magic, pkg_ver, img_ver, file_count, header_len, data_len = struct.unpack(">QQQQQQ", hdr)
        if struct.pack(">Q", magic) != b"SCEUF\x00\x00\x00":
            raise ValueError(f"Not a PS3 PUP file: {hdr[:8]!r}")
        print(f"PUP version={pkg_ver:#x} img={img_ver:#x} files={file_count} header={header_len:#x} data={data_len:#x}")
        entries = []
        for _ in range(file_count):
            eid, offset, length, pad = struct.unpack(">QQQQ", f.read(32))
            entries.append((eid, offset, length))

        version_str = ""
        update_tar_bytes = None
        for eid, offset, length in entries:
            if eid == 0x100:
                f.seek(offset)
                version_str = f.read(length).decode("utf-8", errors="replace").strip()
            elif eid == 0x300:
                f.seek(offset)
                update_tar_bytes = f.read(length)
        print(f"Firmware version: {version_str}")
        if not update_tar_bytes:
            raise ValueError("Missing entry 0x300 (update_files.tar)")

    out_dir.mkdir(parents=True, exist_ok=True)
    with tarfile.open(fileobj=io.BytesIO(update_tar_bytes), mode="r:") as utar:
        members = [m for m in utar.getmembers() if m.name.startswith("dev_flash_")]
        print(f"Found {len(members)} dev_flash_* packages")
        total_files = 0
        for idx, m in enumerate(members, 1):
            pkg_bytes = utar.extractfile(m).read()
            secs = decrypt_sce_pkg(pkg_bytes)
            if len(secs) < 3:
                print(f"  [{idx}/{len(members)}] {m.name}: SKIP ({len(secs)} sections)")
                continue
            tar_bytes = secs[2]
            with tarfile.open(fileobj=io.BytesIO(tar_bytes), mode="r:") as dtar:
                for dm in dtar.getmembers():
                    if dm.name.startswith("/") or ".." in Path(dm.name).parts:
                        continue
                    rel = dm.name.lstrip("./")
                    if not rel:
                        continue
                    dest = out_dir / rel
                    if dm.isdir():
                        dest.mkdir(parents=True, exist_ok=True)
                    elif dm.isfile():
                        dest.parent.mkdir(parents=True, exist_ok=True)
                        with dtar.extractfile(dm) as src, dest.open("wb") as dst:
                            dst.write(src.read())
                        total_files += 1
            if idx % 10 == 0 or idx == len(members):
                print(f"  [{idx}/{len(members)}] extracted {m.name} (total files: {total_files})")

    print(f"Done. Extracted {total_files} files to {out_dir}")


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("pup", type=Path)
    p.add_argument("out", type=Path)
    args = p.parse_args()
    unpack_pup(args.pup, args.out)
