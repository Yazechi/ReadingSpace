<script setup lang="ts">
import { onMounted, ref } from "vue";
import { useAppStore } from "./stores/app";
import SidebarRail from "./components/SidebarRail.vue";
import LibraryView from "./components/LibraryView.vue";
import BrowseView from "./components/BrowseView.vue";
import SettingsSyncView from "./components/SettingsSyncView.vue";
import SeriesDetailModal from "./components/SeriesDetailModal.vue";
import ReaderView from "./components/ReaderView.vue";
import type { Series, SourceChapter } from "./types";

const store = useAppStore();
const activeTab = ref<"library" | "browse" | "settings">("library");
const selectedSeries = ref<Series | null>(null);
const readingState = ref<{
  series: Series;
  chapter: SourceChapter;
  allChapters: SourceChapter[];
} | null>(null);

onMounted(() => {
  store.init();
});

function openChapter(series: Series, chapter: SourceChapter, allChapters: SourceChapter[]) {
  selectedSeries.value = null;
  readingState.value = { series, chapter, allChapters };
}
</script>

<template>
  <div class="flex h-screen w-screen overflow-hidden bg-[var(--bg-canvas)] text-[var(--text-primary)]">
    <SidebarRail v-model:activeTab="activeTab" />

    <main class="flex-1 flex flex-col min-w-0 overflow-hidden">
      <LibraryView
        v-if="activeTab === 'library'"
        @select-series="(s) => (selectedSeries = s)"
        @go-browse="activeTab = 'browse'"
      />
      <BrowseView v-else-if="activeTab === 'browse'" />
      <SettingsSyncView v-else-if="activeTab === 'settings'" />
    </main>

    <SeriesDetailModal
      v-if="selectedSeries"
      :series="selectedSeries"
      @close="selectedSeries = null"
      @open-chapter="openChapter"
    />

    <ReaderView
      v-if="readingState"
      :series="readingState.series"
      :chapter="readingState.chapter"
      :all-chapters="readingState.allChapters"
      @close="readingState = null"
      @change-chapter="(ch) => (readingState!.chapter = ch)"
    />

    <div
      v-if="store.toast"
      class="fixed bottom-5 right-5 z-50 px-4 py-2.5 rounded-lg bg-[var(--bg-elevated)] border border-[var(--border-hairline)] shadow-lg text-xs font-medium text-[var(--text-primary)] clip-reveal"
    >
      {{ store.toast.message }}
    </div>
  </div>
</template>
