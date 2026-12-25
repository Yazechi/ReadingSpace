<script setup lang="ts">
import { Clock, Play, RefreshCw } from "lucide-vue-next";
import { computed, ref } from "vue";
import { useAppStore } from "../stores/app";
import type { Series, SourceChapter, UpdateEntry } from "../types";
import DownloadStateButton from "./ui/DownloadStateButton.vue";
import ProxiedImage from "./ui/ProxiedImage.vue";

const emit = defineEmits<{
  (e: "select-series", series: Series): void;
  (e: "open-chapter", series: Series, chapter: SourceChapter, allChapters: SourceChapter[]): void;
  (e: "go-browse"): void;
}>();

const store = useAppStore();
const refreshing = ref(false);

function bucketFor(ts: number): "Today" | "Yesterday" | "Earlier" {
  const now = new Date();
  const startToday = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
  const startYesterday = startToday - 86400000;
  if (ts >= startToday) return "Today";
  if (ts >= startYesterday) return "Yesterday";
  return "Earlier";
}

function formatTime(ts: number): string {
  const diffMin = Math.floor((Date.now() - ts) / 60000);
  if (diffMin < 1) return "Just now";
  if (diffMin < 60) return `${diffMin}m ago`;
  const diffHr = Math.floor(diffMin / 60);
  if (diffHr < 24) return `${diffHr}h ago`;
  const d = new Date(ts);
  return d.toLocaleDateString(undefined, { month: "short", day: "numeric" });
}

const entries = computed<UpdateEntry[]>(() => {
  const list: UpdateEntry[] = [];
  for (const prog of Object.values(store.progress.items)) {
    const series = store.library.series.find((s) => s.id === prog.seriesId);
    if (!series) continue;
    const pct = prog.completed
      ? 100
      : prog.scrollPercent > 0
      ? Math.round(prog.scrollPercent)
      : prog.totalPages > 0
      ? Math.round(((prog.currentPage + 1) / prog.totalPages) * 100)
      : 0;
    list.push({
      key: `${prog.seriesId}:${prog.chapterId}`,
      series,
      chapterId: prog.chapterId,
      chapterNumber: prog.chapterNumber,
      chapterTitle: prog.chapterTitle,
      timestamp: prog.updatedAt,
      completed: prog.completed,
      progressPercent: pct,
    });
  }
  // Include newly added series without chapter progress yet
  const coveredSeries = new Set(list.map((l) => l.series.id));
  for (const s of store.library.series) {
    if (!coveredSeries.has(s.id)) {
      list.push({
        key: `added:${s.id}`,
        series: s,
        chapterId: "",
        chapterNumber: "",
        chapterTitle: "Added to library",
        timestamp: s.addedAt,
        completed: false,
        progressPercent: 0,
      });
    }
  }
  return list.sort((a, b) => b.timestamp - a.timestamp).slice(0, 60);
});

const grouped = computed(() => {
  const buckets: { label: "Today" | "Yesterday" | "Earlier"; items: UpdateEntry[] }[] = [
    { label: "Today", items: [] },
    { label: "Yesterday", items: [] },
    { label: "Earlier", items: [] },
  ];
  for (const entry of entries.value) {
    const b = bucketFor(entry.timestamp);
    buckets.find((x) => x.label === b)?.items.push(entry);
  }
  return buckets.filter((b) => b.items.length > 0);
});

async function refreshLibraryChapters() {
  if (store.library.series.length === 0) {
    store.showToast("Add series to your library to check for chapter updates", "info");
    return;
  }
  refreshing.value = true;
  let updated = 0;
  try {
    for (const s of store.library.series.slice(0, 8)) {
      if (s.sourceId === "local") continue;
      try {
        const chapters = await store.getSourceChapters(s.sourceId, s.externalId);
        if (chapters.length > 0) {
          await store.syncSeriesChapterMeta(s.id, chapters.length);
          updated += 1;
        }
      } catch {
        // continue checking other series
      }
    }
    store.showToast(
      updated > 0 ? `Checked ${updated} series for updates` : "No new chapter metadata available",
      "info"
    );
  } finally {
    refreshing.value = false;
  }
}

async function quickResume(entry: UpdateEntry) {
  if (!entry.chapterId) {
    emit("select-series", entry.series);
    return;
  }
  const chapter: SourceChapter = {
    id: entry.chapterId,
    number: entry.chapterNumber,
    title: entry.chapterTitle,
    publishedAt: "",
    scanlator: "",
  };
  emit("open-chapter", entry.series, chapter, [chapter]);
}

async function quickDownload(entry: UpdateEntry) {
  if (!entry.chapterId) return;
  await store.downloadChapter(entry.series, {
    id: entry.chapterId,
    number: entry.chapterNumber,
    title: entry.chapterTitle,
    publishedAt: "",
    scanlator: "",
  });
}
</script>

