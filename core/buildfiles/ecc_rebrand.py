#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
# Copyright (C) 2026 EmuCore Team
"""Turn an RPCS3-style core tree into the ECC (EmuCoreC Core) tree.

    ecc_rebrand.py <core-dir> [--extra DIR ...] [--check]

The same rules run on our core/ and on every upstream snapshot before a merge, so a
three-way merge sees identical names on both sides. Running it twice changes nothing.

Left alone on purpose:
  * formats and protocols: savestate magic, PSF keys, config keys and values, server
    names, the HLE library name that game patches jump to, boot path prefixes;
  * copyright, SPDX and permission notices, and links or issue numbers in comments.
"""
import argparse, os, re, sys
from multiprocessing import Pool

VERSION = "0.3"
OWN = ("rpcs3", "ecc", "Utilities", "buildfiles", "CMakeLists.txt", "CMakePresets.json")
SKIP_DIRS = {".git", "build", "Icons", "3rdparty", "bin"}
SOURCE = {".cpp", ".h", ".hpp", ".c", ".mm", ".glsl", ".inl", ".S"}
TEXT = SOURCE | {".txt", ".cmake", ".in", ".vcxproj", ".filters", ".props", ".sln", ".rc", ".qrc", ".ui",
                 ".json", ".desktop", ".xml", ".manifest", ".sh", ".cmd", ".py", ".plist"}

PROTECT = re.compile("|".join([
    r"https?://[^\s\"'<>)]+",
    r"[\w.-]*rpcs3\.net\b",
    r"RPCS3/(?:rpcs3|ffmpeg|yaml|soundtouch|llvm|glslang|hidapi|libusb)[\w./-]*",
    r"RPCS3SAV", r"RPCS3_BLIST", r"RPCS3_HLE_LIBRARY", r"%RPCS3_(?:GAMEID|VFS)%",
    r"rpcs3\.skylanders\.sock", r"\"rpcs3_avatar\"", r"\"/rpcs3/\"",
    r"Exit RPCS3 when process finishes", r"Pause emulation on RPCS3 focus loss",
    r"\"RPCS3 (?:Alternative )?Scheduler\"", r"return \"rpcs3\"",
    r"(?:ARMSX3|ARMSX2|RPCS3)(?: PR| issue| pull request)? ?#\d+",
    r"(?i:stock|desktop|upstream) RPCS3(?:'s)?", r"RPCS3(?:'s)? (?:desktop|database|master)\b",
    r"ARMSX3 [0-9a-f]{8,}",
]))
# Lines that name an author, a licence or a source stay whole
KEEP_LINE = re.compile(r"Copyright|SPDX-|[Cc]ontributed by|[Pp]orted from|[Aa]uthor|\bGPL\b")
BRAND = re.compile(r"rpcs3|armsx3", re.I)
NAMES = [("RPCS3", "ECC"), ("Rpcs3", "Ecc"), ("rpcs3", "ecc"), ("ARMSX3", "ECC"), ("armsx3", "ecc")]
HEADER = ("ECC - EmuCoreC Core. PlayStation 3 emulation for Android.",
          "SPDX-License-Identifier: GPL-2.0-only",
          "Copyright (C) 2026 EmuCore Team and the original authors, see NOTICE.")
NOTICE = re.compile(r"Copyright|SPDX-|\(c\)\s*\d{4}|Licen[sc]e", re.I)


def rename(text):
    for a, b in NAMES:
        text = text.replace(a, b)
    return text


def leading_comment(text):
    """Offset just past the comments and blank lines a file starts with."""
    pos, n = (1 if text.startswith("\ufeff") else 0), len(text)
    while pos < n:
        eol = text.find("\n", pos)
        eol = n if eol < 0 else eol + 1
        line = text[pos:eol].strip()
        if line.startswith("/*"):
            close = text.find("*/", pos)
            if close < 0:
                return pos
            eol = text.find("\n", close)
            eol = n if eol < 0 else eol + 1
        elif line and not line.startswith("//") and not (
                line.startswith("#") and not re.match(r"#\s*(pragma|include|if|define|undef|else|endif|version)", line)):
            return pos
        pos = eol
    return pos


