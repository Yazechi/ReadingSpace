# ReadingSpace Architecture

## Monorepo Layout
- `desktop/` — Tauri v2 Desktop App (Rust `src-tauri/` + Vue 3 + TypeScript + Tailwind CSS `src/`)
- `android/` — Native Android App (Kotlin + Jetpack Compose + Material 3)
- `shared/` — Shared JSON data schemas & sync protocol specification
- `.github/workflows/` — CI/CD & GitHub Release automation (Windows `.msi`/`.exe` + Android `.apk`)

## Local-First Storage Schema (`<app_data>/readingspace/`)
- `library.json` — Series metadata, collections/tags, favorite status, per-series reader overrides
- `progress.json` — Chapter/page/scroll progress & reading history timestamps
- `achievements.json` — Local reading stats, streaks, and unlocked achievements
- `settings.json` — Theme, global reader defaults, download preferences, sync device ID
- `downloads/<series_id>/<chapter_id>/` — Cached manga pages (`.webp`/`.jpg`) or novel HTML/EPUB chapters

## LAN / Wi-Fi Sync Protocol
1. **Discovery**: UDP broadcast / mDNS on port `48291` advertising `{ deviceId, deviceName, port, version }`.
2. **Delta Exchange**: Local HTTP server on port `48292` exposing:
   - `GET /sync/manifest` — Returns `{ deviceId, updatedAt, hashes }`
   - `POST /sync/pull` / `POST /sync/push` — Merges `library.json`, `progress.json`, `achievements.json` using last-write-wins per series/chapter with conflict prompt if needed.
3. **Backup**: Export/Import full `.zip` archive containing all JSON files.
