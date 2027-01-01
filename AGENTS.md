# Kotoma — Project Rules & Session Handoff

This file is the source of truth for any AI agent or developer working on **Kotoma** (formerly ReadingSpace; from Japanese *koto* = word, *koma* = comic panel). Read this before making any changes.

## 1. Core Vision & Architecture
- **Local-First, Database-Less**: Zero central server, zero SQLite/Postgres requirement. All user data (library, reading progress, collections/tags, history, achievements, settings, downloaded chapters) is stored as structured local JSON files + media/CBZ/EPUB files on disk.
- **Cross-Platform Parity**:
  - **Desktop (`desktop/`)**: Tauri v2 (Rust backend + Vue 3 + TypeScript + Tailwind CSS).
  - **Mobile (`android/`)**: Native Android (Kotlin + Jetpack Compose + Material 3).
- **Cross-Device Sync**:
  - LAN/Wi-Fi peer-to-peer sync (mDNS/UDP discovery + local HTTP delta sync) between Desktop and Android.
  - Full Export/Import backup (`.zip` / `.json` bundle).

## 2. Content Sources (Free, Content-Returning)
- **Manga Primary**: **MangaDex API** (`https://api.mangadex.org`) called natively from Rust (`reqwest`) and Kotlin (`OkHttp`) with a custom `User-Agent`, rate limiter (<= 5 req/s), and 15-min `at-home/server` URL TTL awareness. Never call MangaDex directly from WebView JS (CORS).
- **Manga Fallback**: Native Rust/Kotlin scrapers modeled after `mangahook-api` (Mangakakalot) and Keiyoushi/Tachiyomi `HttpSource` patterns for licensed/missing titles.
- **Light Novel Primary**: Native Rust/Kotlin site adapters for open/free web-fiction (Royal Road, ScribbleHub, Syosetu, Project Gutenberg/Standard Ebooks) + optional local `lncrawl` sidecar on Desktop.
- **Local Files**: Native CBZ/ZIP and EPUB parsing (`ComicInfo.xml` / `.opf`).
- **Avoid**: `mangareader-api.vercel.app` (metadata only), `web-novel-scraper` (CLI-only), and RapidAPI wrappers (quotas/churn).

## 3. UI/UX & Anti-AI-Slop Rules
- **Aesthetic**: Hybrid of **Ink & Paper** and **Minimalist Tachiyomi/Mihon**, with a **Theme Switcher** (Archival Obsidian Dark, Studio Daylight Light, plus Novel Reader canvas themes: Daylight, Warm Paper, Dusk Slate, OLED Ink).
- **High-Craft Transitions**: Implement purposeful micro-interactions (Skeleton Loader & Reveal, Tap Pill Glide, Search Expand, Input Clear with Dissolve, 3D Tilt, Object Click Momentum, Number Pop-In, Text State Swaps, Icon Swap, Liquid Heart, Checkbox Check, Toggle Squash, Button to Progress, Success Check, Error State Shake, Hold to Confirm, Magnetic Button, Origin-Aware Menu, Dropdown Menu Morph, Toast Open/Close, Clip-Path Reveal).
- **Strict Anti-AI-Slop Guardrails**:
  1. No arrows on every button (reserve arrows for page/chapter navigation only).
  2. No little dots (`·`) between words in UI metadata (use `/` or clean spacing).
  3. No eyebrow spam above headings.
  4. No default cream backgrounds for app chrome (Warm Paper is strictly an opt-in Novel Reader theme).
  5. No Instrument Serif, no single-italic-word headlines, no pills above headlines.
  6. No sparkle icons (`✨`).
  7. No everything-in-a-card (use flat rows with `1px` hairline dividers for chapter lists, settings, queues).
  8. No numbered sections (`01.`, `02.`) and never use the word `"quiet"` in UI copy.
  9. No pulsing green dots (use static crisp icons or exact timestamps).
  10. No blurry hero glows, no colored left borders, no three-icon-cards-in-a-row, no made-up stats, no scroll-triggered section fade-ins, no dithering.

## 4. Feature Scope
- Unified Library (All / Manga / Light Novels) with Custom Collections/Tags & Reading History.
- Dual Reader Engines:
  - **Manga**: Paged RTL, Paged LTR, Double-Page Spread (auto landscape single-page exception), Webtoon Vertical Strip.
  - **Light Novel**: Continuous Scroll & Paginated Book Mode, custom fonts/sizing/margins/themes, `<ruby>` furigana, TTS with sleep timer.
- Offline Downloads Queue with Hold-to-Confirm purge.
- Local Achievement & Reading Stats System (local-only, synced via JSON).
- GitHub Actions release workflow producing Windows (`.msi`/`.exe`) and Android (`.apk`).
