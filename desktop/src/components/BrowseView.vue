<script setup lang="ts">
import {
  Check,
  CheckCircle2,
  ChevronDown,
  HelpCircle,
  Loader2,
  Plus,
  RefreshCw,
  Search,
  ShieldAlert,
  SlidersHorizontal,
  WifiOff,
  X,
} from "lucide-vue-next";
import { computed, onMounted, ref, watch } from "vue";
import { useCoverTilt, useMagnetic } from "../composables/useMotion";
import { normalizeSourceStatus, useAppStore } from "../stores/app";
import type { BrowseFilters, SourceHealthStatus, SourceInfo, SourceSeries } from "../types";
import OriginMenu from "./ui/OriginMenu.vue";
import ProxiedImage from "./ui/ProxiedImage.vue";
import TapPillGlide from "./ui/TapPillGlide.vue";
import ToggleSquash from "./ui/ToggleSquash.vue";

const props = defineProps<{
  initialQuery?: string;
}>();

const emit = defineEmits<{
  (e: "select-source-series", series: SourceSeries): void;
  (e: "consumed-initial-query"): void;
}>();

const store = useAppStore();
const tilt = useCoverTilt(5.5);
const magnetic = useMagnetic(4);

const selectedSource = ref<string>("weebcentral");
const sourceMenuOpen = ref(false);
const filtersOpen = ref(true);

const searchScope = ref<"single" | "all">("single");
const query = ref("");
const activeQuery = ref("");
const page = ref(1);
const loading = ref(false);
const loadingMore = ref(false);
const checkingAll = ref(false);
const errorShake = ref(false);
const loadError = ref<string | null>(null);
const results = ref<SourceSeries[]>([]);
const hasMore = ref(true);

// Advanced Filters (shared across Manga & Light Novels!)
const filterComicType = ref<string>(""); // "" | "Manga" | "Manhwa" | "Manhua" | "OEL"
const filterStatus = ref<string>("");    // "" | "ongoing" | "completed" | "hiatus" | "canceled"
const filterGenre = ref<string>("");     // "" | genre name
const filterSort = ref<string>("popular");
const excludeAiMtl = ref<boolean>(false);

const comicTypes = [
  { value: "", label: "All Types" },
  { value: "Manga", label: "Manga" },
  { value: "Manhwa", label: "Manhwa" },
  { value: "Manhua", label: "Manhua" },
  { value: "OEL", label: "OEL" },
];

const statusOptions = [
  { value: "", label: "Any Status" },
  { value: "ongoing", label: "Ongoing" },
  { value: "completed", label: "Completed" },
  { value: "hiatus", label: "Hiatus" },
  { value: "canceled", label: "Canceled" },
];

const sortOptions = [
  { value: "popular", label: "Popular" },
  { value: "latest", label: "Latest Updated" },
  { value: "newest", label: "Recently Added" },
  { value: "alphabet", label: "Alphabetical" },
];

const mangaGenres = [
  "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Harem", "Historical",
  "Horror", "Isekai", "Josei", "Martial Arts", "Mecha", "Mystery", "Psychological",
  "Romance", "School Life", "Sci-fi", "Seinen", "Shoujo", "Shounen", "Slice of Life",
  "Sports", "Supernatural", "Thriller", "Tragedy",
];

const novelGenres = [
  "Action", "Adventure", "Comedy", "Drama", "Eastern", "Fantasy", "Game",
  "Gender Bender", "Harem", "Historical", "Horror", "Josei", "Martial Arts",
  "Mature", "Mecha", "Military", "Modern Life", "Mystery", "Psychological",
  "Reincarnation", "Romance", "School Life", "Sci-fi", "Seinen", "Shoujo",
  "Shounen", "Slice of Life", "Sports", "Supernatural", "System", "Tragedy", "Xuanhuan",
];

const mangaSources = computed(() =>
  store.sources.filter((s) => s.mediaType === "manga")
);
const novelSources = computed(() =>
  store.sources.filter((s) => s.mediaType === "novel")
);

