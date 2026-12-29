## ReadingSpace v1.0.5

### Fixes
- **Fixed "Unknown source" when opening chapters**: Corrected the argument order passed to `getChapterContent(seriesId, sourceId, chapterId)` in the desktop Reader so chapters from WeebCentral, MangaKatana, NovelBuddy, Project Gutenberg, Syosetu, and Standard Ebooks open properly.
- **Fixed clicking Browse titles**: Connected `BrowseView`'s `select-source-series` event to `SeriesDetailView` so clicking any cover opens its preview and chapter list.
- **Clearer ISP / SSL error messages**: Walked the full `reqwest` error chain for **MangaDex** and **MangaHook/Natomanga** so SSL/DNS intercepts report clearly instead of raw request errors.

### New Filter Features (Desktop & Android)
- **Comic Type filter**: Filter manga catalogs by `All`, `Manga`, `Manhwa`, `Manhua`, or `OEL`.
- **Status filter**: Filter by `Ongoing`, `Completed`, `Hiatus`, or `Canceled`.
- **Genre & Sort filters**: Live genre and sort filtering on WeebCentral, MangaKatana, and NovelBuddy.
- **NovelBuddy AI / MTL Filter**: Added a **Hide MTL / AI** toggle (filters `isMtl`, `isAi`, and machine-translated/AI-generated metadata client-side alongside server-side status/genre/sort queries).

### UI/UX Revamp (Desktop & Android)
- **New visual system**: Recessed sidebar rail, clearer surface hierarchy, high-contrast neutral primary buttons (`Resume`, `Search`, `Browse Sources`), and separate danger/error accents across all 4 themes (`Archival Obsidian`, `Studio Daylight`, `Dusk Slate`, `Warm Paper`).
- **Physical book covers**: Tighter `5px` print corners, subtle spine crease shading, pointer-tracked 3D tilt, specular glare on hover, and uncluttered artwork at rest.
- **Asymmetric Continue Reading stage**: Featured spotlight for your latest read with a magnetic `Resume` button plus a frameless horizontal shelf of recent covers with flush progress hairlines.
- **Fanned Card Stack Collections**: Hover over any shelf stack in Library to fan out its covers.
- **Source Switcher Popover**: Replaced the noisy 9-pill status bar in Browse with a single clean source switcher dropdown showing live status icons and `Check All Sources`.
- **High-craft motion**: Added `IconSwap`, `OriginMenu`, `CollectionStackCard`, `useCoverTilt`, `useMagnetic`, `.number-pop` counters, `Text State Swap`, SVG `Success Check` draw-in, `Input Clear Dissolve`, and `view-swap` transitions.

### Downloads
- **Windows (10/11)**: `ReadingSpace_<version>_x64-setup.exe` or `.msi`
- **Android (8.0+)**: `ReadingSpace_<version>-android-debug.apk`
