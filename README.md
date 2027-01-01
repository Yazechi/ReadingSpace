# Kotoma

*From Japanese koto (word) and koma (comic panel).*

A fast, local-first **Manga and Light Novel reader** for **Windows** and **Android**. No account, no central server, no subscription. Your library, reading history, collections, and downloaded chapters stay directly on your own devices.

---

## Highlights

- **One library for both formats**: Keep Manga, Manhwa, Light Novels, Web Novels, and local `.cbz`/`.epub` files together with custom collections, favorites, reading progress, and local reading streaks.
- **Built for comfortable reading**: Separate, purpose-built readers for images and reflowable text, with per-series overrides so you never have to change global settings for one title.
- **Works offline**: Download chapters to your device and read anywhere, or import local archives you already own.
- **Direct device-to-device sync**: Sync your library and progress between Windows and Android over your home Wi-Fi, or export a `.zip` backup anytime.
- **No tracking**: Everything is stored as readable JSON files on your device. Turn on Incognito Mode whenever you want to pause history and progress tracking.

---

## Download and Install

Grab the latest installers from the **[Releases](https://github.com/Yazechi/Kotoma/releases)** page:

| Platform | File | Notes |
| --- | --- | --- |
| **Windows (10/11)** | `Kotoma_<version>-windows-x64-setup.exe` or `.msi` | Run the installer to install Kotoma |
| **Android (8.0+)** | `Kotoma_<version>-android.apk` | Open the file on your phone and allow installs from this source |

---

## Getting Started

1. **Open Browse** (`Ctrl+3` on Windows, or the **Browse** tab on Android). Popular titles load automatically.
2. **Pick a source** and search for a manga or light novel.
3. **Preview before adding**: Select any title to inspect its synopsis, tags, and chapter list.
4. **Add to Library** or start reading immediately. Your progress saves automatically as you turn pages or scroll.
5. **Organize your shelf**: Assign series to collections (`Reading`, `Completed`, `Plan to Read`, or your own custom shelves), favorite titles, and check the **Updates** tab for what you have been following.

---

## Readers

### Manga Reader
- **4 Reading Modes**: Paged RTL (Japanese manga), Paged LTR (comics and manhua), Double-Page Spread (auto-switches to single page for covers and wide landscape spreads, with a Shift 1 Page toggle), and Webtoon Vertical Strip.
- **Desktop controls**: Arrow keys, `Space` to advance, `F` for fullscreen, `Esc` to exit or close settings, clickable left/right page zones, and an interactive bottom page scrubber.
- **Mobile controls**: Tap zones, scrubber slider, and smooth vertical scroll.
- **Data Saver**: Toggle compressed images where supported by the source.

### Light Novel Reader
- **2 Layouts**: Continuous Scroll and Paginated Book Mode (desktop).
- **Typography**: Choose from `Literata`, `Source Serif 4`, `Inter`, or system fonts; adjust font size (`14px` to `30px`), line height, reading width, and alignment (`Left` or `Justify`).
- **Reading Canvas Themes**: Switch inside the reader between **Daylight**, **Warm Paper**, **Dusk Slate**, and **OLED Ink**.
- **Text-to-Speech (TTS)**: Listen to chapters aloud with play/pause, playback speed control, and a sleep timer (15, 30, or 60 minutes on desktop; native Android TTS on mobile).
- **Japanese support**: Preserves `<ruby>` furigana markup when provided by the source.

---

## Themes

Change the app appearance anytime from **Settings** or the sidebar theme button:
- **Archival Obsidian** (default dark)
- **Studio Daylight** (light)
- **Dusk Slate** (low-contrast dark)
- **Warm Paper** (editorial print tone)

---

## Content Sources

Kotoma connects directly to free public sources with no API key required. On desktop, covers and pages are fetched through a local built-in proxy with disk caching and real Data Saver downscaling so sites that restrict hotlinking load reliably.

### Manga
| Source | Status | Notes |
| --- | --- | --- |
| **WeebCentral** | Primary default | Fast catalog, popular feed, full chapter lists |
| **MangaKatana** | Fallback | Large English manga catalog |
| **MangaPill** | Available | Fast HTML manga and manhwa source |
| **MangaDex** | Optional | Official API; may be blocked by some ISPs |
| **MangaHook** | Optional | Community mirror fallback; availability varies by network |

### Light Novels and Books
| Source | Status | Notes |
| --- | --- | --- |
| **NovelBuddy** | Primary default | English web novels and light novels |
| **FreeWebNovel** | Available | Large English light and web novel catalog |
| **Project Gutenberg (Gutendex)** | Available | 70,000+ free public domain English books |
| **Syosetu** | Available | Official Japanese web novel API with `<ruby>` support |
| **Standard Ebooks** | Available | Cleanly formatted public domain classics |
| **Royal Road** | Optional | May return Cloudflare challenges depending on your network |

You can check live connectivity for every source inside **Settings > Sources & Health Check**.

---

## Local Files, Downloads, and Backups

- **Offline Downloads**: Download individual chapters or batches from any series page. Manage storage and remove downloaded chapters from the **Downloads** screen (hold-to-confirm protects against accidental deletion).
- **Import Your Own Files (Desktop)**: Import local `.cbz`, `.zip`, and `.epub` files from **Settings > Local Library Import**.
- **Backups**: Export your entire library, reading progress, achievements, and settings as a single `.zip` file and restore it anytime.
- **Data location**:
  - **Windows**: `%APPDATA%/com.kotoma.app/kotoma/` (auto-migrates legacy `readingspace/`)
  - **Android**: App internal storage under `kotoma/` (auto-migrates legacy `readingspace/`)

---

## LAN / Wi-Fi Sync (Windows and Android)

Sync your library and reading progress directly over your local Wi-Fi without cloud storage:

1. Connect both your Windows PC and Android phone to the **same Wi-Fi network**.
2. Open **Settings > LAN / Wi-Fi Sync** on both devices.
3. Tap **Scan LAN** to discover nearby devices.
4. Select **Sync Now** to merge collections, series, and latest reading progress (the newest update per title wins).

---

## Keyboard Shortcuts (Desktop)

| Shortcut | Action |
| --- | --- |
| `Ctrl+1` | Library |
| `Ctrl+2` | Updates |
| `Ctrl+3` | Browse |
| `Ctrl+4` | Downloads |
| `Ctrl+5` | Stats and Achievements |
| `Ctrl+6` | Settings and Sync |
| `Arrow Left / Right` | Previous or next page (respects RTL/LTR mode) |
| `Space` | Next page |
| `F` | Toggle fullscreen in reader |
| `Esc` | Close reader settings or exit reader |

---

## Troubleshooting

- **A source says "ISP Blocked" or "SSL error"**: Some internet providers block manga domains at the DNS/SSL level. Switch to **WeebCentral** or **MangaKatana** for manga, or use **NovelBuddy** / **Project Gutenberg** for novels.
- **A source says "Cloudflare challenge"**: Sites like Royal Road sometimes block automated HTTP requests with Cloudflare. Kotoma does not bypass CAPTCHAs or anti-bot gates, so please switch to another available source in **Browse**.
- **Images load slowly or fail**: Try enabling **Data Saver** in Settings, or check your connection and tap **Retry** inside the reader.
- **LAN Sync cannot find my device**: Make sure both devices are on the same Wi-Fi (not a guest network with client isolation) and allow Kotoma through Windows Firewall on private networks.

---

## Building from Source

Most users should download prebuilt installers from the **Releases** page. If you want to build locally:

- **Desktop (`desktop/`)**: Requires Node.js 22+ and Rust.
  ```bash
  cd desktop
  npm install
  npm run tauri build
  ```
- **Android (`android/`)**: Requires JDK 17, Gradle 8.10+, and Android SDK 35.
  ```bash
  cd android
  gradle assembleRelease
  ```

---

## Credits

Created by **[Yazechi](https://github.com/Yazechi)** — Source code at **[Yazechi/Kotoma](https://github.com/Yazechi/Kotoma)**.

---

## Privacy and Disclaimer

Kotoma is a personal, local-first reading client. It does not host or distribute copyrighted content; all online content is fetched directly from third-party public sources chosen by the user. Please support official authors, translators, and publishers whenever possible.