const currentSourceInfo = computed(() =>
  store.sources.find((s) => s.id === selectedSource.value)
);

const isNovelSource = computed(
  () => currentSourceInfo.value?.mediaType === "novel"
);

const activeGenres = computed(() =>
  isNovelSource.value ? novelGenres : mangaGenres
);

const activeFilterCount = computed(() => {
  let c = 0;
  if (filterComicType.value && !isNovelSource.value) c++;
  if (filterStatus.value) c++;
  if (filterGenre.value) c++;
  if (excludeAiMtl.value && isNovelSource.value) c++;
  return c;
});

function buildFilters(): BrowseFilters {
  return {
    comicType: !isNovelSource.value && filterComicType.value ? filterComicType.value : undefined,
    status: filterStatus.value || undefined,
    genre: filterGenre.value || undefined,
    sort: filterSort.value || undefined,
    excludeAiMtl: isNovelSource.value ? excludeAiMtl.value : undefined,
  };
}

function sourceStatus(src: SourceInfo): SourceHealthStatus {
  return normalizeSourceStatus(src);
}

function isInLibrary(item: SourceSeries) {
  return store.isInLibrary(item.sourceId, item.externalId);
}

// Also apply client-side safety filter for MTL/AI and status
const displayedResults = computed(() => {
  return results.value.filter((item) => {
    if (excludeAiMtl.value && item.mediaType === "novel" && item.isMtl) return false;
    return true;
  });
});

const hiddenMtlCount = computed(() => {
  if (!excludeAiMtl.value || !isNovelSource.value) return 0;
  return results.value.filter((i) => i.isMtl).length;
});

const fallbackSourceId = computed(() =>
  isNovelSource.value ? "novelbuddy" : "weebcentral"
);

async function loadPopular(reset = true) {
  if (reset) {
    page.value = 1;
    results.value = [];
    loading.value = true;
    loadError.value = null;
    activeQuery.value = "";
  } else {
    loadingMore.value = true;
  }

  try {
    const fetched = await store.getPopularSource(
      selectedSource.value,
      page.value,
      buildFilters()
    );
    if (reset) {
      results.value = fetched;
    } else {
      const seen = new Set(results.value.map((r) => `${r.sourceId}:${r.externalId}`));
      results.value = [
        ...results.value,
        ...fetched.filter((r) => !seen.has(`${r.sourceId}:${r.externalId}`)),
      ];
    }
    hasMore.value = fetched.length >= 10;
  } catch (e) {
    loadError.value = String(e);
    hasMore.value = false;
  } finally {
    loading.value = false;
    loadingMore.value = false;
  }
}

async function runSearch(reset = true) {
  const q = query.value.trim();
  if (!q) {
    await loadPopular(true);
    return;
  }

  if (reset) {
    page.value = 1;
    results.value = [];
    loading.value = true;
    loadError.value = null;
    activeQuery.value = q;
  } else {
    loadingMore.value = true;
  }

  const filters = buildFilters();
  try {
    if (searchScope.value === "all") {
      const targets = store.sources.filter((s) => sourceStatus(s) !== "blocked");
      const settled = await Promise.allSettled(
        targets.map((s) => store.searchSource(s.id, q, page.value, filters))
      );
      const merged: SourceSeries[] = [];
      for (const s of settled) {
        if (s.status === "fulfilled") merged.push(...s.value);
      }
      if (reset) {
        results.value = merged;
      } else {
        const seen = new Set(results.value.map((r) => `${r.sourceId}:${r.externalId}`));
        results.value = [
          ...results.value,
          ...merged.filter((r) => !seen.has(`${r.sourceId}:${r.externalId}`)),
        ];
      }
      hasMore.value = merged.length >= 12;
    } else {
      const fetched = await store.searchSource(selectedSource.value, q, page.value, filters);
      if (reset) {
        results.value = fetched;
      } else {
        const seen = new Set(results.value.map((r) => `${r.sourceId}:${r.externalId}`));
        results.value = [
          ...results.value,
          ...fetched.filter((r) => !seen.has(`${r.sourceId}:${r.externalId}`)),
        ];
      }
      hasMore.value = fetched.length >= 10;
    }
  } catch (e) {
    loadError.value = String(e);
    errorShake.value = true;
    setTimeout(() => (errorShake.value = false), 320);
    store.showToast(`Search failed: ${String(e)}`, "error");
  } finally {
    loading.value = false;
    loadingMore.value = false;
  }
}