def convert_line(line):
    if not BRAND.search(line) or KEEP_LINE.search(line):
        return line
    out, pos = [], 0
    for m in PROTECT.finditer(line):
        out += [rename(line[pos:m.start()]), m.group(0)]
        pos = m.end()
    out.append(rename(line[pos:]))
    return "".join(out)


def convert(text):
    # A leading notice block is kept word for word: it may carry terms or a permission.
    head = ""
    end = leading_comment(text)
    if end and NOTICE.search(text[:end]):
        head, text = text[:end], text[end:]
    if not BRAND.search(text):
        return head + text
    return head + "".join(convert_line(l) for l in text.splitlines(keepends=True))


def add_header(text, ext, name):
    if NOTICE.search(text[:4000]):
        return text
    nl = "\r\n" if "\r\n" in text[:4000] else "\n"
    bom = text.startswith("\ufeff")
    body = text[1:] if bom else text
    mark = "#" if name == "CMakeLists.txt" or ext == ".cmake" else "//"
    return ("\ufeff" if bom else "") + "".join(f"{mark} {l}{nl}" for l in HEADER) + nl + body


def files(root):
    for base, dirs, names in os.walk(root):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS and not os.path.exists(os.path.join(base, d, ".git"))]
        for n in names:
            yield os.path.join(base, n)


def process(job):
    p, glue, check = job
    ext, name = os.path.splitext(p)[1].lower(), os.path.basename(p)
    if ext not in TEXT:
        return 0
    with open(p, "rb") as f:
        raw = f.read()
    try:
        text = raw.decode("utf-8")
    except UnicodeDecodeError:
        print("not utf-8, skipped:", p, flush=True)
        return 0
    new = convert(text)
    if not glue and (ext in SOURCE or ext == ".cmake" or name == "CMakeLists.txt"):
        new = add_header(new, ext, name)
    if new == text:
        return 0
    if not check:
        with open(p, "wb") as f:
            f.write(new.encode("utf-8"))
    return 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("core")
    ap.add_argument("--extra", nargs="*", default=[])
    ap.add_argument("--check", action="store_true", help="report only")
    a = ap.parse_args()

    targets = []
    for o in OWN:
        p = os.path.join(a.core, o)
        if os.path.isfile(p):
            targets.append(p)
        elif os.path.isdir(p):
            targets += files(p)
    # Only our CMake glue inside 3rdparty: the libraries themselves are not ours to rename.
    top = os.path.join(a.core, "3rdparty")
    if os.path.isdir(top):
        for d in [top] + [os.path.join(top, d) for d in os.listdir(top)]:
            p = os.path.join(d, "CMakeLists.txt")
            if os.path.isfile(p) and not os.path.exists(os.path.join(d, ".git")):
                targets.append(p)
    glue = {t for t in targets if t.startswith(top)}
    for e in a.extra:
        targets += files(e)

    with Pool(min(8, os.cpu_count() or 1)) as pool:
        changed = sum(pool.imap_unordered(process, [(p, p in glue, a.check) for p in targets], chunksize=32))

    moved = 0
    for base, dirs, names in os.walk(a.core, topdown=False):
        rel = os.path.relpath(base, a.core).replace("\\", "/")
        if rel != "." and rel.split("/")[0] not in ("rpcs3", "ecc", "Utilities", "buildfiles"):
            continue
        for n in names + dirs:
            if rel == "." and n not in ("rpcs3", "rpcs3.sln"):
                continue
            new = rename(n)
            if new != n:
                moved += 1
                if not a.check:
                    os.rename(os.path.join(base, n), os.path.join(base, new))
    print(f"{changed} files changed, {moved} renamed" + (" (check only)" if a.check else ""))


if __name__ == "__main__":
    sys.exit(main())