<template>
  <div class="flex-1 flex flex-col min-h-0 overflow-hidden">
    <header class="shrink-0 h-14 px-6 border-b border-[var(--border-hairline)] flex items-center justify-between bg-[var(--bg-canvas)]">
      <div class="flex items-baseline gap-3">
        <h1 class="text-[15px] font-semibold text-[var(--text-primary)] tracking-tight">Updates</h1>
        <span class="font-mono text-[11px] text-[var(--text-muted)]">
          {{ entries.length }} entries
        </span>
      </div>

      <button
        type="button"
        :disabled="refreshing"
        @click="refreshLibraryChapters"
        class="h-8.5 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum disabled:opacity-50"
      >
        <RefreshCw class="w-3.5 h-3.5 text-[var(--text-secondary)]" :class="{ 'animate-spin': refreshing }" />
        <span>{{ refreshing ? 'Checking...' : 'Check Updates' }}</span>
      </button>
    </header>

    <div class="flex-1 overflow-y-auto px-6 py-5">
      <div
        v-if="grouped.length === 0"
        class="py-24 flex flex-col items-center justify-center text-center max-w-sm mx-auto space-y-3"
      >
        <Clock class="w-7 h-7 text-[var(--text-muted)]" />
        <p class="text-sm font-semibold text-[var(--text-primary)]">No activity yet</p>
        <p class="text-xs text-[var(--text-secondary)] leading-relaxed">
          Chapters you read and series you add appear chronologically here.
        </p>
        <button
          type="button"
          @click="emit('go-browse')"
          class="mt-1 h-9 px-4 rounded-lg text-xs font-medium bg-[var(--accent-primary)] text-white btn-momentum"
        >
          Browse Sources
        </button>
      </div>

      <div v-else class="max-w-4xl space-y-7">
        <section v-for="group in grouped" :key="group.label">
          <div class="pb-2 border-b border-[var(--border-hairline)] flex items-center justify-between">
            <h2 class="text-xs font-semibold text-[var(--text-secondary)]">{{ group.label }}</h2>
            <span class="font-mono text-[10px] text-[var(--text-muted)]">{{ group.items.length }}</span>
          </div>

          <div class="divide-y divide-[var(--border-hairline)]">
            <div
              v-for="entry in group.items"
              :key="entry.key"
              class="flex items-center gap-3.5 py-2.5 px-2 -mx-2 rounded-lg hover:bg-[var(--bg-surface)]/80 transition-colors"
            >
              <button
                type="button"
                @click="emit('select-series', entry.series)"
                class="w-9 h-[54px] rounded overflow-hidden border border-[var(--border-hairline)] shrink-0"
              >
                <ProxiedImage
                  :src="entry.series.coverUrl"
                  :referer="entry.series.referer"
                  :alt="entry.series.title"
                />
              </button>

              <button
                type="button"
                @click="emit('select-series', entry.series)"
                class="flex-1 min-w-0 text-left space-y-0.5"
              >
                <p class="text-[13px] font-medium text-[var(--text-primary)] truncate">
                  {{ entry.series.title }}
                </p>
                <p class="text-xs text-[var(--text-secondary)] truncate">
                  <template v-if="entry.chapterNumber">
                    Ch. {{ entry.chapterNumber }}
                    <span v-if="entry.chapterTitle"> / {{ entry.chapterTitle }}</span>
                  </template>
                  <template v-else>{{ entry.chapterTitle }}</template>
                </p>
                <div class="flex items-center gap-2 font-mono text-[10.5px] text-[var(--text-muted)]">
                  <span>{{ formatTime(entry.timestamp) }}</span>
                  <span>/</span>
                  <span class="uppercase">{{ entry.series.mediaType }}</span>
                  <template v-if="entry.chapterId">
                    <span>/</span>
                    <span :class="entry.completed ? 'text-[var(--accent-success)]' : ''">
                      {{ entry.completed ? 'Completed' : `${entry.progressPercent}%` }}
                    </span>
                  </template>
                </div>
              </button>

              <div class="flex items-center gap-1.5 shrink-0">
                <button
                  type="button"
                  @click="quickResume(entry)"
                  class="h-8 px-2.5 inline-flex items-center gap-1.5 rounded-md border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum"
                >
                  <Play class="w-3 h-3 text-[var(--accent-primary)]" />
                  <span>{{ entry.chapterId ? (entry.completed ? 'Read' : 'Resume') : 'Open' }}</span>
                </button>
                <DownloadStateButton
                  v-if="entry.chapterId"
                  :status="store.getDownloadForChapter(entry.series.id, entry.chapterId)?.status"
                  :progress="store.getDownloadForChapter(entry.series.id, entry.chapterId)?.progress"
                  @click="quickDownload(entry)"
                />
              </div>
            </div>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>