function clearSearch() {
  query.value = "";
  if (activeQuery.value) loadPopular(true);
}

function resetFilters() {
  filterComicType.value = "";
  filterStatus.value = "";
  filterGenre.value = "";
  filterSort.value = "popular";
  excludeAiMtl.value = false;
  activeQuery.value ? runSearch(true) : loadPopular(true);
}

async function applyFilters() {
  if (activeQuery.value) await runSearch(true);
  else await loadPopular(true);
}

async function selectSource(id: string) {
  selectedSource.value = id;
  searchScope.value = "single";
  sourceMenuOpen.value = false;
  filterGenre.value = "";
  if (activeQuery.value) await runSearch(true);
  else await loadPopular(true);
}

async function toggleLibraryItem(item: SourceSeries) {
  if (isInLibrary(item)) {
    const existing = store.findLibrarySeries(item.sourceId, item.externalId);
    if (existing) await store.removeSeries(existing.id);
  } else {
    await store.addSeriesToLibrary(item);
  }
}

async function loadMore() {
  page.value += 1;
  if (activeQuery.value) await runSearch(false);
  else await loadPopular(false);
}

async function checkAllHealth() {
  checkingAll.value = true;
  try {
    await store.checkAllSourcesHealth();
    store.showToast("Source health checks complete", "info");
  } finally {
    checkingAll.value = false;
  }
}

watch(
  () => store.sources,
  (list) => {
    if (list.length > 0 && !list.some((s) => s.id === selectedSource.value)) {
      const def = list.find((s) => s.isDefault) || list[0];
      selectedSource.value = def.id;
    }
  },
  { immediate: true }
);

onMounted(() => {
  const def = store.sources.find((s) => s.id === "weebcentral")
    || store.sources.find((s) => s.isDefault)
    || store.sources[0];
  if (def) selectedSource.value = def.id;
  if (props.initialQuery?.trim()) {
    query.value = props.initialQuery.trim();
    searchScope.value = "all";
    emit("consumed-initial-query");
    runSearch(true);
  } else {
    loadPopular(true);
  }
});
</script>

