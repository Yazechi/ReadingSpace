<script setup lang="ts">
import { onMounted, onUnmounted, ref } from "vue";
import { useAppStore } from "./stores/app";
import SidebarRail from "./components/SidebarRail.vue";
import LibraryView from "./components/LibraryView.vue";
import UpdatesView from "./components/UpdatesView.vue";
import BrowseView from "./components/BrowseView.vue";
import DownloadsView from "./components/DownloadsView.vue";
import StatsView from "./components/StatsView.vue";
import SettingsSyncView from "./components/SettingsSyncView.vue";
import SeriesDetailView from "./components/SeriesDetailView.vue";
import ReaderView from "./components/ReaderView.vue";
import ToastHost from "./components/ui/ToastHost.vue";
import type { Series, SourceChapter, SourceSeries, TabId } from "./types";

const store = useAppStore();
const activeTab = ref<TabId>("library");
const selectedSeries = ref<Series | null>(null);
const previewSeries = ref<SourceSeries | null>(null);
const browseInitialQuery = ref<string>("");
const readingState = ref<{
  series: Series;
  chapter: SourceChapter;
  allChapters: SourceChapter[];
  incognito?: boolean;
} | null>(null);

function handleKey(e: KeyboardEvent) {
  if (readingState.value) return;
  if ((e.ctrlKey || e.metaKey) && !e.shiftKey) {
    const map: Record<string, TabId> = {
      "1": "library",
      "2": "updates",
      "3": "browse",
      "4": "downloads",
      "5": "stats",
      "6": "settings",
    };
    const next = map[e.key];
    if (next) {
      e.preventDefault();
      selectedSeries.value = null;
      previewSeries.value = null;
      activeTab.value = next;
    }
  }
}

onMounted(() => {
  store.init();
  window.addEventListener("keydown", handleKey);
});

onUnmounted(() => {
  window.removeEventListener("keydown", handleKey);
});

function selectLibrarySeries(s: Series) {
  previewSeries.value = null;
  selectedSeries.value = s;
}

function previewBrowseSeries(src: SourceSeries) {
  selectedSeries.value = null;
  previewSeries.value = src;
}

function clearDetail() {
  selectedSeries.value = null;
  previewSeries.value = null;
}

function openChapter(
  series: Series,
  chapter: SourceChapter,
  allChapters: SourceChapter[],
  incognito?: boolean
) {
  readingState.value = { series, chapter, allChapters, incognito };
}

function switchTab(tab: TabId) {
  clearDetail();
  activeTab.value = tab;
}

function searchElsewhere(title: string) {
  clearDetail();
  browseInitialQuery.value = title;
  activeTab.value = "browse";
}
</script>

<template>
  <div class="flex h-screen w-screen overflow-hidden bg-[var(--bg-canvas)] text-[var(--text-primary)]">
    <SidebarRail :activeTab="activeTab" @update:activeTab="switchTab" />

    <main class="flex-1 flex flex-col min-w-0 overflow-hidden bg-[var(--bg-canvas)]">
      <Transition name="view-swap" mode="out-in">
        <SeriesDetailView
          v-if="selectedSeries || previewSeries"
          :key="selectedSeries ? `lib:${selectedSeries.id}` : `src:${previewSeries?.sourceId}:${previewSeries?.externalId}`"
          :series="selectedSeries"
          :source-series="previewSeries"
          @back="clearDetail"
          @open-chapter="openChapter"
          @search-elsewhere="searchElsewhere"
        />
        <LibraryView
          v-else-if="activeTab === 'library'"
          key="tab:library"
          @select-series="selectLibrarySeries"
          @go-browse="switchTab('browse')"
          @go-settings="switchTab('settings')"
        />
        <UpdatesView
          v-else-if="activeTab === 'updates'"
          key="tab:updates"
          @select-series="selectLibrarySeries"
          @open-chapter="openChapter"
        />
        <BrowseView
          v-else-if="activeTab === 'browse'"
          key="tab:browse"
          :initial-query="browseInitialQuery"
          @consumed-initial-query="browseInitialQuery = ''"
          @select-source-series="previewBrowseSeries"
        />
        <DownloadsView
          v-else-if="activeTab === 'downloads'"
          key="tab:downloads"
          @select-series="selectLibrarySeries"
          @open-chapter="openChapter"
        />
        <StatsView
          v-else-if="activeTab === 'stats'"
          key="tab:stats"
          @select-series="selectLibrarySeries"
        />
        <SettingsSyncView v-else key="tab:settings" />
      </Transition>
    </main>

    <ReaderView
      v-if="readingState"
      :series="readingState.series"
      :chapter="readingState.chapter"
      :all-chapters="readingState.allChapters"
      :incognito="readingState.incognito"
      @close="readingState = null"
      @change-chapter="(ch) => (readingState!.chapter = ch)"
    />

    <ToastHost />
  </div>
</template>
