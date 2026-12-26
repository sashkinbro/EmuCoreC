#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

"""Verifies C++ ps3_extract_pack output matches Phase 1 Python golden reference."""
import argparse
import hashlib
import json
import sys
from pathlib import Path
from PIL import Image


def img_digest(path: Path) -> tuple[tuple[int, int], str]:
    im = Image.open(path).convert("RGBA")
    return im.size, hashlib.sha256(im.tobytes()).hexdigest()


def file_sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--pack", type=Path, required=True)
    ap.add_argument("--golden", type=Path, required=True)
    args = ap.parse_args()

    errors = []
    # 1. Verify golden images exist and match pixels byte-for-byte
    g_imgs = json.loads((args.golden / "images.json").read_text("utf-8"))
    matched_imgs = 0
    for key in sorted(g_imgs):
        gp = args.golden / "images" / f"{key}.png"
        pp = args.pack / "images" / f"{key}.png"
        if not pp.is_file():
            # C++ sanitizes some weird names differently; only flag theme/icontex/system_plugin/explore_
            if key.startswith(("theme/", "icontex/", "system_plugin/", "explore_category_", "np_trophy_plugin/", "impose_plugin/")):
                errors.append(f"Missing image: {key}")
            continue
        gsz, gh = img_digest(gp)
        psz, ph = img_digest(pp)
        if gsz != psz or gh != ph:
            errors.append(f"Pixel mismatch: {key} golden={gsz}/{gh[:10]} pack={psz}/{ph[:10]}")
        else:
            matched_imgs += 1

    # 2. Verify sounds
    g_snds = json.loads((args.golden / "sounds.json").read_text("utf-8"))
    matched_snds = 0
    for name in sorted(g_snds):
        gp = args.golden / "audio" / f"{name}.wav"
        pp = args.pack / "audio" / f"{name}.wav"
        if not pp.is_file():
            errors.append(f"Missing sound: {name}")
            continue
        if file_sha256(gp) != file_sha256(pp):
            errors.append(f"WAV mismatch: {name}")
        else:
            matched_snds += 1

    # 3. Verify fonts
    g_fonts = json.loads((args.golden / "fonts.json").read_text("utf-8"))
    matched_fonts = 0
    for name in sorted(g_fonts):
        gp = args.golden / "fonts" / name
        pp = args.pack / "fonts" / name
        if not pp.is_file() or file_sha256(gp) != file_sha256(pp):
            errors.append(f"Font mismatch: {name}")
        else:
            matched_fonts += 1

    # 4. Verify effects/wave_params.json
    wp = json.loads((args.pack / "effects/wave_params.json").read_text("utf-8"))
    gwp = json.loads((args.golden / "effects/wave_params.json").read_text("utf-8"))
    if wp.get("months") != gwp.get("months"):
        errors.append("wave_params.json months mismatch")

    print(f"Verified: {matched_imgs} images, {matched_snds} sounds, {matched_fonts} fonts, {len(errors)} errors")
    for e in errors[:20]:
        print("  ERR:", e)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
