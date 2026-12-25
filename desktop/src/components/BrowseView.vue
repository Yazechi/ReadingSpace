<script setup lang="ts">
import {
  AlertTriangle,
  Check,
  CheckCircle2,
  HelpCircle,
  Loader2,
  Plus,
  RefreshCw,
  Search,
  ShieldAlert,
  WifiOff,
  X,
} from "lucide-vue-next";
import { computed, onMounted, ref, watch } from "vue";
import { normalizeSourceStatus, useAppStore } from "../stores/app";
import type { SourceHealthStatus, SourceInfo, SourceSeries } from "../types";
import ProxiedImage from "./ui/ProxiedImage.vue";

const emit = defineEmits<{
  (e: "select-source-series", series: SourceSeries): void;
}>();

const store = useAppStore();

const selectedSource = ref<string>("weebcentral");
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

const mangaSources = computed(() =>
  store.sources.filter((s) => s.mediaType === "manga")
);
const novelSources = computed(() =>
  store.sources.filter((s) => s.mediaType === "novel")
);

const currentSourceInfo = computed(() =>
  store.sources.find((s) => s.id === selectedSource.value)
);

function sourceStatus(src: SourceInfo): SourceHealthStatus {
  return normalizeSourceStatus(src);
}

function statusMeta(status: SourceHealthStatus): {
  label: string;
  cls: string;
} {
  switch (status) {
    case "online":
      return { label: "Online", cls: "text-[var(--accent-success)]" };
    case "blocked":
      return { label: "ISP Blocked", cls: "text-[var(--accent-primary)]" };
    case "cloudflare":
      return { label: "Cloudflare", cls: "text-[var(--accent-warning)]" };
    case "offline":
      return { label: "Offline", cls: "text-[var(--accent-primary)]" };
    case "checking":
      return { label: "Checking", cls: "text-[var(--text-muted)]" };
    default:
      return { label: "Unchecked", cls: "text-[var(--text-muted)]" };
  }
}

