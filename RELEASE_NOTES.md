## ReadingSpace v1.0.4

### Highlights
- **Overhauled Desktop & Android UI**: New Ink and Paper + minimalist reading layout with 4 switchable themes (`Archival Obsidian`, `Studio Daylight`, `Dusk Slate`, and `Warm Paper`), collapsible sidebar rail, smooth transitions, and keyboard shortcuts (`Ctrl+1` to `Ctrl+6`).
- **Live-Verified Content Sources**:
  - **Manga**: Added **WeebCentral** (new primary default) and **MangaKatana** with full chapter lists and page images. Kept **MangaDex** and **MangaHook** as optional sources with clear network/ISP diagnostics.
  - **Light Novels & Books**: Added **NovelBuddy** (new default for English web/light novels), **Project Gutenberg (Gutendex)**, **Syosetu** (official JP API with `<ruby>` support), and **Standard Ebooks** (desktop). Kept **Royal Road** as optional with clear Cloudflare diagnostics.
- **Built-in Image Proxy (Desktop)**: Local HTTP proxy automatically handles `Referer` and CORS headers so covers and manga pages load reliably.
- **Upgraded Dual Reader Engines**:
  - **Manga**: Paged RTL, Paged LTR, Double-Page Spread (with auto single-page handling for covers/landscape pages), Webtoon Vertical Strip, page scrubber, and fullscreen mode (`F`).
  - **Light Novel**: Continuous Scroll and Paginated Book Mode (desktop), font/size/line-height/width controls, 4 reading canvas themes, and Text-to-Speech (TTS) with sleep timer.
- **Offline Downloads, Local Files & Sync**:
  - Real offline chapter downloads with disk usage summary and Hold-to-Confirm purge.
  - Local `.cbz`, `.zip`, and `.epub` file importer (desktop).
  - Working LAN / Wi-Fi sync server and delta merge between Windows and Android, plus `.zip` backup export/import.
- **Release & Docs**:
  - Automatically syncs Windows and Android artifact versions to the pushed git tag.
  - Rewrote `README.md` with clearer end-user setup, source status, and troubleshooting guides.

### Downloads
- **Windows (10/11)**: `ReadingSpace_<version>_x64-setup.exe` or `.msi`
- **Android (8.0+)**: `ReadingSpace_<version>-android-debug.apk`
