# PS3 4.93 Firmware Resource Inventory

Verified directly against official PS3 4.93 `PS3UPDAT.PUP`
(`size = 206,197,916`, `SHA-256 = 158471fd834f8ea8036136b6aab43cd86c7ba73d79ca30e0af3c0fe0001cf365`).
**No firmware files or extracted assets are committed or packaged in the APK.**

## Containers & Formats
- **RCO (`vsh/resource/*.rco`)**: Big-endian `FRP\0`, version `0x130`, `flags = 0x10` (main tables zlib-compressed at `0xA4` with 12-byte header `comp_len, uncomp_len, extra`).
  - Pointers `0x10..0x7C` are virtual offsets in `hdr[0..0xA4) + dec_tables`.
  - Raw payload bases: `0x80` (`pImgData`), `0x88` (`pSndData`).
  - Image entry stride: `next_rel` (typically `0x38` uncompressed, `0x3C` compressed); `(comp & 0xFF) == 1` indicates zlib (also handles `0x0101`).
  - Formats observed: `fmt=0` PNG, `fmt=5` GIM.
- **GIM (embedded in RCOs and `01.p3t`)**: `.GIM1.00\0PSP` with **big-endian** chunk headers and linear (`order=0`) pixel layout.
  - Header pixel offset at `dh + 0x1C`.
  - Observed formats: `pfmt=3` RGBA8888 (32 bpp), `pfmt=8` DXT1 (4 bpp), `pfmt=9` DXT3 (8 bpp), `pfmt=10` DXT5 (8 bpp).
- **Sounds (`system_plugin.rco`)**: Big-endian `VAGp` ADPCM (mono/stereo channels):
  - `snd_cursor`, `snd_decide`, `snd_cancel`, `snd_category_decide`, `snd_option`, `snd_error`, `snd_system_ok`, `snd_system_ng`, `snd_trophy`.
  - Boot chime: `vsh/resource/coldboot_stereo.ac3` (Dolby Digital AC-3 48 kHz stereo).
- **QRC (`vsh/resource/qgl/*.qrc`)**: `QRCC` (`u32 uncomp_sz` + zlib) or raw `QRCF` big-endian CXML container.
  - `lines.qrc` (159 entries): `BACKGROUND.mnu`, `LINE1.mnu`, `PARTICLES.mnu`, `HDR.mnu`, `override/*/*.mnu`, `textures/month_bg/rgb/01..12.dds`, `textures/month_bg/night/01..12.dds`, `textures/TGA/Noise.tga`, `textures/TGA/freslut*.tga`.
  - `icons.qrc`: `ICONS.mnu` lighting parameters (diffuse/env/spec1/spec2/ambient/refraction/shadow).
  - `icontex.qrc`: 70 crisp 128×128 DXT5 normal-mapped XMB icons (`1n..70n`) + `dif` (64×64).
- **Theme (`vsh/resource/theme/01.p3t`)**: Big-endian `P3TF` CXML container (66 entries, including neon/glass icon GIMs and JPEG wallpapers).
- **Fonts (`dev_flash/data/font/`)**: TrueType `.TTF` system fonts (`SCE-PS3-RD-R-LATIN.TTF`, `SCE-PS3-RD-B-LATIN.TTF`, `SCE-PS3-RD-L-LATIN.TTF`, `SCE-PS3-RD-I-LATIN.TTF`, `LATIN2`, `SR`, `VR`).

## Authentic `icontex.qrc` Category Icon Indices (1-based, verified visually)
- `1n`: Users
- `2n`: Settings
- `3n`: Photo
- `4n`: Music
- `5n`: Video
- `6n`: Game
- `7n`: Network
- `8n`: Friends
- `9n`: System Update
- `10n`: Video Settings
- `11n`: BD/DVD Settings
- `12n`: Music Settings
- `13n`: System Settings
- `14n`: Game Settings
- `15n`: Remote Play / Accessory
- `16n`: Chat Settings
- `17n`: Display Settings
- `18n`: Sound Settings
- `19n`: Security Settings
- `20n`: Network Settings
- `21n`: Remote Play Settings
- `22n`: Remote Play
- `23n`: Settings item (wrench)
- `24n`: Theme Settings
- `31n`: Media Server / Search
- `34n`: Folder / Message
- `38n`: Playlist
- `45n`: User profile
- `49n`: Memory card / Saved Data
- `50n`: Game Data / Disc
- `55n`: Power / Standby
- `56n`: Search
- `57n`: Power Save Settings
- `58n`: Friends / Avatar
- `60n`: Friends / Players
- `62n`: Trophy / Cube
- `64n`: Game / Saved Data (PS3)
- `65n`: Saved Data (PS3/PSP)

## Authentic `lines.qrc` Monthly Colors (`month_bg/rgb/01..12.dds` mid-pixel)
| Month | Day Mid RGB | Night Mid RGB |
|---|---|---|
| 01 Jan | (186, 186, 186) | (82, 82, 82) |
| 02 Feb | (205, 163, 14) | (85, 80, 50) |
| 03 Mar | (108, 169, 25) | (70, 77, 51) |
| 04 Apr | (223, 126, 152) | (108, 87, 91) |
| 05 May | (22, 133, 22) | (26, 47, 26) |
| 06 Jun | (155, 101, 210) | (89, 73, 102) |
| 07 Jul | (2, 205, 195) | (18, 54, 53) |
| 08 Aug | (10, 104, 187) | (0, 51, 97) |
| 09 Sep | (178, 66, 189) | (61, 0, 74) |
| 10 Oct | (225, 163, 8) | (87, 53, 0) |
| 11 Nov | (134, 92, 32) | (75, 54, 24) |
| 12 Dec | (227, 65, 44) | (45, 24, 21) |

## Trophy & UI Icons (`system_plugin.rco`, `explore_plugin_full.rco`, `impose_plugin.rco`)
- Buttons: `system_plugin/tex_cross`, `tex_circle`, `tex_triangle`, `tex_rectangle` (+ `_shadow`)
- Trophy 128px: `explore_plugin_full/trophy128_tex_grade_{platinum,gold,silver,bronze,hidden,lock}`
- Trophy toast: `system_plugin/tex_notification_trophy_{platinum,gold,silver,bronze}`
- Panels/chrome: `system_plugin/tex_infobar`, `tex_optionmenu_bg`, `tex_optionmenu_base`, `tex_busy`, `tex_arrow_{up,down,left,right}`, `tex_common_dialog`
- Battery: `impose_plugin/tex_battery`, `tex_charge_arrow`
- Game/XMB defaults: `explore_category_game/tex_game`, `item_tex_ps3format`, `item_tex_plain_folder`, `explore_plugin_full/trophy_tex_default`, `ps3sd_tex_default`, `game_tex_default_ps3`
