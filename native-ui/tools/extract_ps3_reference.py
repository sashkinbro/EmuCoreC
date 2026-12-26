#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

"""Builds the local gitignored PS3 Native-UI golden reference pack from dev_flash/.

Usage:
  python native-ui/tools/extract_ps3_reference.py \
      --dev-flash native-ui/firmware/dev_flash/dev_flash \
      --out native-ui/resources
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import shutil
import sys
from pathlib import Path
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
from ps3_gim import decode_gim
from ps3_p3t import parse_p3t
from ps3_qrc import parse_qrc
from ps3_rco import parse_ps3_rco
from ps3_vag import decode_vag_channel, write_wav

CORE_RCOS = [
    "system_plugin.rco",
    "xmb_plugin_normal.rco",
    "explore_plugin_full.rco",
    "explore_category_user.rco",
    "explore_category_sysconf.rco",
    "explore_category_photo.rco",
    "explore_category_music.rco",
    "explore_category_video.rco",
    "explore_category_game.rco",
    "explore_category_network.rco",
    "explore_category_psn.rco",
    "explore_category_friend.rco",
    "np_trophy_plugin.rco",
    "ps3_savedata_plugin.rco",
    "impose_plugin.rco",
    "game_ext_plugin.rco",
]

CORE_FONTS = [
    "SCE-PS3-RD-R-LATIN.TTF",
    "SCE-PS3-RD-B-LATIN.TTF",
    "SCE-PS3-RD-L-LATIN.TTF",
    "SCE-PS3-RD-I-LATIN.TTF",
    "SCE-PS3-RD-R-LATIN2.TTF",
    "SCE-PS3-RD-B-LATIN2.TTF",
    "SCE-PS3-SR-R-LATIN.TTF",
    "SCE-PS3-VR-R-LATIN.TTF",
]


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def parse_mnu(text: str) -> dict[str, float | int]:
    out: dict[str, float | int] = {}
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split(":")
        if len(parts) != 3:
            continue
        key, typ, val = parts[0].strip(), parts[1].strip(), parts[2].strip()
        if typ == "int":
            out[key] = int(val)
        elif typ == "float":
            out[key] = float(val)
    return out


def extract_all(dev_flash: Path, out_dir: Path) -> None:
    if out_dir.exists():
        shutil.rmtree(out_dir)
    out_dir.mkdir(parents=True)

    res_dir = dev_flash / "vsh" / "resource"
    font_dir = dev_flash / "data" / "font"

    images_manifest: dict[str, dict] = {}
    sounds_manifest: dict[str, dict] = {}
    fonts_manifest: dict[str, dict] = {}
    errors: list[str] = []

    # 1. Theme 01.p3t icons (official crisp XMB category + settings icons)
    p3t_path = res_dir / "theme" / "01.p3t"
    p3t_out = out_dir / "images" / "theme"
    p3t_out.mkdir(parents=True, exist_ok=True)
    p3t_entries = parse_p3t(p3t_path.read_bytes())
    for name, blob in sorted(p3t_entries.items()):
        if blob[:4] == b".GIM":
            try:
                img = decode_gim(blob)
                dst = p3t_out / f"{name}.png"
                img.save(dst)
                images_manifest[f"theme/{name}"] = {
                    "w": img.width, "h": img.height,
                    "sha256": sha256_file(dst),
                }
            except Exception as e:
                errors.append(f"01.p3t/{name}: {e}")

    # 2. Core RCO images & sounds
    for rco_name in CORE_RCOS:
        rpath = res_dir / rco_name
        if not rpath.is_file():
            continue
        stem = rpath.stem
        rco = parse_ps3_rco(rpath.read_bytes(), rco_name)
        img_out = out_dir / "images" / stem
        img_out.mkdir(parents=True, exist_ok=True)
        for idx, im in enumerate(rco.images):
            if im.fmt not in (0, 5):
                continue
            try:
                blob = rco.extract_image(im)
                if blob[:4] == b".GIM":
                    img = decode_gim(blob)
                elif blob[:4] == b"\x89PNG":
                    img = Image.open(io.BytesIO(blob)).convert("RGBA")
                else:
                    continue
                safe_name = im.name.strip() or f"img_{idx}"
                safe_name = "".join(c if (c.isalnum() or c in "_-") else "_" for c in safe_name)
                dst = img_out / f"{safe_name}.png"
                img.save(dst)
                images_manifest[f"{stem}/{safe_name}"] = {
                    "w": img.width, "h": img.height,
                    "sha256": sha256_file(dst),
                }
            except Exception as e:
                errors.append(f"{rco_name}/{im.name}: {e}")

        if rco.sounds:
            snd_out = out_dir / "audio"
            snd_out.mkdir(parents=True, exist_ok=True)
            for snd in rco.sounds:
                try:
                    raw_chs = rco.extract_sound_channels(snd)
                    decoded = []
                    rate = 48000
                    for ch_bytes in raw_chs:
                        if ch_bytes[:4] == b"VAGp":
                            rate, pcm = decode_vag_channel(ch_bytes)
                            decoded.append(pcm)
                    if decoded:
                        dst = snd_out / f"{snd.name}.wav"
                        write_wav(dst, rate, decoded)
                        sounds_manifest[snd.name] = {
                            "rate": rate,
                            "channels": len(decoded),
                            "frames": len(decoded[0]),
                            "sha256": sha256_file(dst),
                        }
                except Exception as e:
                    errors.append(f"{rco_name}/snd/{snd.name}: {e}")

    # 3. lines.qrc wave parameters + monthly day/night color palettes + textures
    eff_out = out_dir / "effects"
    eff_out.mkdir(parents=True, exist_ok=True)
    lines = parse_qrc((res_dir / "qgl" / "lines.qrc").read_bytes())
    wave_params = {
        "background": parse_mnu(lines["BACKGROUND.mnu"].decode("utf-8", "replace")),
        "line1": parse_mnu(lines["LINE1.mnu"].decode("utf-8", "replace")),
        "particles": parse_mnu(lines["PARTICLES.mnu"].decode("utf-8", "replace")),
        "hdr": parse_mnu(lines["HDR.mnu"].decode("utf-8", "replace")),
        "months": {},
    }
    for m in range(1, 13):
        day_im = Image.open(io.BytesIO(lines[f"textures/month_bg/rgb/{m:02d}.dds"])).convert("RGB")
        ngt_im = Image.open(io.BytesIO(lines[f"textures/month_bg/night/{m:02d}.dds"])).convert("RGB")
        day_im.save(eff_out / f"month_day_{m:02d}.png")
        ngt_im.save(eff_out / f"month_night_{m:02d}.png")
        w, h = day_im.size
        wave_params["months"][f"{m:02d}"] = {
            "day_top": list(day_im.getpixel((w // 2, 0))),
            "day_mid": list(day_im.getpixel((w // 2, h // 2))),
            "day_bot": list(day_im.getpixel((w // 2, h - 1))),
            "night_top": list(ngt_im.getpixel((w // 2, 0))),
            "night_mid": list(ngt_im.getpixel((w // 2, h // 2))),
            "night_bot": list(ngt_im.getpixel((w // 2, h - 1))),
        }
    for tga_name in ["Noise.tga", "freslut.tga"]:
        key = f"textures/TGA/{tga_name}"
        if key in lines:
            im = Image.open(io.BytesIO(lines[key])).convert("RGBA")
            im.save(eff_out / (Path(tga_name).stem.lower() + ".png"))
    if "particles/proc_iridescent.tga" in lines:
        try:
            im = Image.open(io.BytesIO(lines["particles/proc_iridescent.tga"])).convert("RGBA")
            im.save(eff_out / "proc_iridescent.png")
        except Exception as e:
            errors.append(f"proc_iridescent.tga: {e}")
    (eff_out / "wave_params.json").write_text(json.dumps(wave_params, indent=2), encoding="utf-8")

    # 3b. icons.qrc (ICONS.mnu shader params + texenv.dds env reflection map) & icontex.qrc (70 normal-mapped PS3 XMB icons)
    icons_qrc = parse_qrc((res_dir / "qgl" / "icons.qrc").read_bytes())
    if "ICONS.mnu" in icons_qrc:
        (eff_out / "icons_params.json").write_text(
            json.dumps(parse_mnu(icons_qrc["ICONS.mnu"].decode("utf-8", "replace")), indent=2),
            encoding="utf-8",
        )
    if "widgets/other/texenv.dds" in icons_qrc:
        try:
            env_im = Image.open(io.BytesIO(icons_qrc["widgets/other/texenv.dds"])).convert("RGBA")
            env_im.save(eff_out / "texenv.png")
        except Exception as e:
            errors.append(f"texenv.dds: {e}")
    icontex_qrc = parse_qrc((res_dir / "qgl" / "icontex.qrc").read_bytes())
    it_out = out_dir / "images" / "icontex"
    it_out.mkdir(parents=True, exist_ok=True)
    for k, blob in sorted(icontex_qrc.items()):
        try:
            img = Image.open(io.BytesIO(blob)).convert("RGBA")
            # Sony icontex.qrc DDS normal maps are stored bottom-up (OpenGL V origin).
            # Flip vertically and invert green channel (normal Y) for top-down rendering.
            img = img.transpose(Image.FLIP_TOP_BOTTOM)
            r, g, b, a = img.split()
            g = g.point(lambda v: 255 - v)
            img = Image.merge("RGBA", (r, g, b, a))
            dst = it_out / f"{k}.png"
            img.save(dst)
            images_manifest[f"icontex/{k}"] = {
                "w": img.width, "h": img.height,
                "sha256": sha256_file(dst),
            }
        except Exception as e:
            errors.append(f"icontex/{k}: {e}")

    # 4. System Fonts
    f_out = out_dir / "fonts"
    f_out.mkdir(parents=True, exist_ok=True)
    for fn in CORE_FONTS:
        src = font_dir / fn
        if src.is_file():
            dst = f_out / fn
            shutil.copy2(src, dst)
            fonts_manifest[fn] = {"size": dst.stat().st_size, "sha256": sha256_file(dst)}

    # 5. Write manifests
    (out_dir / "images.json").write_text(json.dumps(images_manifest, indent=2), encoding="utf-8")
    (out_dir / "sounds.json").write_text(json.dumps(sounds_manifest, indent=2), encoding="utf-8")
    (out_dir / "fonts.json").write_text(json.dumps(fonts_manifest, indent=2), encoding="utf-8")
    (out_dir / "manifest.json").write_text(json.dumps({
        "images": len(images_manifest),
        "sounds": len(sounds_manifest),
        "fonts": len(fonts_manifest),
        "errors": errors,
    }, indent=2), encoding="utf-8")

    print(f"Extracted: {len(images_manifest)} images, {len(sounds_manifest)} sounds, {len(fonts_manifest)} fonts, {len(errors)} errors")
    for e in errors[:20]:
        print("  ERR:", e)


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--dev-flash", type=Path, required=True)
    p.add_argument("--out", type=Path, required=True)
    args = p.parse_args()
    extract_all(args.dev_flash, args.out)
