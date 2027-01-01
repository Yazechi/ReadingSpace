<script setup lang="ts">
import {
  ArrowLeft,
  ArrowUpDown,
  Check,
  ChevronDown,
  Download,
  EyeOff,
  FolderPlus,
  Play,
  Search,
  SlidersHorizontal,
  Trash2,
  X,
} from "lucide-vue-next";
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import { useAppStore } from "../stores/app";
import type {
  MangaReaderMode,
  NovelCanvasTheme,
  NovelReaderMode,
  ReaderOverride,
  Series,
  SourceChapter,
  SourceSeries,
} from "../types";
import DownloadStateButton from "./ui/DownloadStateButton.vue";
import HoldToConfirmButton from "./ui/HoldToConfirmButton.vue";
import LiquidHeartButton from "./ui/LiquidHeartButton.vue";
import ProxiedImage from "./ui/ProxiedImage.vue";
import TapPillGlide from "./ui/TapPillGlide.vue";

const props = defineProps<{
  series?: Series | null;
  sourceSeries?: SourceSeries | null;
}>();

const emit = defineEmits<{
  (e: "back"): void;
  (e: "open-chapter", series: Series, chapter: SourceChapter, allChapters: SourceChapter[], incognito?: boolean): void;
  (e: "search-elsewhere", title: string): void;
}>();

const store = useAppStore();

const hydratedDetails = ref<SourceSeries | null>(null);
const chapters = ref<SourceChapter[]>([]);
const loading = ref(true);
const synopsisExpanded = ref(false);

const chapterQuery = ref("");
const chapterSort = ref<"desc" | "asc">("desc");
const chapterFilter = ref<"all" | "unread" | "downloaded">("all");
const novelModes: { id: NovelReaderMode; label: string }[] = [
  { id: "novel-scroll", label: "Scroll" },
  { id: "novel-paged", label: "Paginated" },
];

const collectionsOpen = ref(false);
const collectionsWrapRef = ref<HTMLElement | null>(null);
const overridesOpen = ref(false);
const overridesWrapRef = ref<HTMLElement | null>(null);
const downloadingBatch = ref(false);

// Resolve active series (prefers live library record if already added)
const libraryRecord = computed<Series | null>(() => {
  if (props.series) {
    return store.library.series.find((s) => s.id === props.series!.id) || props.series;
  }
  if (props.sourceSeries) {
    return store.findLibrarySeries(props.sourceSeries.sourceId, props.sourceSeries.externalId) || null;
  }
  return null;
});

const inLibrary = computed(() => {
  if (!libraryRecord.value) return false;
  return store.library.series.some((s) => s.id === libraryRecord.value!.id);
});

const display = computed<Series>(() => {
  if (libraryRecord.value) {
    return {
      ...libraryRecord.value,
      synopsis: libraryRecord.value.synopsis || hydratedDetails.value?.synopsis || "",
      coverUrl: libraryRecord.value.coverUrl || hydratedDetails.value?.coverUrl || "",
      tags: libraryRecord.value.tags.length > 0 ? libraryRecord.value.tags : hydratedDetails.value?.tags || [],
    };
  }
  const src = props.sourceSeries || hydratedDetails.value!;
  return {
    id: `${src.sourceId}:${src.externalId}`,
    sourceId: src.sourceId,
    externalId: src.externalId,
    title: src.title,
    author: src.author || hydratedDetails.value?.author || "Unknown Author",
    coverUrl: src.coverUrl || hydratedDetails.value?.coverUrl || "",
    synopsis: src.synopsis || hydratedDetails.value?.synopsis || "",
    status: src.status || hydratedDetails.value?.status || "Unknown",
    mediaType: src.mediaType,
    tags: src.tags?.length ? src.tags : hydratedDetails.value?.tags || [],
    collections: [],
    favorite: false,
    unreadCount: chapters.value.length,
    totalChapters: chapters.value.length,
    addedAt: Date.now(),
    updatedAt: Date.now(),
    referer: src.referer || hydratedDetails.value?.referer,
  };
});

// Local editable reader override draft
const overrideDraft = ref<ReaderOverride>({});

function openOverrides() {
  overridesOpen.value = !overridesOpen.value;
  if (overridesOpen.value) {
    overrideDraft.value = { ...(libraryRecord.value?.readerOverride || {}) };
  }
}

