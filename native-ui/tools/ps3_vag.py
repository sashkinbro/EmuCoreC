#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

"""PS3 VAGp ADPCM decoder -> PCM16 WAV (preserves native sample rate, mono or stereo)."""
from __future__ import annotations

import struct
import wave
from pathlib import Path

VAG_COEF = [
    (0.0, 0.0),
    (60.0 / 64.0, 0.0),
    (115.0 / 64.0, -52.0 / 64.0),
    (98.0 / 64.0, -55.0 / 64.0),
    (122.0 / 64.0, -60.0 / 64.0),
]


def _clamp16(v: float) -> int:
    iv = int(round(v))
    if iv > 32767:
        return 32767
    if iv < -32768:
        return -32768
    return iv


def decode_vag_channel(data: bytes) -> tuple[int, list[int]]:
    if data[:4] != b"VAGp":
        raise ValueError(f"Not a VAGp stream: {data[:4]!r}")
    _magic, _ver, _res, data_sz, sample_rate = struct.unpack_from(">4sIIII", data, 0)
    pos = 0x30
    end = min(len(data), 0x30 + data_sz) if data_sz > 0 else len(data)
    samples: list[int] = []
    s1 = 0.0
    s2 = 0.0
    while pos + 16 <= end:
        pred_shift = data[pos]
        flags = data[pos + 1]
        if flags == 7:
            break
        shift = pred_shift & 0x0F
        pred = (pred_shift >> 4) & 0x0F
        if pred >= len(VAG_COEF):
            pred = 0
        f0, f1 = VAG_COEF[pred]
        for i in range(2, 16):
            byte = data[pos + i]
            for nib in (byte & 0x0F, (byte >> 4) & 0x0F):
                if nib >= 8:
                    nib -= 16
                raw = float(nib << 12) / float(1 << shift)
                val = raw + s1 * f0 + s2 * f1
                s2 = s1
                s1 = val
                samples.append(_clamp16(val))
        pos += 16
    return sample_rate, samples


def write_wav(path: Path, sample_rate: int, channels: list[list[int]]) -> None:
    nch = len(channels)
    nframes = min(len(c) for c in channels)
    interleaved = bytearray(nframes * nch * 2)
    idx = 0
    for i in range(nframes):
        for c in range(nch):
            struct.pack_into("<h", interleaved, idx, channels[c][i])
            idx += 2
    path.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(nch)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)
        wf.writeframes(interleaved)