function isInLibrary(item: SourceSeries) {
  return store.isInLibrary(item.sourceId, item.externalId);
}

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
    const fetched = await store.getPopularSource(selectedSource.value, page.value);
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
    errorShake.value = true;
    setTimeout(() => (errorShake.value = false), 320);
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

  try {
    if (searchScope.value === "all") {
      const targets = store.sources.filter((s) => sourceStatus(s) !== "blocked");
      const settled = await Promise.allSettled(
        targets.map((s) => store.searchSource(s.id, q, page.value))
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
      if (reset && merged.length === 0) {
        store.showToast("No results across reachable sources", "info");
      }
    } else {
      const fetched = await store.searchSource(selectedSource.value, q, page.value);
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
      if (reset && fetched.length === 0) {
        store.showToast(`No results found on ${currentSourceInfo.value?.name || selectedSource.value}`, "info");
      }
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
  if (activeQuery.value) {
    loadPopular(true);
  }
}

async function selectSource(id: string) {
  selectedSource.value = id;
  searchScope.value = "single";
  if (activeQuery.value) {
    await runSearch(true);
  } else {
    await loadPopular(true);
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
  loadPopular(true);
});
</script>

<template>
  <div class="flex-1 flex flex-col min-h-0 overflow-hidden">
    <!-- Top Search Header -->
    <header class="shrink-0 h-14 px-6 border-b border-[var(--border-hairline)] flex items-center justify-between gap-4 bg-[var(--bg-canvas)]">
      <div class="flex items-baseline gap-3 min-w-0">
        <h1 class="text-[15px] font-semibold text-[var(--text-primary)] tracking-tight">Browse</h1>
        <span class="font-mono text-[11px] text-[var(--text-muted)] truncate">
          {{
            activeQuery
              ? `Search "${activeQuery}"`
              : `Popular / ${currentSourceInfo?.name || selectedSource}`
          }}
        </span>
      </div>

      <form
        @submit.prevent="runSearch(true)"
        :class="{ 'error-shake': errorShake }"
        class="flex items-center gap-2"
      >
        <div class="hidden md:inline-flex items-center p-0.5 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-hairline)]">
          <button
            type="button"
            @click="searchScope = 'single'"
            class="px-2.5 py-1 rounded-[5px] text-[11.5px] font-medium transition-colors"
            :class="searchScope === 'single' ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)]'"
          >
            This Source
          </button>
          <button
            type="button"
            @click="searchScope = 'all'"
            class="px-2.5 py-1 rounded-[5px] text-[11.5px] font-medium transition-colors"
            :class="searchScope === 'all' ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)]'"
          >
            All Sources
          </button>
        </div>

        <div class="relative w-56 sm:w-72">
          <Search class="w-3.5 h-3.5 absolute left-2.5 top-1/2 -translate-y-1/2 text-[var(--text-muted)] pointer-events-none" />
          <input
            v-model="query"
            type="text"
            placeholder="Search titles or authors..."
            class="w-full h-8.5 pl-8 pr-8 rounded-lg text-xs bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] placeholder:text-[var(--text-muted)] focus:outline-none focus:border-[var(--accent-primary)] transition-colors"
          />
          <Transition name="dissolve">
            <button
              v-if="query"
              type="button"
              @click="clearSearch"
              aria-label="Clear search"
              class="absolute right-2 top-1/2 -translate-y-1/2 p-0.5 text-[var(--text-muted)] hover:text-[var(--text-primary)]"
            >
              <X class="w-3.5 h-3.5" />
            </button>
          </Transition>
        </div>

        <button
          type="submit"
          class="h-8.5 px-3.5 rounded-lg text-xs font-medium bg-[var(--accent-primary)] hover:bg-[var(--accent-primary-hover)] text-white btn-momentum"
        >
          Search
        </button>
      </form>
    </header>

    <!-- Horizontal Grouped Source Selector -->
    <div class="shrink-0 px-6 py-2.5 border-b border-[var(--border-hairline)] bg-[var(--bg-surface)]/45 flex items-center justify-between gap-4 overflow-x-auto no-scrollbar">
      <div class="flex items-center gap-4 min-w-0">
        <!-- Manga Group -->
        <div class="flex items-center gap-1.5 shrink-0">
          <span class="font-mono text-[10px] uppercase tracking-wider text-[var(--text-muted)] mr-1">
            Manga
          </span>
          <button
            v-for="src in mangaSources"
            :key="src.id"
            type="button"
            @click="selectSource(src.id)"
            :title="src.message || statusMeta(sourceStatus(src)).label"
            :class="
              selectedSource === src.id && searchScope === 'single'
                ? 'bg-[var(--bg-elevated)] border-[var(--border-strong)] text-[var(--text-primary)]'
                : 'bg-transparent border-[var(--border-hairline)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]/40'
            "
            class="h-7 px-2.5 inline-flex items-center gap-1.5 rounded-md border text-[11.5px] font-medium whitespace-nowrap btn-momentum"
          >
            <Loader2 v-if="sourceStatus(src) === 'checking'" class="w-3 h-3 animate-spin text-[var(--text-muted)]" />
            <CheckCircle2 v-else-if="sourceStatus(src) === 'online'" class="w-3 h-3 text-[var(--accent-success)]" />
            <ShieldAlert v-else-if="sourceStatus(src) === 'cloudflare'" class="w-3 h-3 text-[var(--accent-warning)]" />
            <WifiOff v-else-if="sourceStatus(src) === 'blocked' || sourceStatus(src) === 'offline'" class="w-3 h-3 text-[var(--accent-primary)]" />
            <HelpCircle v-else class="w-3 h-3 text-[var(--text-muted)]" />
            <span>{{ src.name }}</span>
          </button>
        </div>

        <div class="h-4 w-px bg-[var(--border-hairline)] shrink-0" />

        <!-- Light Novels Group -->
        <div class="flex items-center gap-1.5 shrink-0">
          <span class="font-mono text-[10px] uppercase tracking-wider text-[var(--text-muted)] mr-1">
            Novels
          </span>
          <button
            v-for="src in novelSources"
            :key="src.id"
            type="button"
            @click="selectSource(src.id)"
            :title="src.message || statusMeta(sourceStatus(src)).label"
            :class="
              selectedSource === src.id && searchScope === 'single'
                ? 'bg-[var(--bg-elevated)] border-[var(--border-strong)] text-[var(--text-primary)]'
                : 'bg-transparent border-[var(--border-hairline)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]/40'
            "
            class="h-7 px-2.5 inline-flex items-center gap-1.5 rounded-md border text-[11.5px] font-medium whitespace-nowrap btn-momentum"
          >
            <Loader2 v-if="sourceStatus(src) === 'checking'" class="w-3 h-3 animate-spin text-[var(--text-muted)]" />
            <CheckCircle2 v-else-if="sourceStatus(src) === 'online'" class="w-3 h-3 text-[var(--accent-success)]" />
            <ShieldAlert v-else-if="sourceStatus(src) === 'cloudflare'" class="w-3 h-3 text-[var(--accent-warning)]" />
            <WifiOff v-else-if="sourceStatus(src) === 'blocked' || sourceStatus(src) === 'offline'" class="w-3 h-3 text-[var(--accent-primary)]" />
            <HelpCircle v-else class="w-3 h-3 text-[var(--text-muted)]" />
            <span>{{ src.name }}</span>
          </button>
        </div>
      </div>

      <button
        type="button"
        :disabled="checkingAll"
        @click="checkAllHealth"
        class="h-7 px-2.5 inline-flex items-center gap-1.5 rounded-md border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[11px] font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:border-[var(--border-strong)] shrink-0 btn-momentum disabled:opacity-50"
      >
        <RefreshCw class="w-3 h-3" :class="{ 'animate-spin': checkingAll }" />
        <span>Check All</span>
      </button>
    </div>

    <!-- Feed Body -->
    <div class="flex-1 overflow-y-auto px-6 py-5 space-y-6">
      <!-- Source Health Diagnostic Banner (shown honestly if current source is blocked or CF gated) -->
      <div
        v-if="currentSourceInfo && (sourceStatus(currentSourceInfo) === 'blocked' || sourceStatus(currentSourceInfo) === 'cloudflare')"
        class="flex items-start justify-between gap-4 px-4 py-3 rounded-lg border border-[var(--border-strong)] bg-[var(--bg-surface)] text-xs"
      >
        <div class="flex items-start gap-2.5">
          <ShieldAlert
            v-if="sourceStatus(currentSourceInfo) === 'cloudflare'"
            class="w-4 h-4 mt-0.5 shrink-0 text-[var(--accent-warning)]"
          />
          <AlertTriangle
            v-else
            class="w-4 h-4 mt-0.5 shrink-0 text-[var(--accent-primary)]"
          />
          <div class="space-y-0.5">
            <p class="font-semibold text-[var(--text-primary)]">
              {{ currentSourceInfo.name }} / {{ statusMeta(sourceStatus(currentSourceInfo)).label }}
            </p>
            <p class="text-[var(--text-secondary)]">
              {{
                currentSourceInfo.message ||
                (sourceStatus(currentSourceInfo) === 'cloudflare'
                  ? 'This host requires a browser challenge. Switch to NovelBuddy, Gutendex, or WeebCentral for direct access.'
                  : 'Your ISP or network appears to block or reset TLS connections to this host. Try WeebCentral or MangaKatana.')
              }}
            </p>
          </div>
        </div>
        <button
          type="button"
          @click="selectSource(currentSourceInfo.mediaType === 'novel' ? 'novelbuddy' : 'weebcentral')"
          class="h-7 px-2.5 rounded-md bg-[var(--bg-elevated)] border border-[var(--border-hairline)] text-[11px] font-medium text-[var(--text-primary)] shrink-0 btn-momentum"
        >
          Switch Default
        </button>
      </div>

      <!-- Loading Skeletons -->
      <div
        v-if="loading"
        class="grid gap-x-4 gap-y-6"
        style="grid-template-columns: repeat(auto-fill, minmax(156px, 1fr));"
      >
        <div v-for="n in 14" :key="n" class="space-y-2">
          <div class="aspect-[2/3] rounded-lg skeleton-shimmer border border-[var(--border-hairline)]" />
          <div class="h-3 w-4/5 rounded skeleton-shimmer" />
          <div class="h-2.5 w-1/2 rounded skeleton-shimmer" />
        </div>
      </div>

      <!-- Error / Empty Feed State -->
      <div
        v-else-if="results.length === 0"
        class="py-20 flex flex-col items-center justify-center text-center max-w-md mx-auto space-y-3"
      >
        <p class="text-sm font-semibold text-[var(--text-primary)]">
          {{ loadError ? 'Unable to load catalog' : 'No catalog entries returned' }}
        </p>
        <p class="text-xs text-[var(--text-secondary)] leading-relaxed">
          {{
            loadError
              ? loadError
              : 'Live catalog browsing connects through the ReadingSpace desktop runtime. Try searching, switching sources, or running Check All.'
          }}
        </p>
        <div class="flex items-center gap-2 pt-1">
          <button
            type="button"
            @click="activeQuery ? runSearch(true) : loadPopular(true)"
            class="h-8.5 px-3.5 rounded-lg text-xs font-medium bg-[var(--accent-primary)] text-white btn-momentum"
          >
            Retry
          </button>
          <button
            v-if="selectedSource !== 'weebcentral'"
            type="button"
            @click="selectSource('weebcentral')"
            class="h-8.5 px-3.5 rounded-lg text-xs font-medium bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] btn-momentum"
          >
            Open WeebCentral
          </button>
        </div>
      </div>

      <!-- Results Grid -->
      <template v-else>
        <div
          class="grid gap-x-4 gap-y-6"
          style="grid-template-columns: repeat(auto-fill, minmax(156px, 1fr));"
        >
          <div
            v-for="item in results"
            :key="`${item.sourceId}:${item.externalId}`"
            class="group cursor-pointer"
            @click="emit('select-source-series', item)"
          >
            <div class="relative aspect-[2/3] rounded-lg overflow-hidden bg-[var(--bg-surface)] border border-[var(--border-hairline)] group-hover:border-[var(--border-strong)] tilt-card">
              <ProxiedImage
                :src="item.coverUrl"
                :referer="item.referer || currentSourceInfo?.referer"
                :alt="item.title"
              />

              <span class="absolute top-2 left-2 px-1.5 py-0.5 rounded font-mono text-[9.5px] font-medium uppercase bg-black/70 text-white/95 backdrop-blur-sm leading-none">
                {{ item.sourceId }}
              </span>

              <button
                type="button"
                @click.stop="store.addSeriesToLibrary(item)"
                :title="isInLibrary(item) ? 'In Library' : 'Add to Library'"
                :class="
                  isInLibrary(item)
                    ? 'bg-[var(--accent-success)] text-white'
                    : 'bg-black/75 text-white hover:bg-[var(--accent-primary)]'
                "
                class="absolute bottom-2 right-2 h-8 px-2.5 inline-flex items-center gap-1 rounded-md text-[11px] font-medium backdrop-blur-sm btn-momentum"
              >
                <Transition name="text-swap" mode="out-in">
                  <span v-if="isInLibrary(item)" key="in" class="inline-flex items-center gap-1">
                    <Check class="w-3.5 h-3.5" />
                    <span class="hidden group-hover:inline">Saved</span>
                  </span>
                  <span v-else key="add" class="inline-flex items-center gap-1">
                    <Plus class="w-3.5 h-3.5" />
                    <span class="hidden group-hover:inline">Add</span>
                  </span>
                </Transition>
              </button>
            </div>

            <div class="mt-2 space-y-0.5 px-0.5">
              <p class="text-[12.5px] font-medium text-[var(--text-primary)] line-clamp-2 leading-snug group-hover:text-[var(--accent-primary)] transition-colors">
                {{ item.title }}
              </p>
              <p class="text-[11px] text-[var(--text-muted)] truncate">
                {{ item.author || item.status || 'Unknown' }}
              </p>
            </div>
          </div>
        </div>

        <div v-if="hasMore" class="flex justify-center pt-2 pb-6">
          <button
            type="button"
            :disabled="loadingMore"
            @click="loadMore"
            class="h-9 px-5 inline-flex items-center gap-2 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum disabled:opacity-50"
          >
            <Loader2 v-if="loadingMore" class="w-3.5 h-3.5 animate-spin" />
            <span>{{ loadingMore ? 'Loading...' : 'Load More' }}</span>
          </button>
        </div>
      </template>
    </div>
  </div>
</template>