<template>
  <div class="flex-1 flex flex-col min-h-0 overflow-hidden bg-[var(--bg-canvas)]">
    <!-- Clean Editorial Header -->
    <header class="shrink-0 pt-6 pb-4 px-7 flex flex-wrap items-end justify-between gap-4">
      <div class="flex items-baseline gap-3 min-w-0">
        <h1 class="text-[22px] font-semibold tracking-[-0.025em] leading-[1.2] text-[var(--text-primary)]">
          Browse
        </h1>
        <span class="font-mono text-[11.5px] text-[var(--text-muted)] truncate">
          {{ currentSourceInfo?.name || selectedSource }} /
          <span :key="displayedResults.length" class="number-pop">{{ displayedResults.length }}</span> titles
          <span v-if="hiddenMtlCount > 0"> ({{ hiddenMtlCount }} MTL hidden)</span>
        </span>
      </div>

      <div class="flex flex-wrap items-center gap-2">
        <!-- Single Source Switcher OriginMenu (no noisy 9-pill status wall!) -->
        <OriginMenu
          :open="sourceMenuOpen"
          origin="top-right"
          width-class="w-72"
          @close="sourceMenuOpen = false"
        >
          <template #trigger>
            <button
              type="button"
              @click="sourceMenuOpen = !sourceMenuOpen"
              class="h-8.5 px-3 inline-flex items-center gap-2 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs font-medium text-[var(--text-primary)] hover:border-[var(--border-strong)] btn-momentum"
            >
              <CheckCircle2
                v-if="currentSourceInfo && sourceStatus(currentSourceInfo) === 'online'"
                class="w-3.5 h-3.5 text-[var(--accent-success)]"
              />
              <ShieldAlert
                v-else-if="currentSourceInfo && sourceStatus(currentSourceInfo) === 'cloudflare'"
                class="w-3.5 h-3.5 text-[var(--accent-warning)]"
              />
              <WifiOff
                v-else-if="currentSourceInfo && (sourceStatus(currentSourceInfo) === 'blocked' || sourceStatus(currentSourceInfo) === 'offline')"
                class="w-3.5 h-3.5 text-[var(--accent-danger)]"
              />
              <HelpCircle v-else class="w-3.5 h-3.5 text-[var(--text-muted)]" />
              <span>{{ currentSourceInfo?.name || selectedSource }}</span>
              <ChevronDown class="w-3.5 h-3.5 text-[var(--text-muted)]" />
            </button>
          </template>

          <div class="p-2 space-y-2 max-h-[420px] overflow-y-auto">
            <div>
              <p class="px-2 pb-1 text-[10.5px] font-mono uppercase text-[var(--text-muted)]">Manga</p>
              <button
                v-for="src in mangaSources"
                :key="src.id"
                type="button"
                @click="selectSource(src.id)"
                class="w-full flex items-center justify-between px-2.5 py-2 rounded-md text-xs transition-colors"
                :class="
                  selectedSource === src.id
                    ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)] font-medium'
                    : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60 hover:text-[var(--text-primary)]'
                "
              >
                <span class="flex items-center gap-2">
                  <Loader2 v-if="sourceStatus(src) === 'checking'" class="w-3.5 h-3.5 animate-spin text-[var(--text-muted)]" />
                  <CheckCircle2 v-else-if="sourceStatus(src) === 'online'" class="w-3.5 h-3.5 text-[var(--accent-success)]" />
                  <ShieldAlert v-else-if="sourceStatus(src) === 'cloudflare'" class="w-3.5 h-3.5 text-[var(--accent-warning)]" />
                  <WifiOff v-else-if="sourceStatus(src) === 'blocked' || sourceStatus(src) === 'offline'" class="w-3.5 h-3.5 text-[var(--accent-danger)]" />
                  <HelpCircle v-else class="w-3.5 h-3.5 text-[var(--text-muted)]" />
                  <span>{{ src.name }}</span>
                </span>
                <Check v-if="selectedSource === src.id" class="w-3.5 h-3.5 text-[var(--accent-primary)]" />
              </button>
            </div>

            <div class="border-t border-[var(--border-hairline)] pt-2">
              <p class="px-2 pb-1 text-[10.5px] font-mono uppercase text-[var(--text-muted)]">Light Novels and Books</p>
              <button
                v-for="src in novelSources"
                :key="src.id"
                type="button"
                @click="selectSource(src.id)"
                class="w-full flex items-center justify-between px-2.5 py-2 rounded-md text-xs transition-colors"
                :class="
                  selectedSource === src.id
                    ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)] font-medium'
                    : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60 hover:text-[var(--text-primary)]'
                "
              >
                <span class="flex items-center gap-2">
                  <Loader2 v-if="sourceStatus(src) === 'checking'" class="w-3.5 h-3.5 animate-spin text-[var(--text-muted)]" />
                  <CheckCircle2 v-else-if="sourceStatus(src) === 'online'" class="w-3.5 h-3.5 text-[var(--accent-success)]" />
                  <ShieldAlert v-else-if="sourceStatus(src) === 'cloudflare'" class="w-3.5 h-3.5 text-[var(--accent-warning)]" />
                  <WifiOff v-else-if="sourceStatus(src) === 'blocked' || sourceStatus(src) === 'offline'" class="w-3.5 h-3.5 text-[var(--accent-danger)]" />
                  <HelpCircle v-else class="w-3.5 h-3.5 text-[var(--text-muted)]" />
                  <span>{{ src.name }}</span>
                </span>
                <Check v-if="selectedSource === src.id" class="w-3.5 h-3.5 text-[var(--accent-novel)]" />
              </button>
            </div>

            <div class="border-t border-[var(--border-hairline)] pt-2">
              <button
                type="button"
                :disabled="checkingAll"
                @click="checkAllHealth"
                class="w-full h-8 inline-flex items-center justify-center gap-1.5 rounded-md text-[11.5px] font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]"
              >
                <RefreshCw class="w-3 h-3" :class="{ 'animate-spin': checkingAll }" />
                <span>Check All Sources</span>
              </button>
            </div>
          </div>
        </OriginMenu>

        <!-- Search Form -->
        <form @submit.prevent="runSearch(true)" :class="{ 'error-shake': errorShake }" class="flex items-center gap-2">
          <div class="relative w-52 sm:w-64">
            <Search class="w-3.5 h-3.5 absolute left-2.5 top-1/2 -translate-y-1/2 text-[var(--text-muted)] pointer-events-none" />
            <input
              v-model="query"
              type="text"
              placeholder="Search titles..."
              class="w-full h-8.5 pl-8 pr-8 rounded-lg text-xs bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] placeholder:text-[var(--text-muted)] focus:outline-none focus:border-[var(--accent-primary)] transition-colors"
            />
            <Transition name="dissolve">
              <button
                v-if="query"
                type="button"
                @click="clearSearch"
                class="absolute right-2 top-1/2 -translate-y-1/2 p-0.5 text-[var(--text-muted)] hover:text-[var(--text-primary)]"
              >
                <X class="w-3.5 h-3.5" />
              </button>
            </Transition>
          </div>

          <button
            type="submit"
            @mousemove="magnetic.onMouseMove"
            @mouseleave="magnetic.onMouseLeave"
            class="magnetic-cta h-8.5 px-4 rounded-lg text-xs font-semibold bg-[var(--cta-bg)] text-[var(--cta-fg)] hover:bg-[var(--cta-hover)]"
          >
            Search
          </button>
        </form>
      </div>
    </header>

    <!-- Scope + Filter Bar -->
    <div class="shrink-0 px-7 pb-3.5 border-b border-[var(--border-hairline)] space-y-3">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-3">
          <TapPillGlide
            :model-value="searchScope"
            :options="[
              { value: 'single', label: 'This Source' },
              { value: 'all', label: 'All Sources' },
            ]"
            @update:model-value="(v) => (searchScope = v as 'single' | 'all')"
          />

          <button
            type="button"
            @click="filtersOpen = !filtersOpen"
            class="h-8 px-2.5 inline-flex items-center gap-1.5 rounded-lg border text-xs font-medium btn-momentum"
            :class="
              activeFilterCount > 0 || filtersOpen
                ? 'border-[var(--border-strong)] bg-[var(--bg-elevated)] text-[var(--text-primary)]'
                : 'border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)]'
            "
          >
            <SlidersHorizontal class="w-3.5 h-3.5" />
            <span>Filters</span>
            <span v-if="activeFilterCount > 0" :key="activeFilterCount" class="number-pop font-mono text-[10px] px-1.5 rounded bg-[var(--accent-primary)] text-white">
              {{ activeFilterCount }}
            </span>
          </button>
        </div>

        <!-- NovelBuddy AI / MTL Filter -->
        <div v-if="isNovelSource" class="flex items-center gap-2.5 text-xs text-[var(--text-secondary)]">
          <span>Hide MTL / AI</span>
          <ToggleSquash v-model="excludeAiMtl" @update:model-value="applyFilters" />
        </div>
      </div>

      <!-- Expandable Filter Controls (Type / Status / Genre / Sort) -->
      <div v-if="filtersOpen" class="flex flex-wrap items-center gap-2">
        <!-- Comic Type (Manga / Manhwa / Manhua / OEL) -->
        <select
          v-if="!isNovelSource"
          v-model="filterComicType"
          @change="applyFilters"
          class="h-8 px-2.5 rounded-lg text-xs bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
        >
          <option v-for="t in comicTypes" :key="t.value" :value="t.value">{{ t.label }}</option>
        </select>

        <!-- Status (Ongoing / Completed / Hiatus / Canceled) -->
        <select
          v-model="filterStatus"
          @change="applyFilters"
          class="h-8 px-2.5 rounded-lg text-xs bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
        >
          <option v-for="s in statusOptions" :key="s.value" :value="s.value">{{ s.label }}</option>
        </select>

        <!-- Genre -->
        <select
          v-model="filterGenre"
          @change="applyFilters"
          class="h-8 px-2.5 rounded-lg text-xs bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
        >
          <option value="">All Genres</option>
          <option v-for="g in activeGenres" :key="g" :value="g">{{ g }}</option>
        </select>

        <!-- Sort -->
        <select
          v-model="filterSort"
          @change="applyFilters"
          class="h-8 px-2.5 rounded-lg text-xs bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
        >
          <option v-for="s in sortOptions" :key="s.value" :value="s.value">{{ s.label }}</option>
        </select>

        <button
          v-if="activeFilterCount > 0 || filterSort !== 'popular'"
          type="button"
          @click="resetFilters"
          class="h-8 px-2.5 text-xs text-[var(--text-muted)] hover:text-[var(--text-primary)]"
        >
          Reset
        </button>
      </div>
    </div>

    <!-- Catalog Body -->
    <div class="flex-1 overflow-y-auto px-7 py-6 space-y-6">
      <!-- Honest Error Banner -->
      <div
        v-if="loadError"
        class="flex flex-wrap items-center justify-between gap-4 px-4 py-3 rounded-lg border border-[var(--border-strong)] bg-[var(--bg-surface)] text-xs"
      >
        <div class="flex items-start gap-2.5 min-w-0">
          <WifiOff class="w-4 h-4 text-[var(--accent-danger)] shrink-0 mt-0.5" />
          <p class="text-[var(--text-secondary)] break-words">{{ loadError }}</p>
        </div>
        <div class="flex items-center gap-2 shrink-0">
          <button
            v-if="selectedSource !== fallbackSourceId"
            type="button"
            @click="selectSource(fallbackSourceId)"
            class="h-7.5 px-3 rounded-md bg-[var(--cta-bg)] text-[var(--cta-fg)] text-xs font-medium"
          >
            Switch to {{ isNovelSource ? 'NovelBuddy' : 'WeebCentral' }}
          </button>
          <button
            type="button"
            @click="activeQuery ? runSearch(true) : loadPopular(true)"
            class="h-7.5 px-3 rounded-md border border-[var(--border-hairline)] text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]"
          >
            Retry
          </button>
        </div>
      </div>

      <!-- Loading Skeletons -->
      <div
        v-if="loading"
        class="grid gap-x-5 gap-y-7"
        style="grid-template-columns: repeat(auto-fill, minmax(158px, 1fr))"
      >
        <div v-for="n in 14" :key="n" class="space-y-2.5">
          <div class="aspect-[2/3] rounded-[5px] skeleton-shimmer" />
          <div class="h-3 w-4/5 rounded skeleton-shimmer" />
          <div class="h-2.5 w-1/2 rounded skeleton-shimmer" />
        </div>
      </div>

      <!-- Results Grid -->
      <div
        v-else-if="displayedResults.length > 0"
        class="grid gap-x-5 gap-y-7"
        style="grid-template-columns: repeat(auto-fill, minmax(158px, 1fr))"
      >
        <div
          v-for="(item, idx) in displayedResults"
          :key="`${item.sourceId}:${item.externalId}`"
          class="group stagger-reveal cursor-pointer"
          :style="{ animationDelay: `${Math.min(idx * 16, 180)}ms` }"
          @click="emit('select-source-series', item)"
        >
          <div
            class="book-cover w-full aspect-[2/3]"
            @mousemove="tilt.onMouseMove"
            @mouseleave="tilt.onMouseLeave"
          >
            <ProxiedImage
              :src="item.coverUrl"
              :referer="item.referer"
              :alt="item.title"
              img-class="transition-transform duration-300 group-hover:scale-[1.03]"
            />

            <!-- In Library Check Badge -->
            <span
              v-if="isInLibrary(item)"
              class="absolute top-2 right-2 z-10 w-5.5 h-5.5 rounded-full bg-[var(--accent-success)] text-white flex items-center justify-center shadow"
              title="In Library"
            >
              <svg viewBox="0 0 24 24" class="w-3.5 h-3.5" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
                <path d="M5 13l4 4L19 7" class="check-draw" />
              </svg>
            </span>

            <!-- Hover Action Bar -->
            <div
              class="absolute inset-x-2 bottom-2 z-10 opacity-0 translate-y-1.5 group-hover:opacity-100 group-hover:translate-y-0 transition-all duration-180"
              @click.stop="toggleLibraryItem(item)"
            >
              <button
                type="button"
                class="w-full h-8 rounded-md text-[11.5px] font-semibold backdrop-blur-md flex items-center justify-center gap-1.5 transition-colors"
                :class="
                  isInLibrary(item)
                    ? 'bg-[var(--accent-success)]/90 text-white'
                    : 'bg-black/80 text-white hover:bg-black'
                "
              >
                <Transition name="text-swap" mode="out-in">
                  <span v-if="isInLibrary(item)" key="in" class="inline-flex items-center gap-1">
                    <Check class="w-3.5 h-3.5" /> In Library
                  </span>
                  <span v-else key="add" class="inline-flex items-center gap-1">
                    <Plus class="w-3.5 h-3.5" /> Add to Library
                  </span>
                </Transition>
              </button>
            </div>

            <span class="book-cover-glare" />
          </div>

          <div class="mt-2.5 space-y-0.5 px-0.5">
            <p class="text-[13px] font-medium leading-[1.35] text-[var(--text-primary)] line-clamp-2 group-hover:text-[var(--accent-primary)] transition-colors">
              {{ item.title }}
            </p>
            <p class="text-[11px] text-[var(--text-muted)] truncate">
              {{ item.comicType || (item.mediaType === 'novel' ? 'Novel' : 'Manga') }}
              / {{ item.status }}
              <span v-if="item.isMtl" class="text-[var(--accent-warning)]"> / MTL</span>
            </p>
          </div>
        </div>
      </div>

      <!-- Empty Results -->
      <div v-else-if="!loadError" class="py-24 text-center space-y-3">
        <p class="text-sm font-medium text-[var(--text-primary)]">No titles matched these filters</p>
        <p class="text-xs text-[var(--text-muted)]">Try broadening your genre, status, or search query.</p>
        <button
          v-if="activeFilterCount > 0"
          type="button"
          @click="resetFilters"
          class="h-8 px-3.5 rounded-lg border border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]"
        >
          Clear Filters
        </button>
      </div>

      <!-- Load More -->
      <div v-if="!loading && displayedResults.length > 0 && hasMore" class="flex justify-center pt-2 pb-4">
        <button
          type="button"
          :disabled="loadingMore"
          @click="loadMore"
          class="h-9 px-5 rounded-lg border border-[var(--border-strong)] bg-[var(--bg-surface)] text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--bg-elevated)] btn-momentum disabled:opacity-50"
        >
          {{ loadingMore ? 'Loading...' : 'Load More' }}
        </button>
      </div>
    </div>
  </div>
</template>
