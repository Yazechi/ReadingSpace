# ReadingSpace

A fast, local-first **Manga & Light Novel** reader for **Windows** and **Android** — no central server, no account required, and your entire library lives on your own devices.

## Features

- **Unified Library**: Keep Manga and Light Novels together in one place with custom collections, favorites, reading history, and local reading stats/achievements.
- **Dual Reader Engines**:
  - **Manga Reader**: Paged RTL, Paged LTR, Double-Page Spread, and Webtoon Vertical Strip modes with keyboard and touch navigation.
  - **Light Novel Reader**: Continuous scroll with adjustable font size, line height, and reading canvas themes (Daylight, Warm Paper, Dusk Slate, OLED Ink).
- **Theme Switcher**: Switch between Archival Obsidian, Studio Daylight, Dusk Slate, and Warm Paper across the app.
- **Free Content Sources**:
  - **Manga**: MangaDex API + MangaHook fallback.
  - **Light Novels**: Royal Road + local file support.
- **Local-First & Sync**:
  - All library data, progress, and settings are stored locally as JSON files.
  - **LAN / Wi-Fi Sync**: Sync reading progress and library between Desktop and Android on the same local network.
  - **Backup**: Export and import full `.zip` backups anytime.
- **Incognito Mode**: Pause reading history and progress tracking whenever you want.

## Installation

Download the latest release for your platform from the **Releases** page:
- **Windows**: `.msi` or `.exe` installer
- **Android**: `.apk` package

## Building from Source

- **Desktop (`desktop/`)**: Requires Node.js 22+ and Rust. Run `npm install` then `npm run tauri build`.
- **Android (`android/`)**: Requires JDK 17 and Android SDK 35. Run `gradle assembleRelease`.
