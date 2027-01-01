import { defineStore } from "pinia";
import { ref } from "vue";
import { invoke } from "@tauri-apps/api/core";
import type {
  Achievement,
  AchievementsData,
  AppTheme,
  BrowseFilters,
  ChapterContent,
  ChapterProgress,
  DownloadItem,
  LibraryData,
  PeerDevice,
  ProgressData,
  ReaderOverride,
  Series,
  SettingsData,
  SourceChapter,
  SourceHealthStatus,
  SourceInfo,
  SourceSeries,
  SyncResult,
  ToastItem,
} from "../types";

export const isTauri = () =>
  typeof window !== "undefined" && "__TAURI_INTERNALS__" in window;

const DEFAULT_SOURCES: SourceInfo[] = [
  {
    id: "weebcentral",
    name: "WeebCentral",
    mediaType: "manga",
    baseUrl: "https://weebcentral.com",
    status: "unknown",
    isDefault: true,
    referer: "https://weebcentral.com/",
  },
  {
    id: "mangakatana",
    name: "MangaKatana",
    mediaType: "manga",
    baseUrl: "https://mangakatana.com",
    status: "unknown",
    referer: "https://mangakatana.com/",
  },
  {
    id: "mangapill",
    name: "MangaPill",
    mediaType: "manga",
    baseUrl: "https://mangapill.com",
    status: "unknown",
    referer: "https://mangapill.com/",
  },
  {
    id: "mangadex",
    name: "MangaDex",
    mediaType: "manga",
    baseUrl: "https://api.mangadex.org",
    status: "unknown",
    referer: "https://mangadex.org/",
  },
  {
    id: "mangahook",
    name: "MangaHook",
    mediaType: "manga",
    baseUrl: "https://mangakakalot.com",
    status: "unknown",
    referer: "https://mangakakalot.com/",
  },
  {
    id: "novelbuddy",
    name: "NovelBuddy",
    mediaType: "novel",
    baseUrl: "https://novelbuddy.me",
    status: "unknown",
    isDefault: true,
    referer: "https://novelbuddy.me/",
  },
  {
    id: "freewebnovel",
    name: "FreeWebNovel",
    mediaType: "novel",
    baseUrl: "https://freewebnovel.com",
    status: "unknown",
    referer: "https://freewebnovel.com/",
  },
  {
    id: "gutendex",
    name: "Project Gutenberg",
    mediaType: "novel",
    baseUrl: "https://gutendex.com",
    status: "unknown",
    referer: "https://www.gutenberg.org/",
  },
  {
    id: "syosetu",
    name: "Syosetu",
    mediaType: "novel",
    baseUrl: "https://ncode.syosetu.com",
    status: "unknown",
    referer: "https://ncode.syosetu.com/",
  },
  {
    id: "standardebooks",
    name: "Standard Ebooks",
    mediaType: "novel",
    baseUrl: "https://standardebooks.org",
    status: "unknown",
    referer: "https://standardebooks.org/",
  },
  {
    id: "royalroad",
    name: "Royal Road",
    mediaType: "novel",
    baseUrl: "https://www.royalroad.com",
    status: "unknown",
    referer: "https://www.royalroad.com/",
  },
];

const DEFAULT_ACHIEVEMENTS: Achievement[] = [
  { id: "first-chapter", title: "First Chapter", description: "Complete your first chapter", progress: 0, target: 1 },
  { id: "bookworm-10", title: "Avid Reader", description: "Complete 10 chapters", progress: 0, target: 10 },
  { id: "bookworm-50", title: "Marathoner", description: "Complete 50 chapters", progress: 0, target: 50 },
  { id: "bookworm-100", title: "Centurion", description: "Complete 100 chapters", progress: 0, target: 100 },
  { id: "bookworm-250", title: "Archivist", description: "Complete 250 chapters", progress: 0, target: 250 },
  { id: "pages-100", title: "Page Turner", description: "Read 100 pages", progress: 0, target: 100 },
  { id: "pages-500", title: "Ink Explorer", description: "Read 500 pages", progress: 0, target: 500 },
  { id: "pages-1000", title: "Thousand Panels", description: "Read 1,000 pages", progress: 0, target: 1000 },
  { id: "pages-5000", title: "Panel Master", description: "Read 5,000 pages", progress: 0, target: 5000 },
  { id: "collector-5", title: "Curator", description: "Add 5 series to your library", progress: 0, target: 5 },
  { id: "collector-20", title: "Librarian", description: "Add 20 series to your library", progress: 0, target: 20 },
  { id: "collector-50", title: "Grand Shelf", description: "Add 50 series to your library", progress: 0, target: 50 },
  { id: "favorites-5", title: "Inner Circle", description: "Favorite 5 series in your library", progress: 0, target: 5 },
  { id: "dual-reader", title: "Both Worlds", description: "Save both a manga and a light novel", progress: 0, target: 2 },
  { id: "offline-5", title: "Offline Ready", description: "Download 5 chapters for offline reading", progress: 0, target: 5 },
  { id: "collections-5", title: "Shelf Organizer", description: "Maintain 5 collections", progress: 0, target: 5 },
  { id: "streak-3", title: "Three-Day Flow", description: "Read on 3 consecutive days", progress: 0, target: 3 },
  { id: "streak-7", title: "Consistent Reader", description: "Maintain a 7-day reading streak", progress: 0, target: 7 },
  { id: "streak-30", title: "Unbroken Habit", description: "Maintain a 30-day reading streak", progress: 0, target: 30 },
];