async function saveOverrides() {
  if (!inLibrary.value) {
    const added = await ensureInLibrary();
    if (added) {
      await store.updateSeriesReaderOverride(added.id, overrideDraft.value);
    }
  } else {
    await store.updateSeriesReaderOverride(display.value.id, overrideDraft.value);
  }
  overridesOpen.value = false;
}

async function clearOverrides() {
  overrideDraft.value = {};
  if (inLibrary.value) {
    await store.updateSeriesReaderOverride(display.value.id, undefined);
  }
  overridesOpen.value = false;
}

const filteredChapters = computed(() => {
  const q = chapterQuery.value.trim().toLowerCase();
  let list = chapters.value.filter((ch) => {
    if (q) {
      const hay = `${ch.number} ${ch.title} ${ch.scanlator}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    if (chapterFilter.value === "unread") {
      if (chapterProgress(ch.id)?.completed) return false;
    } else if (chapterFilter.value === "downloaded") {
      const dl = store.getDownloadForChapter(display.value.id, ch.id);
      if (dl?.status !== "completed") return false;
    }
    return true;
  });

  if (chapterSort.value === "asc") {
    list = [...list].reverse();
  }
  return list;
});

function chapterProgress(chapterId: string) {
  return store.progress.items[`${display.value.id}:${chapterId}`];
}

function chapterPercent(chapterId: string): number {
  const p = chapterProgress(chapterId);
  if (!p) return 0;
  if (p.completed) return 100;
  if (p.scrollPercent > 0) return Math.min(99, Math.round(p.scrollPercent));
  if (p.totalPages > 0) return Math.min(99, Math.round(((p.currentPage + 1) / p.totalPages) * 100));
  return 0;
}

const resumeTarget = computed<SourceChapter | null>(() => {
  if (chapters.value.length === 0) return null;
  const latest = store.getSeriesLatestProgress(display.value.id);
  if (latest) {
    const idx = chapters.value.findIndex((c) => c.id === latest.chapterId);
    if (idx >= 0) {
      if (latest.completed && idx > 0) {
        return chapters.value[idx - 1]; // chapters are newest-first
      }
      return chapters.value[idx];
    }
  }
  return chapters.value[chapters.value.length - 1];
});

const isResuming = computed(() => {
  const latest = store.getSeriesLatestProgress(display.value.id);
  return Boolean(latest);
});

async function ensureInLibrary(): Promise<Series> {
  if (libraryRecord.value && inLibrary.value) return libraryRecord.value;
  return await store.addSeriesToLibrary({
    externalId: display.value.externalId,
    sourceId: display.value.sourceId,
    title: display.value.title,
    author: display.value.author,
    coverUrl: display.value.coverUrl,
    synopsis: display.value.synopsis,
    status: display.value.status,
    mediaType: display.value.mediaType,
    tags: display.value.tags,
    referer: display.value.referer,
  });
}

async function handleToggleLibrary() {
  if (inLibrary.value) {
    await store.removeSeries(display.value.id);
  } else {
    await ensureInLibrary();
  }
}

async function handleToggleFavorite() {
  if (!inLibrary.value) {
    const added = await ensureInLibrary();
    await store.toggleFavorite(added.id);
  } else {
    await store.toggleFavorite(display.value.id);
  }
}

async function toggleCollection(col: string) {
  const target = inLibrary.value ? display.value : await ensureInLibrary();
  const has = target.collections.includes(col);
  const next = has
    ? target.collections.filter((c) => c !== col)
    : [...target.collections, col];
  await store.setSeriesCollections(target.id, next);
}

async function startReading(ch: SourceChapter, incognito = false) {
  emit("open-chapter", display.value, ch, chapters.value, incognito);
}

async function handleDownloadChapter(ch: SourceChapter) {
  const dl = store.getDownloadForChapter(display.value.id, ch.id);
  if (dl?.status === "completed") {
    await store.deleteChapterDownload(display.value.id, ch.id);
    return;
  }
  await store.downloadChapter(display.value, ch);
}

async function downloadNext5() {
  if (chapters.value.length === 0 || downloadingBatch.value) return;
  downloadingBatch.value = true;
  try {
    // Oldest-first unread chapters
    const asc = [...chapters.value].reverse();
    const targets = asc
      .filter((ch) => {
        const p = chapterProgress(ch.id);
        const dl = store.getDownloadForChapter(display.value.id, ch.id);
        return !p?.completed && dl?.status !== "completed";
      })
      .slice(0, 5);
    if (targets.length === 0) {
      store.showToast("All unread chapters are already downloaded", "info");
      return;
    }
    store.showToast(`Queuing ${targets.length} chapter(s)`, "info");
    for (const ch of targets) {
      await store.downloadChapter(display.value, ch);
    }
  } finally {
    downloadingBatch.value = false;
  }
}

async function handleRemove() {
  await store.removeSeries(display.value.id);
  emit("back");
}

function handleOutsideClick(e: MouseEvent) {
  if (collectionsOpen.value && collectionsWrapRef.value && !collectionsWrapRef.value.contains(e.target as Node)) {
    collectionsOpen.value = false;
  }
  if (overridesOpen.value && overridesWrapRef.value && !overridesWrapRef.value.contains(e.target as Node)) {
    overridesOpen.value = false;
  }
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === "Escape") {
    if (overridesOpen.value) overridesOpen.value = false;
    else if (collectionsOpen.value) collectionsOpen.value = false;
    else emit("back");
  }
}

const backdropUrl = computed(() =>
  store.proxiedImageUrl(display.value.coverUrl, display.value.referer)
);

onMounted(async () => {
  document.addEventListener("mousedown", handleOutsideClick);
  window.addEventListener("keydown", handleKeydown);

  loading.value = true;
  try {
    const tasks: Promise<unknown>[] = [
      store.getSourceChapters(display.value.sourceId, display.value.externalId).then((chs) => {
        chapters.value = chs;
        if (inLibrary.value && chs.length > 0) {
          store.syncSeriesChapterMeta(display.value.id, chs.length);
        }
      }),
    ];
    if (display.value.sourceId !== "local") {
      tasks.push(
        store.getSourceDetails(display.value.sourceId, display.value.externalId).then((d) => {
          if (d) hydratedDetails.value = d;
        })
      );
    }
    await Promise.allSettled(tasks);
  } catch (e) {
    store.showToast(`Failed to load chapters: ${String(e)}`, "error");
  } finally {
    loading.value = false;
  }
});

onBeforeUnmount(() => {
  document.removeEventListener("mousedown", handleOutsideClick);
  window.removeEventListener("keydown", handleKeydown);
});
</script>

<template>
  <div class="flex-1 flex flex-col min-h-0 overflow-hidden bg-[var(--bg-canvas)]">
    <!-- Top Back Bar -->
    <header class="shrink-0 h-14 px-6 border-b border-[var(--border-hairline)] flex items-center justify-between bg-[var(--bg-canvas)]/90 backdrop-blur z-20">
      <button
        type="button"
        @click="emit('back')"
        class="inline-flex items-center gap-2 px-2.5 py-1.5 -ml-2 rounded-lg text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]/70 btn-momentum"
      >
        <ArrowLeft class="w-4 h-4" />
        <span>Back</span>
      </button>

      <div class="flex items-center gap-2 font-mono text-[11px] text-[var(--text-muted)]">
        <span class="uppercase">{{ display.sourceId }}</span>
        <span>/</span>
        <span class="uppercase">{{ display.mediaType }}</span>
      </div>
    </header>

    <!-- Full-View Scrollable Detail Canvas -->
    <div class="flex-1 overflow-y-auto">
      <!-- Subtle Masked Cover Backdrop Header -->
      <section class="relative border-b border-[var(--border-hairline)] overflow-hidden clip-reveal">
        <div
          v-if="backdropUrl"
          aria-hidden="true"
          class="absolute inset-0 bg-cover bg-center opacity-[0.14] scale-105 blur-md pointer-events-none"
          :style="{ backgroundImage: `url('${backdropUrl}')` }"
        />
        <div
          aria-hidden="true"
          class="absolute inset-0 bg-gradient-to-b from-[var(--bg-canvas)]/55 via-[var(--bg-canvas)]/82 to-[var(--bg-canvas)] pointer-events-none"
        />

        <div class="relative z-10 max-w-5xl mx-auto px-6 py-8 flex flex-col md:flex-row gap-7">
          <!-- Crisp 2:3 Cover -->
          <div class="w-40 md:w-44 aspect-[2/3] rounded-lg overflow-hidden border border-[var(--border-strong)] bg-[var(--bg-surface)] shrink-0 shadow-2xl self-start">
            <ProxiedImage
              :src="display.coverUrl"
              :referer="display.referer"
              :alt="display.title"
              eager
            />
          </div>

          <!-- Metadata & Actions -->
          <div class="flex-1 min-w-0 space-y-4">
            <div class="space-y-1.5">
              <h1 class="text-2xl font-semibold tracking-tight text-[var(--text-primary)] leading-tight">
                {{ display.title }}
              </h1>
              <p class="text-[13px] text-[var(--text-secondary)]">
                {{ display.author }}
                <span class="mx-1.5 text-[var(--text-muted)]">/</span>
                <span class="capitalize">{{ display.status || 'Unknown' }}</span>
                <span class="mx-1.5 text-[var(--text-muted)]">/</span>
                <span class="font-mono text-xs">{{ chapters.length }} chapters</span>
              </p>
            </div>

            <!-- Tags -->
            <div v-if="display.tags.length > 0" class="flex flex-wrap gap-1.5">
              <span
                v-for="tag in display.tags.slice(0, 10)"
                :key="tag"
                class="px-2 py-0.5 rounded-md border border-[var(--border-hairline)] bg-[var(--bg-surface)]/80 text-[11px] font-medium text-[var(--text-secondary)]"
              >
                {{ tag }}
              </span>
            </div>

            <!-- Expandable Synopsis -->
            <div v-if="display.synopsis" class="space-y-1">
              <p
                class="text-[13px] text-[var(--text-secondary)] leading-relaxed max-w-2xl whitespace-pre-line"
                :class="synopsisExpanded ? '' : 'line-clamp-3'"
              >
                {{ display.synopsis }}
              </p>
              <button
                v-if="display.synopsis.length > 220"
                type="button"
                @click="synopsisExpanded = !synopsisExpanded"
                class="text-xs font-medium text-[var(--text-primary)] hover:text-[var(--accent-primary)] transition-colors"
              >
                {{ synopsisExpanded ? 'Show less' : 'Read more' }}
              </button>
            </div>

            <!-- Action Bar -->
            <div class="flex flex-wrap items-center gap-2 pt-1">
              <button
                v-if="resumeTarget"
                type="button"
                @click="startReading(resumeTarget, false)"
                class="h-8.5 px-4 inline-flex items-center gap-1.5 rounded-lg bg-[var(--accent-primary)] hover:bg-[var(--accent-primary-hover)] text-white text-xs font-semibold btn-momentum"
              >
                <Play class="w-3.5 h-3.5 fill-current" />
                <span>
                  {{ isResuming ? `Resume Ch. ${resumeTarget.number}` : 'Start Reading' }}
                </span>
              </button>

              <!-- Text State Swap Add/In Library -->
              <button
                type="button"
                @click="handleToggleLibrary"
                :class="
                  inLibrary
                    ? 'bg-[var(--bg-elevated)] border-[var(--border-strong)] text-[var(--text-primary)]'
                    : 'bg-[var(--bg-surface)] border-[var(--border-hairline)] text-[var(--text-primary)] hover:border-[var(--border-strong)]'
                "
                class="h-8.5 px-3.5 inline-flex items-center justify-center rounded-lg border text-xs font-medium btn-momentum min-w-[116px]"
              >
                <Transition name="text-swap" mode="out-in">
                  <span v-if="inLibrary" key="in" class="inline-flex items-center gap-1.5">
                    <Check class="w-3.5 h-3.5 text-[var(--accent-success)]" />
                    In Library
                  </span>
                  <span v-else key="add" class="inline-flex items-center gap-1.5">
                    Add to Library
                  </span>
                </Transition>
              </button>

              <LiquidHeartButton
                :active="display.favorite"
                @toggle="handleToggleFavorite"
              />

              <button
                v-if="resumeTarget"
                type="button"
                @click="startReading(resumeTarget, true)"
                title="Read without recording history or progress"
                class="h-8.5 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] btn-momentum"
              >
                <EyeOff class="w-3.5 h-3.5" />
                <span>Incognito</span>
              </button>

              <!-- Collection Picker -->
              <div ref="collectionsWrapRef" class="relative">
                <button
                  type="button"
                  @click="collectionsOpen = !collectionsOpen"
                  class="h-8.5 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] btn-momentum"
                >
                  <FolderPlus class="w-3.5 h-3.5" />
                  <span>Collections</span>
                  <ChevronDown class="w-3 h-3 opacity-60" />
                </button>

                <div
                  v-if="collectionsOpen"
                  class="absolute left-0 top-full mt-1.5 w-48 p-1.5 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-strong)] z-40 dropdown-morph"
                  :style="{ boxShadow: 'var(--shadow-popover)' }"
                >
                  <button
                    v-for="col in store.library.collections"
                    :key="col"
                    type="button"
                    @click="toggleCollection(col)"
                    class="w-full flex items-center justify-between px-2.5 py-1.5 rounded-md text-xs text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)] hover:text-[var(--text-primary)]"
                  >
                    <span>{{ col }}</span>
                    <Check
                      v-if="display.collections.includes(col)"
                      class="w-3.5 h-3.5 text-[var(--accent-primary)]"
                    />
                  </button>
                </div>
              </div>

              <!-- Per-Series Reader Overrides Popover -->
              <div ref="overridesWrapRef" class="relative">
                <button
                  type="button"
                  @click="openOverrides"
                  class="h-8.5 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] btn-momentum"
                  title="Per-series reader overrides"
                >
                  <SlidersHorizontal class="w-3.5 h-3.5" />
                  <span>Overrides</span>
                </button>

                <div
                  v-if="overridesOpen"
                  class="absolute right-0 top-full mt-1.5 w-72 p-4 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-strong)] z-40 space-y-4 dropdown-morph"
                  :style="{ boxShadow: 'var(--shadow-popover)' }"
                >
                  <div class="flex items-center justify-between">
                    <p class="text-xs font-semibold text-[var(--text-primary)]">Reader Overrides</p>
                    <button
                      type="button"
                      @click="clearOverrides"
                      class="text-[11px] text-[var(--text-muted)] hover:text-[var(--accent-primary)]"
                    >
                      Reset
                    </button>
                  </div>

                  <template v-if="display.mediaType === 'manga'">
                    <div class="space-y-1.5">
                      <label class="text-[11px] font-medium text-[var(--text-secondary)]">Reading Mode</label>
                      <div class="grid grid-cols-2 gap-1.5">
                        <button
                          v-for="m in (['paged-rtl', 'paged-ltr', 'double-page', 'webtoon'] as MangaReaderMode[])"
                          :key="m"
                          type="button"
                          @click="overrideDraft.mode = m"
                          :class="
                            overrideDraft.mode === m
                              ? 'bg-[var(--accent-primary)] text-white border-[var(--accent-primary)]'
                              : 'bg-[var(--bg-elevated)] text-[var(--text-secondary)] border-[var(--border-hairline)]'
                          "
                          class="px-2 py-1.5 rounded-md border text-[11px] font-medium capitalize"
                        >
                          {{ m.replace('-', ' ') }}
                        </button>
                      </div>
                    </div>
                  </template>

                  <template v-else>
                    <div class="space-y-1.5">
                      <label class="text-[11px] font-medium text-[var(--text-secondary)]">Novel Mode</label>
                      <div class="grid grid-cols-2 gap-1.5">
                        <button
                          v-for="m in novelModes"
                          :key="m.id"
                          type="button"
                          @click="overrideDraft.mode = m.id"
                          :class="
                            overrideDraft.mode === m.id
                              ? 'bg-[var(--accent-novel)] text-white border-[var(--accent-novel)]'
                              : 'bg-[var(--bg-elevated)] text-[var(--text-secondary)] border-[var(--border-hairline)]'
                          "
                          class="px-2 py-1.5 rounded-md border text-[11px] font-medium"
                        >
                          {{ m.label }}
                        </button>
                      </div>
                    </div>

                    <div class="space-y-1.5">
                      <label class="text-[11px] font-medium text-[var(--text-secondary)]">Canvas Theme</label>
                      <div class="grid grid-cols-2 gap-1.5">
                        <button
                          v-for="t in (['daylight', 'warm-paper', 'dusk-slate', 'oled-ink'] as NovelCanvasTheme[])"
                          :key="t"
                          type="button"
                          @click="overrideDraft.novelTheme = t"
                          :class="
                            overrideDraft.novelTheme === t
                              ? 'bg-[var(--accent-novel)] text-white border-[var(--accent-novel)]'
                              : 'bg-[var(--bg-elevated)] text-[var(--text-secondary)] border-[var(--border-hairline)]'
                          "
                          class="px-2 py-1.5 rounded-md border text-[11px] font-medium capitalize"
                        >
                          {{ t.replace('-', ' ') }}
                        </button>
                      </div>
                    </div>

                    <div class="space-y-1.5">
                      <label class="text-[11px] font-medium text-[var(--text-secondary)]">Font Family</label>
                      <select
                        v-model="overrideDraft.fontFamily"
                        class="w-full h-8 px-2 rounded-md border border-[var(--border-hairline)] bg-[var(--bg-elevated)] text-xs text-[var(--text-primary)]"
                      >
                        <option :value="undefined">Default</option>
                        <option value="literata">Literata</option>
                        <option value="source-serif">Source Serif 4</option>
                        <option value="inter">Inter</option>
                        <option value="system">System Serif</option>
                      </select>
                    </div>

                    <div class="space-y-1">
                      <div class="flex justify-between text-[11px] text-[var(--text-secondary)]">
                        <span>Font Size</span>
                        <span class="font-mono">{{ overrideDraft.fontSize || 18 }}px</span>
                      </div>
                      <input
                        type="range"
                        min="14"
                        max="30"
                        :value="overrideDraft.fontSize || 18"
                        @input="overrideDraft.fontSize = Number(($event.target as HTMLInputElement).value)"
                        class="w-full rs-slider rs-slider-themed"
                      />
                    </div>
                  </template>

                  <button
                    type="button"
                    @click="saveOverrides"
                    class="w-full h-8 rounded-md bg-[var(--accent-primary)] text-white text-xs font-medium btn-momentum"
                  >
                    Save Overrides
                  </button>
                </div>
              </div>

              <button
                type="button"
                @click="emit('search-elsewhere', display.title)"
                title="Search this title across all other sources"
                class="h-8.5 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] btn-momentum"
              >
                <Search class="w-3.5 h-3.5" />
                <span>Other Sources</span>
              </button>

              <HoldToConfirmButton
                v-if="inLibrary"
                label="Remove"
                holding-label="Keep holding"
                compact
                @confirm="handleRemove"
              >
                <template #icon>
                  <Trash2 class="w-3.5 h-3.5" />
                </template>
              </HoldToConfirmButton>
            </div>
          </div>
        </div>
      </section>

      <!-- Chapters Section (flat hairline rows!) -->
      <section class="max-w-5xl mx-auto px-6 py-6 space-y-4">
        <div class="flex flex-wrap items-center justify-between gap-3 pb-3 border-b border-[var(--border-hairline)]">
          <div class="flex items-center gap-3">
            <h2 class="text-sm font-semibold text-[var(--text-primary)]">Chapters</h2>
            <TapPillGlide
              :model-value="chapterFilter"
              :options="[
                { value: 'all', label: 'All', count: chapters.length },
                { value: 'unread', label: 'Unread' },
                { value: 'downloaded', label: 'Downloaded' },
              ]"
              @update:model-value="(v) => (chapterFilter = v as 'all' | 'unread' | 'downloaded')"
            />
          </div>

          <div class="flex items-center gap-2">
            <div class="relative w-44 sm:w-56">
              <Search class="w-3.5 h-3.5 absolute left-2.5 top-1/2 -translate-y-1/2 text-[var(--text-muted)] pointer-events-none" />
              <input
                v-model="chapterQuery"
                type="text"
                placeholder="Filter chapters..."
                class="w-full h-8 pl-8 pr-7 rounded-lg text-xs bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] placeholder:text-[var(--text-muted)] focus:outline-none focus:border-[var(--accent-primary)]"
              />
              <button
                v-if="chapterQuery"
                type="button"
                @click="chapterQuery = ''"
                class="absolute right-2 top-1/2 -translate-y-1/2 text-[var(--text-muted)] hover:text-[var(--text-primary)]"
              >
                <X class="w-3 h-3" />
              </button>
            </div>

            <button
              type="button"
              @click="chapterSort = chapterSort === 'desc' ? 'asc' : 'desc'"
              class="h-8 px-2.5 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] btn-momentum"
              title="Toggle chapter sort order"
            >
              <ArrowUpDown class="w-3.5 h-3.5" />
              <span class="font-mono text-[11px]">{{ chapterSort === 'desc' ? 'Newest' : 'Oldest' }}</span>
            </button>

            <button
              type="button"
              :disabled="downloadingBatch || chapters.length === 0"
              @click="downloadNext5"
              class="h-8 px-2.5 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs font-medium text-[var(--text-primary)] hover:border-[var(--border-strong)] btn-momentum disabled:opacity-45"
            >
              <Download class="w-3.5 h-3.5 text-[var(--text-secondary)]" />
              <span>{{ downloadingBatch ? 'Queuing...' : 'Download Next 5' }}</span>
            </button>
          </div>
        </div>

        <!-- Loading Skeletons -->
        <div v-if="loading" class="divide-y divide-[var(--border-hairline)]">
          <div v-for="n in 8" :key="n" class="py-3 flex items-center justify-between gap-4">
            <div class="space-y-1.5 flex-1">
              <div class="h-3.5 w-1/3 rounded skeleton-shimmer" />
              <div class="h-2.5 w-1/5 rounded skeleton-shimmer" />
            </div>
            <div class="h-6 w-16 rounded skeleton-shimmer" />
          </div>
        </div>

        <!-- Empty Chapters -->
        <div v-else-if="filteredChapters.length === 0" class="py-16 text-center text-xs text-[var(--text-muted)]">
          {{ chapters.length === 0 ? 'No chapters returned by this source yet.' : 'No chapters match your current filter.' }}
        </div>

        <!-- Flat Hairline Chapter Rows -->
        <div v-else class="divide-y divide-[var(--border-hairline)]">
          <div
            v-for="ch in filteredChapters"
            :key="ch.id"
            @click="startReading(ch, false)"
            class="group flex items-center justify-between gap-4 px-2 py-2.5 -mx-2 rounded-md hover:bg-[var(--bg-surface)] cursor-pointer transition-colors"
          >
            <div class="flex-1 min-w-0 space-y-1">
              <div class="flex items-center gap-2 min-w-0">
                <span
                  class="font-mono text-xs shrink-0 tabular-nums"
                  :class="chapterProgress(ch.id)?.completed ? 'text-[var(--text-muted)]' : 'text-[var(--text-secondary)]'"
                >
                  Ch. {{ ch.number }}
                </span>
                <span
                  class="text-[13px] font-medium truncate"
                  :class="chapterProgress(ch.id)?.completed ? 'text-[var(--text-muted)]' : 'text-[var(--text-primary)] group-hover:text-[var(--accent-primary)] transition-colors'"
                >
                  {{ ch.title || `Chapter ${ch.number}` }}
                </span>
              </div>

              <div class="flex items-center gap-2 font-mono text-[10.5px] text-[var(--text-muted)]">
                <span v-if="ch.scanlator">{{ ch.scanlator }}</span>
                <span v-if="ch.scanlator && ch.publishedAt">/</span>
                <span v-if="ch.publishedAt">{{ ch.publishedAt }}</span>
              </div>

              <!-- Per-row resume progress bar -->
              <div
                v-if="chapterPercent(ch.id) > 0 && !chapterProgress(ch.id)?.completed"
                class="flex items-center gap-2 pt-0.5 max-w-xs"
              >
                <div class="flex-1 h-[2px] rounded-full bg-[var(--bg-elevated)] overflow-hidden">
                  <div
                    class="h-full rounded-full"
                    :class="display.mediaType === 'novel' ? 'bg-[var(--accent-novel)]' : 'bg-[var(--accent-primary)]'"
                    :style="{ width: `${chapterPercent(ch.id)}%` }"
                  />
                </div>
                <span class="font-mono text-[10px] text-[var(--text-muted)] tabular-nums">
                  {{ chapterPercent(ch.id) }}%
                </span>
              </div>
            </div>

            <div class="flex items-center gap-1 shrink-0" @click.stop>
              <button
                type="button"
                @click="store.toggleChapterRead(display.id, ch, !chapterProgress(ch.id)?.completed)"
                class="h-7 px-2 rounded-md text-[11px] font-medium border border-transparent hover:border-[var(--border-hairline)] hover:bg-[var(--bg-elevated)] transition-colors"
                :class="
                  chapterProgress(ch.id)?.completed
                    ? 'text-[var(--accent-success)]'
                    : 'text-[var(--text-muted)] hover:text-[var(--text-primary)]'
                "
              >
                {{ chapterProgress(ch.id)?.completed ? 'Read' : 'Mark Read' }}
              </button>

              <DownloadStateButton
                :status="store.getDownloadForChapter(display.id, ch.id)?.status"
                :progress="store.getDownloadForChapter(display.id, ch.id)?.progress"
                @click="handleDownloadChapter(ch)"
              />
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>
