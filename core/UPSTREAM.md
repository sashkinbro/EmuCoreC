# Upstream integration

ECC (`core/`, `android/`) started from RPCS3 and takes its core updates from
https://github.com/RPCS3/rpcs3 only. ARMSX3 is a source of ideas: a change from
there is taken one at a time, after it has been checked in this tree.

## Integrated snapshots

| Source | Snapshot | Date |
| --- | --- | --- |
| RPCS3 | [`127867be7`](https://github.com/RPCS3/rpcs3/commit/127867be7) | 26 December 2026 |
| RPCS3 | [`47599599a4`](https://github.com/RPCS3/rpcs3/commit/47599599a4) | 9 November 2026 |
| ARMSX3 | [`284b8c06b2`](https://github.com/ARMSX2/ARMSX3/commit/284b8c06b2) | 9 November 2026 |

## How to integrate the next RPCS3 update

1. `git fetch --no-recurse-submodules upstream`.
2. Merge the trees, with the last integrated snapshot as the base. Upstream keeps
   the core at the repository root and ECC keeps it in `core/`, and blobs mix line
   endings, so use `git merge-tree --write-tree -X ignore-space-at-eol` on
   synthetic commits rather than a plain `git merge`.
3. Run `core/buildfiles/ecc_rebrand.py` on the upstream base and the upstream head
   before merging, so both sides already use ECC names. The script is
   deterministic. It leaves file formats, network identifiers, configuration
   keys, URLs and existing copyright notices alone.
4. Move the submodules to the revisions upstream pins, then build and test.

## 26 December 2026: RPCS3 `127867be7`

210 upstream commits. LLVM moves to 23.1.6; 7zip, curl, FAudio, Fusion, hidapi,
SDL, zstd and wolfSSL move to upstream's revisions. Kept from ECC where both sides
changed: lazy JIT reservation (upstream scans from 2^39, above Android's 39-bit
address space), in-place decommit of JIT memory, the 256 KiB SPU gateway scratch,
RSX event diagnostics, immediate protection for ZCULL pages and frame generation
pacing. OpenXR is off on Android.

Two SPU LLVM fixes that LLVM 23 needs come from ARMSX3 (`af49ca4f1`, `1bad75886`).
