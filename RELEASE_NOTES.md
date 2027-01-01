## Kotoma v1.1.0

**ReadingSpace is now Kotoma** — from Japanese *koto* (word) and *koma* (comic panel). A local-first manga and light novel reader for Windows and Android with zero central servers.

### Rebrand, App Icon & Credits
- **New Name (`Kotoma`)**: Renamed across Windows desktop (`com.kotoma.app`), Android (`com.kotoma.app`), window titles, manifests, backup archive filenames, and documentation.
- **Seamless Migration**: Existing local data under `readingspace/` is automatically migrated to `kotoma/` on startup, and LAN sync remains compatible with older `ReadingSpace` peers during upgrade.
- **New App Icon**: Minimalist open-book mark with a folded crimson bookmark ribbon generated for all Windows (`.ico` / PNG) and Android (`mdpi`–`xxxhdpi`, square & round) densities.
- **About & Credits**: Added an About Kotoma section in Settings on both Windows and Android with direct links to [Yazechi](https://github.com/Yazechi) and the [GitHub repository](https://github.com/Yazechi/Kotoma).

### Android Parity
- **Grouped Source Switcher Dropdown**: Clean dropdown grouping Manga and Light Novels & Books with live health status indicators and `Check All Sources`.
- **Full Browse Filters Bottom Sheet**: Added Sort Order, Comic Type (`Manga`, `Manhwa`, `Manhua`, `OEL`), Status, Genre, and `Hide MTL / AI` toggle.
- **All Sources Search & Pagination**: Toggle between `This Source` and `All Sources`, plus `Load More` pagination.
- **Library & Series Detail Upgrades**: Added Library Sort dropdown and `Unread Only` chip, chapter filters (`All` / `Unread` / `Downloaded`), `Download Next 5`, and `Other Sources` quick search.

### Faster Images, Real Data Saver & Panel Loading Fixes
- **Desktop Image Proxy Upgrade**: Added per-host concurrency limiting (6 concurrent requests), connection pooling, 3-attempt transient retry with backoff, expanded CDN `Referer` rules, a 250 MB disk cache, and real server-side image downscaling/JPEG compression when Data Saver is enabled.
- **Webtoon & Paged Panel Reliability**: Fixed collapsed/missing panels with `autoHeight` eager loading, background preloading of the next 3 pages, automatic retry, and manual tap/click retry states on both platforms.
- **Android Image Pipeline**: Configured Coil memory cache (25%) and disk cache (120 MB), OkHttp connection pooling, transient retries, and real Data Saver downsampling (`RGB_565` + bounded dimensions).
- **Cache Controls**: Added image disk cache size display and Clear Cache action in Settings on both Windows and Android.

### Novel Crash Fixes
- **HTML Sanitization & Size Caps**: Stripped executable/heavy tags (`<script>`, `<style>`, `<iframe>`, `<svg>`) and unsafe attributes while preserving `<ruby>` furigana and capping rendered chapter payloads.
- **Chunked Public-Domain Books**: Split large Project Gutenberg (10 parts) and Standard Ebooks (8 parts) titles into cached sections on both Windows and Android instead of loading entire books into memory at once.
- **Android Stability**: Added bounded HTTP body reads (4 MB cap), paragraph chunking for `LazyColumn`, guarded `TextToSpeech` lifecycle/utterance limits, debounced progress writes, and background disk saves.

### New Content Sources
- **MangaPill** (Windows & Android) — Fast HTML manga and manhwa source.
- **FreeWebNovel** (Windows & Android) — Large English light and web novel catalog.
- **MangaHook / Natomanga** (Android parity).

### Reader Enhancements & Achievements
- **Desktop Reader**: Working Paginated Book Mode, chapter picker dropdown, keyboard shortcuts overlay (`?`), estimated reading time, chunked TTS playback, and in-reader Data Saver toggle.
- **Android Reader**: Novel font family switcher (`Serif` / `Sans` / `Mono`), estimated reading time, and in-reader Data Saver toggle.
- **Expanded Achievements**: Added 11–12 new milestones covering chapter counts up to 250, page milestones up to 5,000, library curation, favorites, dual manga+novel readers, offline downloads, collections, and 3/7/30-day streaks.

### Downloads
- **Windows (10/11)**: `Kotoma_1.1.0-windows-x64-setup.exe` or `Kotoma_1.1.0-windows-x64.msi`
- **Android (8.0+)**: `Kotoma_1.1.0-android.apk`