function todayIso(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function yesterdayIso(): string {
  const dt = new Date();
  dt.setDate(dt.getDate() - 1);
  const y = dt.getFullYear();
  const m = String(dt.getMonth() + 1).padStart(2, "0");
  const d = String(dt.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function safeJsonParse<T>(raw: string | null, fallback: T): T {
  if (!raw) return fallback;
  try {
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

export function normalizeSourceStatus(src: Partial<SourceInfo>): SourceHealthStatus {
  const raw = String(src.status ?? "").toLowerCase();
  const msg = String(src.message ?? "").toLowerCase();
  if (raw === "checking") return "checking";
  if (raw === "online" || raw === "ok" || raw === "healthy" || src.healthy === true) return "online";
  if (raw === "cloudflare" || msg.includes("cloudflare") || msg.includes("403")) return "cloudflare";
  if (
    raw === "blocked" ||
    raw === "isp-blocked" ||
    msg.includes("isp") ||
    msg.includes("blocked") ||
    msg.includes("reset") ||
    msg.includes("refused")
  ) {
    return "blocked";
  }
  if (raw === "offline" || raw === "error" || raw === "down" || src.healthy === false) return "offline";
  return "unknown";
}

function mergeAchievements(existing: Achievement[]): Achievement[] {
  const byId = new Map(existing.map((a) => [a.id, a]));
  return DEFAULT_ACHIEVEMENTS.map((def) => {
    const found = byId.get(def.id);
    if (!found) return { ...def };
    return {
      ...def,
      progress: found.progress ?? 0,
      unlockedAt: found.unlockedAt,
    };
  });
}

export const useAppStore = defineStore("app", () => {
  const library = ref<LibraryData>({
    series: [],
    collections: ["Reading", "Completed", "Plan to Read"],
    updatedAt: Date.now(),
  });

  const progress = ref<ProgressData>({
    items: {},
    history: [],
    updatedAt: Date.now(),
  });

  const achievements = ref<AchievementsData>({
    chaptersRead: 0,
    pagesRead: 0,
    streakDays: 0,
    lastReadDate: "",
    unlocked: DEFAULT_ACHIEVEMENTS.map((a) => ({ ...a })),
    updatedAt: Date.now(),
  });

  const settings = ref<SettingsData>({
    theme: "obsidian",
    defaultMangaMode: "paged-rtl",
    defaultNovelMode: "novel-scroll",
    defaultNovelFont: "literata",
    incognito: false,
    deviceId: typeof crypto !== "undefined" && crypto.randomUUID ? crypto.randomUUID() : "desktop-local",
    deviceName: "Kotoma Desktop",
    dataSaver: false,
  });

  const downloads = ref<DownloadItem[]>([]);
  const downloadsSizeBytes = ref<number>(0);
  const imageCacheSizeBytes = ref<number>(0);
  const sources = ref<SourceInfo[]>(DEFAULT_SOURCES.map((s) => ({ ...s })));
  const imageProxyPort = ref<number>(0);
  const syncServerPort = ref<number>(0);
  const lastSyncedAt = ref<number | null>(null);
  const toasts = ref<ToastItem[]>([]);
  const initialized = ref(false);

  // Toast queue with optional Undo action
  function showToast(
    message: string,
    type: "info" | "error" | "success" = "info",
    options?: { actionLabel?: string; onAction?: () => void; durationMs?: number }
  ) {
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
    const item: ToastItem = {
      id,
      message,
      type,
      actionLabel: options?.actionLabel,
      onAction: options?.onAction,
    };
    toasts.value = [...toasts.value.slice(-3), item];
    const duration = options?.durationMs ?? (options?.onAction ? 5200 : 3400);
    setTimeout(() => {
      dismissToast(id);
    }, duration);
  }

  function dismissToast(id: string) {
    toasts.value = toasts.value.filter((t) => t.id !== id);
  }

  function applyTheme(theme: AppTheme) {
    settings.value.theme = theme;
    if (typeof document !== "undefined") {
      document.documentElement.setAttribute("data-theme", theme);
    }
  }

  function proxiedImageUrl(url: string | undefined, referer?: string, maxWidth = 0): string {
    if (!url) return "";
    if (
      url.startsWith("data:") ||
      url.startsWith("blob:") ||
      url.startsWith("http://127.0.0.1:") ||
      url.startsWith("https://127.0.0.1:") ||
      url.startsWith("asset:")
    ) {
      return url;
    }
    if (isTauri() && imageProxyPort.value > 0) {
      const params = [
        `url=${encodeURIComponent(url)}`,
        `referer=${encodeURIComponent(referer || "")}`,
      ];
      if (settings.value.dataSaver) {
        params.push("saver=1");
        if (maxWidth > 0) params.push(`w=${Math.round(maxWidth)}`);
      }
      return `http://127.0.0.1:${imageProxyPort.value}/img?${params.join("&")}`;
    }
    return url;
  }

  function syncAchievementTargets(silent = false) {
    const data = achievements.value;
    const libCount = library.value.series.length;
    const favCount = library.value.series.filter((s) => s.favorite).length;
    const hasManga = library.value.series.some((s) => s.mediaType === "manga") ? 1 : 0;
    const hasNovel = library.value.series.some((s) => s.mediaType === "novel") ? 1 : 0;
    const offlineCount = downloads.value.filter((d) => d.status === "completed").length;
    const colCount = library.value.collections.length;

    const targets: Record<string, number> = {
      "first-chapter": data.chaptersRead,
      "bookworm-10": data.chaptersRead,
      "bookworm-50": data.chaptersRead,
      "bookworm-100": data.chaptersRead,
      "bookworm-250": data.chaptersRead,
      "pages-100": data.pagesRead,
      "pages-500": data.pagesRead,
      "pages-1000": data.pagesRead,
      "pages-5000": data.pagesRead,
      "collector-5": libCount,
      "collector-20": libCount,
      "collector-50": libCount,
      "favorites-5": favCount,
      "dual-reader": hasManga + hasNovel,
      "offline-5": offlineCount,
      "collections-5": colCount,
      "streak-3": data.streakDays,
      "streak-7": data.streakDays,
      "streak-30": data.streakDays,
    };

    for (const ach of data.unlocked) {
      const next = targets[ach.id] ?? ach.progress;
      ach.progress = Math.max(0, next);
      if (!ach.unlockedAt && ach.progress >= ach.target) {
        ach.unlockedAt = Date.now();
        if (!silent) {
          showToast(`Achievement unlocked: ${ach.title}`, "success");
        }
      }
    }
  }

  async function init() {
    if (isTauri()) {
      try {
        const [libRes, progRes, achRes, setRes] = await Promise.all([
          invoke<LibraryData>("get_library"),
          invoke<ProgressData>("get_progress"),
          invoke<AchievementsData>("get_achievements"),
          invoke<SettingsData>("get_settings"),
        ]);
        if (libRes) library.value = libRes;
        if (progRes) progress.value = progRes;
        if (achRes) {
          achievements.value = {
            ...achRes,
            unlocked: mergeAchievements(achRes.unlocked || []),
          };
        }
        if (setRes) {
          settings.value = { ...settings.value, ...setRes };
        }
      } catch (e) {
        console.error("Tauri storage init error:", e);
      }

      // Optional newer backend commands called independently so partial upgrades never block init
      try {
        const port = await invoke<number>("get_image_proxy_port");
        if (typeof port === "number" && port > 0) imageProxyPort.value = port;
      } catch {
        // Proxy command optional in fallback
      }

      try {
        const syncPort = await invoke<number>("get_sync_server_port");
        if (typeof syncPort === "number" && syncPort > 0) syncServerPort.value = syncPort;
      } catch {
        // Optional
      }

      try {
        const dl = await invoke<DownloadItem[]>("get_downloads");
        if (Array.isArray(dl)) downloads.value = dl;
      } catch {
        // Optional
      }

      try {
        const size = await invoke<number>("get_downloads_size");
        if (typeof size === "number") downloadsSizeBytes.value = size;
      } catch {
        // Optional
      }

      await refreshImageCacheSize();
      await fetchSources();
    } else {
      library.value = safeJsonParse<LibraryData>(localStorage.getItem("rs_library"), library.value);
      progress.value = safeJsonParse<ProgressData>(localStorage.getItem("rs_progress"), progress.value);
      const savedAch = safeJsonParse<AchievementsData | null>(localStorage.getItem("rs_achievements"), null);
      if (savedAch) {
        achievements.value = {
          ...savedAch,
          unlocked: mergeAchievements(savedAch.unlocked || []),
        };
      }
      settings.value = {
        ...settings.value,
        ...safeJsonParse<Partial<SettingsData>>(localStorage.getItem("rs_settings"), {}),
      };
      downloads.value = safeJsonParse<DownloadItem[]>(localStorage.getItem("rs_downloads"), []);
      const synced = localStorage.getItem("rs_last_synced");
      if (synced) lastSyncedAt.value = Number(synced) || null;
    }

    syncAchievementTargets(true);
    applyTheme(settings.value.theme || "obsidian");
    initialized.value = true;
  }

  async function persistLibrary() {
    library.value.updatedAt = Date.now();
    if (isTauri()) {
      await invoke("save_library", { data: library.value });
    } else {
      localStorage.setItem("rs_library", JSON.stringify(library.value));
    }
  }

  async function persistProgress() {
    progress.value.updatedAt = Date.now();
    if (isTauri()) {
      await invoke("save_progress", { data: progress.value });
    } else {
      localStorage.setItem("rs_progress", JSON.stringify(progress.value));
    }
  }

  async function persistAchievements() {
    achievements.value.updatedAt = Date.now();
    if (isTauri()) {
      await invoke("save_achievements", { data: achievements.value });
    } else {
      localStorage.setItem("rs_achievements", JSON.stringify(achievements.value));
    }
  }

  async function persistSettings() {
    if (isTauri()) {
      await invoke("save_settings", { data: settings.value });
    } else {
      localStorage.setItem("rs_settings", JSON.stringify(settings.value));
    }
  }

  async function persistDownloads() {
    if (isTauri()) {
      try {
        await invoke("save_downloads", { data: downloads.value });
      } catch {
        // Backend may persist internally
      }
    } else {
      localStorage.setItem("rs_downloads", JSON.stringify(downloads.value));
    }
  }

  // Library helpers
  function isInLibrary(sourceId: string, externalId: string): boolean {
    return library.value.series.some(
      (s) => s.sourceId === sourceId && s.externalId === externalId
    );
  }

  function findLibrarySeries(sourceId: string, externalId: string): Series | undefined {
    return library.value.series.find(
      (s) => s.sourceId === sourceId && s.externalId === externalId
    );
  }

  async function addSeriesToLibrary(src: SourceSeries, collection = "Reading"): Promise<Series> {
    const exists = findLibrarySeries(src.sourceId, src.externalId);
    if (exists) {
      return exists;
    }
    const newSeries: Series = {
      id: `${src.sourceId}:${src.externalId}`,
      sourceId: src.sourceId,
      externalId: src.externalId,
      title: src.title,
      author: src.author || "Unknown Author",
      coverUrl: src.coverUrl,
      synopsis: src.synopsis || "",
      status: src.status || "Unknown",
      mediaType: src.mediaType,
      tags: Array.isArray(src.tags) ? src.tags : [],
      collections: collection ? [collection] : ["Reading"],
      favorite: false,
      unreadCount: 0,
      totalChapters: 0,
      addedAt: Date.now(),
      updatedAt: Date.now(),
      referer: src.referer,
    };
    library.value.series.unshift(newSeries);
    syncAchievementTargets();
    await Promise.all([persistLibrary(), persistAchievements()]);
    showToast(`Added "${src.title}" to Library`, "success");
    return newSeries;
  }

  async function removeSeries(seriesId: string) {
    const snapshot = library.value.series.find((s) => s.id === seriesId);
    if (!snapshot) return;
    library.value.series = library.value.series.filter((s) => s.id !== seriesId);
    await persistLibrary();
    showToast(`Removed "${snapshot.title}"`, "info", {
      actionLabel: "Undo",
      onAction: async () => {
        library.value.series.unshift(snapshot);
        syncAchievementTargets(true);
        await Promise.all([persistLibrary(), persistAchievements()]);
        showToast(`Restored "${snapshot.title}"`, "success");
      },
    });
  }

  async function bulkRemoveSeries(seriesIds: string[]) {
    const idSet = new Set(seriesIds);
    const removed = library.value.series.filter((s) => idSet.has(s.id));
    if (removed.length === 0) return;
    library.value.series = library.value.series.filter((s) => !idSet.has(s.id));
    await persistLibrary();
    showToast(`Removed ${removed.length} series`, "info", {
      actionLabel: "Undo",
      onAction: async () => {
        library.value.series = [...removed, ...library.value.series];
        await persistLibrary();
        showToast(`Restored ${removed.length} series`, "success");
      },
    });
  }

  async function toggleFavorite(seriesId: string) {
    const s = library.value.series.find((item) => item.id === seriesId);
    if (s) {
      s.favorite = !s.favorite;
      s.updatedAt = Date.now();
      await persistLibrary();
    }
  }

  async function createCollection(name: string): Promise<boolean> {
    const trimmed = name.trim();
    if (!trimmed) return false;
    if (library.value.collections.some((c) => c.toLowerCase() === trimmed.toLowerCase())) {
      showToast("Collection already exists", "error");
      return false;
    }
    library.value.collections.push(trimmed);
    await persistLibrary();
    showToast(`Created collection "${trimmed}"`, "success");
    return true;
  }

  async function setSeriesCollections(seriesId: string, collections: string[]) {
    const s = library.value.series.find((item) => item.id === seriesId);
    if (!s) return;
    s.collections = [...collections];
    s.updatedAt = Date.now();
    await persistLibrary();
  }

  async function bulkMoveToCollection(seriesIds: string[], collection: string) {
    const idSet = new Set(seriesIds);
    for (const s of library.value.series) {
      if (idSet.has(s.id)) {
        if (!s.collections.includes(collection)) {
          s.collections = [...s.collections, collection];
        }
        s.updatedAt = Date.now();
      }
    }
    await persistLibrary();
    showToast(`Moved ${seriesIds.length} series to "${collection}"`, "success");
  }

  async function bulkMarkCompleted(seriesIds: string[]) {
    const idSet = new Set(seriesIds);
    for (const s of library.value.series) {
      if (idSet.has(s.id)) {
        s.collections = Array.from(new Set([...s.collections.filter((c) => c !== "Reading" && c !== "Plan to Read"), "Completed"]));
        s.unreadCount = 0;
        s.updatedAt = Date.now();
      }
    }
    await persistLibrary();
    showToast(`Marked ${seriesIds.length} series completed`, "success");
  }

  async function updateSeriesReaderOverride(seriesId: string, override: ReaderOverride | undefined) {
    const s = library.value.series.find((item) => item.id === seriesId);
    if (!s) return;
    s.readerOverride = override ? { ...override } : undefined;
    s.updatedAt = Date.now();
    await persistLibrary();
    showToast("Saved reader overrides for this series", "success");
  }

  async function syncSeriesChapterMeta(seriesId: string, totalChapters: number) {
    const s = library.value.series.find((item) => item.id === seriesId);
    if (!s) return;
    const completedCount = Object.values(progress.value.items).filter(
      (p) => p.seriesId === seriesId && p.completed
    ).length;
    s.totalChapters = totalChapters;
    s.unreadCount = Math.max(0, totalChapters - completedCount);
    await persistLibrary();
  }

  // Real progress + achievement tracking
  function getSeriesLatestProgress(seriesId: string): ChapterProgress | null {
    const matches = Object.values(progress.value.items).filter(
      (item) => item.seriesId === seriesId
    );
    if (matches.length === 0) return null;
    return matches.sort((a, b) => b.updatedAt - a.updatedAt)[0];
  }

  function getSeriesProgressPercent(seriesId: string): number {
    const series = library.value.series.find((s) => s.id === seriesId);
    const items = Object.values(progress.value.items).filter((p) => p.seriesId === seriesId);
    if (items.length === 0) return 0;

    if (series && series.totalChapters > 0) {
      const completed = items.filter((p) => p.completed).length;
      return Math.min(100, Math.round((completed / series.totalChapters) * 100));
    }

    const latest = items.sort((a, b) => b.updatedAt - a.updatedAt)[0];
    if (latest.completed) return 100;
    if (latest.scrollPercent > 0) return Math.min(99, Math.round(latest.scrollPercent));
    if (latest.totalPages > 0) {
      return Math.min(99, Math.round(((latest.currentPage + 1) / latest.totalPages) * 100));
    }
    return 0;
  }

  function getSeriesCompletedCount(seriesId: string): number {
    return Object.values(progress.value.items).filter(
      (p) => p.seriesId === seriesId && p.completed
    ).length;
  }

  async function updateChapterProgress(
    seriesId: string,
    chapterId: string,
    chapterNumber: string,
    chapterTitle: string,
    currentPage: number,
    totalPages: number,
    scrollPercent: number,
    completed: boolean,
    skipHistory = false
  ) {
    if (settings.value.incognito) return;

    const key = `${seriesId}:${chapterId}`;
    const prev = progress.value.items[key];
    const wasCompleted = prev?.completed ?? false;
    const prevPage = prev?.currentPage ?? -1;

    progress.value.items[key] = {
      seriesId,
      chapterId,
      chapterNumber,
      chapterTitle,
      currentPage,
      totalPages,
      scrollPercent,
      completed: completed || wasCompleted,
      updatedAt: Date.now(),
    };

    if (!skipHistory) {
      progress.value.history = [
        seriesId,
        ...progress.value.history.filter((id) => id !== seriesId),
      ].slice(0, 60);
    }

    // Increment real achievement & streak counters
    let achChanged = false;
    const today = todayIso();

    if (currentPage > prevPage && totalPages > 0 && currentPage >= 0) {
      const deltaPages = prevPage < 0 ? (currentPage > 0 ? currentPage : 1) : currentPage - prevPage;
      if (deltaPages > 0 && deltaPages < 500) {
        achievements.value.pagesRead += deltaPages;
        achChanged = true;
      }
    }

    if (completed && !wasCompleted) {
      achievements.value.chaptersRead += 1;
      // Update unread count on series if present
      const s = library.value.series.find((item) => item.id === seriesId);
      if (s && s.totalChapters > 0) {
        s.unreadCount = Math.max(0, s.totalChapters - getSeriesCompletedCount(seriesId));
      }
      achChanged = true;
    }

    if (achChanged || !achievements.value.lastReadDate) {
      if (achievements.value.lastReadDate !== today) {
        if (achievements.value.lastReadDate === yesterdayIso()) {
          achievements.value.streakDays += 1;
        } else {
          achievements.value.streakDays = 1;
        }
        achievements.value.lastReadDate = today;
        achChanged = true;
      }
    }

    if (achChanged) {
      syncAchievementTargets();
      await Promise.all([persistProgress(), persistAchievements()]);
    } else {
      await persistProgress();
    }
  }

  async function toggleChapterRead(
    seriesId: string,
    chapter: SourceChapter,
    markRead: boolean
  ) {
    if (settings.value.incognito) {
      showToast("Incognito mode is active — progress not recorded", "info");
      return;
    }
    const key = `${seriesId}:${chapter.id}`;
    const prev = progress.value.items[key];
    const wasCompleted = prev?.completed ?? false;

    if (markRead) {
      progress.value.items[key] = {
        seriesId,
        chapterId: chapter.id,
        chapterNumber: chapter.number,
        chapterTitle: chapter.title,
        currentPage: prev?.totalPages ? Math.max(0, prev.totalPages - 1) : 0,
        totalPages: prev?.totalPages || 1,
        scrollPercent: 100,
        completed: true,
        updatedAt: Date.now(),
      };
      if (!wasCompleted) {
        achievements.value.chaptersRead += 1;
        const today = todayIso();
        if (achievements.value.lastReadDate !== today) {
          achievements.value.streakDays =
            achievements.value.lastReadDate === yesterdayIso()
              ? achievements.value.streakDays + 1
              : 1;
          achievements.value.lastReadDate = today;
        }
      }
    } else if (prev) {
      progress.value.items[key] = {
        ...prev,
        completed: false,
        scrollPercent: 0,
        currentPage: 0,
        updatedAt: Date.now(),
      };
      if (wasCompleted && achievements.value.chaptersRead > 0) {
        achievements.value.chaptersRead -= 1;
      }
    }

    const s = library.value.series.find((item) => item.id === seriesId);
    if (s && s.totalChapters > 0) {
      s.unreadCount = Math.max(0, s.totalChapters - getSeriesCompletedCount(seriesId));
      await persistLibrary();
    }

    syncAchievementTargets();
    await Promise.all([persistProgress(), persistAchievements()]);
  }

  // Sources API
  async function fetchSources(): Promise<SourceInfo[]> {
    if (isTauri()) {
      try {
        const list = await invoke<SourceInfo[]>("list_sources");
        if (Array.isArray(list) && list.length > 0) {
          sources.value = list.map((item) => ({
            ...item,
            status: normalizeSourceStatus(item),
          }));
          return sources.value;
        }
      } catch {
        // Use defaults
      }
    }
    return sources.value;
  }

  async function checkSourceHealth(sourceId: string): Promise<SourceInfo> {
    const idx = sources.value.findIndex((s) => s.id === sourceId);
    if (idx >= 0) {
      sources.value[idx] = { ...sources.value[idx], status: "checking" };
    }
    if (isTauri()) {
      try {
        const res = await invoke<SourceInfo>("check_source_health", { sourceId });
        const normalized: SourceInfo = {
          ...res,
          id: res.id || sourceId,
          status: normalizeSourceStatus(res),
        };
        if (idx >= 0) {
          sources.value[idx] = { ...sources.value[idx], ...normalized };
        }
        return normalized;
      } catch (e) {
        const msg = String(e);
        const status = normalizeSourceStatus({ message: msg, healthy: false });
        if (idx >= 0) {
          sources.value[idx] = {
            ...sources.value[idx],
            status: status === "unknown" ? "offline" : status,
            message: msg,
          };
          return sources.value[idx];
        }
      }
    }
    // Browser preview cannot reach cross-origin sources directly
    if (idx >= 0) {
      sources.value[idx] = {
        ...sources.value[idx],
        status: "unknown",
        message: "Health checks run in desktop runtime",
      };
      return sources.value[idx];
    }
    return {
      id: sourceId,
      name: sourceId,
      mediaType: "manga",
      status: "unknown",
    };
  }

  async function checkAllSourcesHealth() {
    await Promise.all(sources.value.map((s) => checkSourceHealth(s.id)));
  }

  async function getPopularSource(
    sourceId: string,
    page = 1,
    filters?: BrowseFilters
  ): Promise<SourceSeries[]> {
    if (isTauri()) {
      return await invoke<SourceSeries[]>("get_popular_source", {
        sourceId,
        page,
        filters: filters || null,
      });
    }
    return [];
  }

  async function searchSource(
    sourceId: string,
    query: string,
    page = 1,
    filters?: BrowseFilters
  ): Promise<SourceSeries[]> {
    if (isTauri()) {
      try {
        return await invoke<SourceSeries[]>("search_source", {
          sourceId,
          query,
          page,
          filters: filters || null,
        });
      } catch {
        return await invoke<SourceSeries[]>("search_source", { sourceId, query });
      }
    }
    return [];
  }

  async function getSourceDetails(sourceId: string, externalId: string): Promise<SourceSeries | null> {
    if (isTauri()) {
      try {
        return await invoke<SourceSeries>("get_source_details", { sourceId, externalId });
      } catch {
        return null;
      }
    }
    return null;
  }

  async function getSourceChapters(sourceId: string, externalId: string): Promise<SourceChapter[]> {
    if (isTauri()) {
      return await invoke<SourceChapter[]>("get_source_chapters", { sourceId, externalId });
    }
    return [];
  }

  async function getChapterContent(
    seriesId: string,
    sourceId: string,
    chapterId: string
  ): Promise<ChapterContent> {
    if (isTauri()) {
      // Check offline downloaded content first
      try {
        const offline = await invoke<ChapterContent | null>("get_downloaded_chapter_content", {
          seriesId,
          chapterId,
        });
        if (offline && (offline.pages?.length > 0 || offline.htmlContent)) {
          return offline;
        }
      } catch {
        // Fall through to online fetch
      }
      return await invoke<ChapterContent>("get_chapter_content", {
        sourceId,
        chapterId,
        dataSaver: settings.value.dataSaver,
      });
    }
    return { mediaType: "manga", pages: [] };
  }

  // Downloads API
  function getDownloadForChapter(seriesId: string, chapterId: string): DownloadItem | undefined {
    return downloads.value.find(
      (d) => d.seriesId === seriesId && d.chapterId === chapterId
    );
  }

  async function refreshImageCacheSize() {
    if (isTauri()) {
      try {
        const bytes = await invoke<number>("get_image_cache_size");
        if (typeof bytes === "number") imageCacheSizeBytes.value = bytes;
      } catch {
        // Optional
      }
    }
  }

  async function clearImageCache() {
    if (isTauri()) {
      try {
        await invoke<number>("clear_image_cache");
        imageCacheSizeBytes.value = 0;
        showToast("Cleared cached images", "success");
      } catch (e) {
        showToast(`Failed to clear image cache: ${String(e)}`, "error");
      }
    }
  }

  async function refreshDownloadsSize() {
    if (isTauri()) {
      try {
        const bytes = await invoke<number>("get_downloads_size");
        if (typeof bytes === "number") downloadsSizeBytes.value = bytes;
      } catch {
        // ignore
      }
    } else {
      downloadsSizeBytes.value = downloads.value.reduce(
        (acc, d) => acc + (d.sizeBytes || 0),
        0
      );
    }
  }

  async function downloadChapter(series: Series, chapter: SourceChapter): Promise<DownloadItem | null> {
    const id = `${series.id}:${chapter.id}`;
    const existingIdx = downloads.value.findIndex((d) => d.id === id);
    const placeholder: DownloadItem = {
      id,
      seriesId: series.id,
      seriesTitle: series.title,
      seriesCoverUrl: series.coverUrl,
      sourceId: series.sourceId,
      chapterId: chapter.id,
      chapterNumber: chapter.number,
      chapterTitle: chapter.title,
      mediaType: series.mediaType,
      status: "downloading",
      progress: 12,
      createdAt: Date.now(),
      updatedAt: Date.now(),
    };
    if (existingIdx >= 0) {
      downloads.value[existingIdx] = placeholder;
    } else {
      downloads.value.unshift(placeholder);
    }

    if (isTauri()) {
      try {
        const result = await invoke<DownloadItem>("download_chapter", {
          series,
          chapter,
          dataSaver: settings.value.dataSaver,
        });
        const idx = downloads.value.findIndex((d) => d.id === id);
        const merged: DownloadItem = {
          ...placeholder,
          ...(result || {}),
          status: result?.status || "completed",
          progress: result?.progress ?? 100,
          updatedAt: Date.now(),
        };
        if (idx >= 0) downloads.value[idx] = merged;
        else downloads.value.unshift(merged);
        await Promise.all([persistDownloads(), refreshDownloadsSize()]);
        showToast(`Downloaded Ch. ${chapter.number} of ${series.title}`, "success");
        return merged;
      } catch (e) {
        const idx = downloads.value.findIndex((d) => d.id === id);
        if (idx >= 0) {
          downloads.value[idx] = {
            ...downloads.value[idx],
            status: "failed",
            error: String(e),
            updatedAt: Date.now(),
          };
        }
        await persistDownloads();
        showToast(`Download failed: ${String(e)}`, "error");
        return null;
      }
    } else {
      // Browser preview: mark failed cleanly with honest message
      const idx = downloads.value.findIndex((d) => d.id === id);
      if (idx >= 0) {
        downloads.value[idx] = {
          ...downloads.value[idx],
          status: "failed",
          progress: 0,
          error: "Offline downloads require the desktop app",
          updatedAt: Date.now(),
        };
      }
      showToast("Offline downloads require the Kotoma desktop runtime", "info");
      return null;
    }
  }

  async function toggleDownloadPause(downloadId: string) {
    const item = downloads.value.find((d) => d.id === downloadId);
    if (!item) return;
    if (item.status === "downloading" || item.status === "queued") {
      item.status = "paused";
      item.updatedAt = Date.now();
      await persistDownloads();
    } else if (item.status === "paused" || item.status === "failed") {
      const series = library.value.series.find((s) => s.id === item.seriesId);
      if (series) {
        await downloadChapter(series, {
          id: item.chapterId,
          number: item.chapterNumber,
          title: item.chapterTitle,
          publishedAt: "",
          scanlator: "",
        });
      }
    }
  }

  async function deleteChapterDownload(seriesId: string, chapterId: string) {
    if (isTauri()) {
      try {
        await invoke("delete_chapter_download", { seriesId, chapterId });
      } catch (e) {
        showToast(`Delete failed: ${String(e)}`, "error");
        return;
      }
    }
    downloads.value = downloads.value.filter(
      (d) => !(d.seriesId === seriesId && d.chapterId === chapterId)
    );
    await Promise.all([persistDownloads(), refreshDownloadsSize()]);
    showToast("Removed downloaded chapter", "info");
  }

  async function purgeAllDownloads() {
    if (isTauri()) {
      try {
        await invoke("purge_all_downloads");
      } catch (e) {
        showToast(`Purge failed: ${String(e)}`, "error");
        return;
      }
    }
    downloads.value = [];
    downloadsSizeBytes.value = 0;
    await persistDownloads();
    showToast("Purged all offline downloads", "success");
  }

  // Local Files
  async function importLocalFile(path: string): Promise<Series | null> {
    const clean = path.trim();
    if (!clean) return null;
    if (isTauri()) {
      try {
        const series = await invoke<Series>("import_local_file", { path: clean });
        if (series) {
          const exists = library.value.series.find((s) => s.id === series.id);
          if (!exists) {
            library.value.series.unshift(series);
            syncAchievementTargets();
            await Promise.all([persistLibrary(), persistAchievements()]);
          }
          showToast(`Imported "${series.title}"`, "success");
          return series;
        }
      } catch (e) {
        showToast(`Import failed: ${String(e)}`, "error");
        return null;
      }
    } else {
      showToast("Local CBZ/EPUB import runs inside the desktop runtime", "info");
    }
    return null;
  }

  // Backup & Restore
  async function exportBackup(path?: string): Promise<string | null> {
    if (isTauri()) {
      try {
        const savedPath = await invoke<string>("export_backup", path ? { path } : {});
        showToast(
          savedPath ? `Backup saved to ${savedPath}` : "Backup exported",
          "success"
        );
        return savedPath;
      } catch (e) {
        showToast(`Export failed: ${String(e)}`, "error");
        return null;
      }
    } else {
      // Honest browser JSON export fallback
      const payload = JSON.stringify(
        {
          library: library.value,
          progress: progress.value,
          achievements: achievements.value,
          settings: settings.value,
        },
        null,
        2
      );
      const blob = new Blob([payload], { type: "application/json" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      const filename = `kotoma-backup-${todayIso()}.json`;
      a.href = url;
      a.download = filename;
      a.click();
      URL.revokeObjectURL(url);
      showToast(`Exported browser backup: ${filename}`, "success");
      return filename;
    }
  }

  async function importBackup(path: string): Promise<boolean> {
    const clean = path.trim();
    if (!clean) {
      showToast("Enter a backup archive path to restore", "error");
      return false;
    }
    if (isTauri()) {
      try {
        const ok = await invoke<boolean>("import_backup", { path: clean });
        if (ok) {
          await init();
          showToast(`Restored backup from ${clean}`, "success");
          return true;
        }
        showToast("Backup restore returned false", "error");
        return false;
      } catch (e) {
        showToast(`Restore failed: ${String(e)}`, "error");
        return false;
      }
    } else {
      showToast("Zip backup restore requires the desktop runtime", "info");
      return false;
    }
  }

  // LAN Sync
  async function discoverLanPeers(): Promise<PeerDevice[]> {
    if (isTauri()) {
      await invoke("broadcast_lan_sync", {
        deviceId: settings.value.deviceId,
        deviceName: settings.value.deviceName,
      });
      return await invoke<PeerDevice[]>("discover_lan_peers");
    }
    return [];
  }

  async function syncWithPeer(ip: string, port: number): Promise<SyncResult | null> {
    if (isTauri()) {
      try {
        const result = await invoke<SyncResult>("sync_with_peer", { ip, port });
        lastSyncedAt.value = Date.now();
        await init();
        showToast(
          result?.message || `Synced with ${ip}:${port}`,
          "success"
        );
        return result;
      } catch (e) {
        showToast(`Sync failed: ${String(e)}`, "error");
        return null;
      }
    } else {
      showToast("LAN sync requires the desktop runtime", "info");
      return null;
    }
  }

  return {
    library,
    progress,
    achievements,
    settings,
    downloads,
    downloadsSizeBytes,
    imageCacheSizeBytes,
    sources,
    imageProxyPort,
    syncServerPort,
    lastSyncedAt,
    toasts,
    initialized,
    showToast,
    dismissToast,
    applyTheme,
    proxiedImageUrl,
    init,
    persistLibrary,
    persistProgress,
    persistAchievements,
    persistSettings,
    persistDownloads,
    isInLibrary,
    findLibrarySeries,
    addSeriesToLibrary,
    removeSeries,
    bulkRemoveSeries,
    toggleFavorite,
    createCollection,
    setSeriesCollections,
    bulkMoveToCollection,
    bulkMarkCompleted,
    updateSeriesReaderOverride,
    syncSeriesChapterMeta,
    getSeriesLatestProgress,
    getSeriesProgressPercent,
    getSeriesCompletedCount,
    updateChapterProgress,
    toggleChapterRead,
    fetchSources,
    checkSourceHealth,
    checkAllSourcesHealth,
    getPopularSource,
    searchSource,
    getSourceDetails,
    getSourceChapters,
    getChapterContent,
    getDownloadForChapter,
    refreshDownloadsSize,
    refreshImageCacheSize,
    clearImageCache,
    downloadChapter,
    toggleDownloadPause,
    deleteChapterDownload,
    purgeAllDownloads,
    importLocalFile,
    exportBackup,
    importBackup,
    discoverLanPeers,
    syncWithPeer,
  };
});
