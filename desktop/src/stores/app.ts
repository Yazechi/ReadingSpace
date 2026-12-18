import { defineStore } from "pinia";
import { ref } from "vue";
import { invoke } from "@tauri-apps/api/core";
import type {
  AchievementsData,
  AppTheme,
  ChapterContent,
  LibraryData,
  PeerDevice,
  ProgressData,
  Series,
  SettingsData,
  SourceChapter,
  SourceSeries,
} from "../types";

const isTauri = () => typeof window !== "undefined" && "__TAURI_INTERNALS__" in window;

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
    unlocked: [
      { id: "first-chapter", title: "First Chapter", description: "Read your first chapter", progress: 0, target: 1 },
      { id: "bookworm-10", title: "Avid Reader", description: "Read 10 chapters", progress: 0, target: 10 },
      { id: "collector-5", title: "Curator", description: "Add 5 series to your library", progress: 0, target: 5 },
    ],
    updatedAt: Date.now(),
  });

  const settings = ref<SettingsData>({
    theme: "obsidian",
    defaultMangaMode: "paged-rtl",
    defaultNovelMode: "novel-scroll",
    incognito: false,
    deviceId: crypto.randomUUID ? crypto.randomUUID() : "desktop-local",
    deviceName: "Desktop",
    dataSaver: false,
  });

  const toast = ref<{ message: string; type: "info" | "error" | "success" } | null>(null);

  function showToast(message: string, type: "info" | "error" | "success" = "info") {
    toast.value = { message, type };
    setTimeout(() => {
      if (toast.value?.message === message) toast.value = null;
    }, 3200);
  }

  function applyTheme(theme: AppTheme) {
    settings.value.theme = theme;
    document.documentElement.setAttribute("data-theme", theme);
  }

  async function init() {
    if (isTauri()) {
      try {
        library.value = await invoke<LibraryData>("get_library");
        progress.value = await invoke<ProgressData>("get_progress");
        const loadedAch = await invoke<AchievementsData>("get_achievements");
        if (loadedAch.unlocked.length > 0) achievements.value = loadedAch;
        settings.value = await invoke<SettingsData>("get_settings");
      } catch (e) {
        console.error("Tauri init error:", e);
      }
    } else {
      const lib = localStorage.getItem("rs_library");
      if (lib) library.value = JSON.parse(lib);
      const prog = localStorage.getItem("rs_progress");
      if (prog) progress.value = JSON.parse(prog);
      const set = localStorage.getItem("rs_settings");
      if (set) settings.value = JSON.parse(set);
    }
    applyTheme(settings.value.theme);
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

  async function persistSettings() {
    if (isTauri()) {
      await invoke("save_settings", { data: settings.value });
    } else {
      localStorage.setItem("rs_settings", JSON.stringify(settings.value));
    }
  }

  async function addSeriesToLibrary(src: SourceSeries) {
    const exists = library.value.series.find(
      (s) => s.sourceId === src.sourceId && s.externalId === src.externalId
    );
    if (exists) {
      showToast("Already in library", "info");
      return exists;
    }
    const newSeries: Series = {
      id: `${src.sourceId}:${src.externalId}`,
      sourceId: src.sourceId,
      externalId: src.externalId,
      title: src.title,
      author: src.author,
      coverUrl: src.coverUrl,
      synopsis: src.synopsis,
      status: src.status,
      mediaType: src.mediaType,
      tags: src.tags,
      collections: ["Reading"],
      favorite: false,
      unreadCount: 0,
      totalChapters: 0,
      addedAt: Date.now(),
      updatedAt: Date.now(),
    };
    library.value.series.unshift(newSeries);
    await persistLibrary();
    showToast(`Added "${src.title}" to Library`, "success");
    return newSeries;
  }

  async function removeSeries(seriesId: string) {
    library.value.series = library.value.series.filter((s) => s.id !== seriesId);
    await persistLibrary();
    showToast("Removed from Library", "info");
  }

  async function toggleFavorite(seriesId: string) {
    const s = library.value.series.find((item) => item.id === seriesId);
    if (s) {
      s.favorite = !s.favorite;
      await persistLibrary();
    }
  }

  async function updateChapterProgress(
    seriesId: string,
    chapterId: string,
    chapterNumber: string,
    chapterTitle: string,
    currentPage: number,
    totalPages: number,
    scrollPercent: number,
    completed: boolean
  ) {
    if (settings.value.incognito) return;
    const key = `${seriesId}:${chapterId}`;
    progress.value.items[key] = {
      seriesId,
      chapterId,
      chapterNumber,
      chapterTitle,
      currentPage,
      totalPages,
      scrollPercent,
      completed,
      updatedAt: Date.now(),
    };
    progress.value.history = [
      seriesId,
      ...progress.value.history.filter((id) => id !== seriesId),
    ].slice(0, 50);
    await persistProgress();
  }

  async function searchSource(sourceId: string, query: string): Promise<SourceSeries[]> {
    if (isTauri()) {
      return await invoke<SourceSeries[]>("search_source", { sourceId, query });
    }
    return [];
  }

  async function getSourceChapters(sourceId: string, externalId: string): Promise<SourceChapter[]> {
    if (isTauri()) {
      return await invoke<SourceChapter[]>("get_source_chapters", { sourceId, externalId });
    }
    return [];
  }

  async function getChapterContent(sourceId: string, chapterId: string): Promise<ChapterContent> {
    if (isTauri()) {
      return await invoke<ChapterContent>("get_chapter_content", {
        sourceId,
        chapterId,
        dataSaver: settings.value.dataSaver,
      });
    }
    return { mediaType: "manga", pages: [] };
  }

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

  return {
    library,
    progress,
    achievements,
    settings,
    toast,
    showToast,
    applyTheme,
    init,
    persistLibrary,
    persistProgress,
    persistSettings,
    addSeriesToLibrary,
    removeSeries,
    toggleFavorite,
    updateChapterProgress,
    searchSource,
    getSourceChapters,
    getChapterContent,
    discoverLanPeers,
  };
});
