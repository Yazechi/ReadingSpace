<script setup lang="ts">
import {
  ArrowUpDown,
  Check,
  CheckSquare,
  FolderInput,
  Heart,
  Plus,
  Search,
  Trash2,
  Upload,
  X,
} from "lucide-vue-next";
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import { useAppStore } from "../stores/app";
import type { Series } from "../types";
import CheckboxCheck from "./ui/CheckboxCheck.vue";
import HoldToConfirmButton from "./ui/HoldToConfirmButton.vue";
import ProxiedImage from "./ui/ProxiedImage.vue";
import TapPillGlide from "./ui/TapPillGlide.vue";

const emit = defineEmits<{
  (e: "select-series", series: Series): void;
  (e: "go-browse"): void;
  (e: "go-settings"): void;
}>();

const store = useAppStore();

const mediaFilter = ref<"all" | "manga" | "novel">("all");
const activeCollection = ref<string>("All");
const searchOpen = ref(false);
const searchQuery = ref("");
const searchInputRef = ref<HTMLInputElement | null>(null);

const sortBy = ref<"recent" | "title" | "added" | "unread">("recent");
const sortMenuOpen = ref(false);
const sortWrapRef = ref<HTMLElement | null>(null);

const bulkMode = ref(false);
const selectedIds = ref<Set<string>>(new Set());
const bulkColOpen = ref(false);

const addingCollection = ref(false);
const newCollectionName = ref("");
const newColInputRef = ref<HTMLInputElement | null>(null);

const mediaOptions = computed(() => {
  const all = store.library.series.length;
  const manga = store.library.series.filter((s) => s.mediaType === "manga").length;
  const novel = store.library.series.filter((s) => s.mediaType === "novel").length;
  return [
    { value: "all", label: "All", count: all },
    { value: "manga", label: "Manga", count: manga },
    { value: "novel", label: "Light Novels", count: novel },
  ];
});

const sortLabels: Record<typeof sortBy.value, string> = {
  recent: "Recently Read",
  title: "Title",
  added: "Date Added",
  unread: "Unread Count",
};

const filteredSeries = computed(() => {
  const list = store.library.series.filter((s) => {
    if (mediaFilter.value !== "all" && s.mediaType !== mediaFilter.value) return false;
    if (activeCollection.value !== "All" && !s.collections.includes(activeCollection.value)) {
      return false;
    }
    if (searchQuery.value.trim()) {
      const q = searchQuery.value.toLowerCase();
      return (
        s.title.toLowerCase().includes(q) ||
        s.author.toLowerCase().includes(q) ||
        s.tags.some((t) => t.toLowerCase().includes(q))
      );
    }
    return true;
  });

  return [...list].sort((a, b) => {
    if (sortBy.value === "title") return a.title.localeCompare(b.title);
    if (sortBy.value === "added") return b.addedAt - a.addedAt;
    if (sortBy.value === "unread") return (b.unreadCount || 0) - (a.unreadCount || 0);
    const pa = store.getSeriesLatestProgress(a.id)?.updatedAt ?? a.updatedAt;
    const pb = store.getSeriesLatestProgress(b.id)?.updatedAt ?? b.updatedAt;
    return pb - pa;
  });
});

const continueReading = computed(() => {
  return store.progress.history
    .map((id) => store.library.series.find((s) => s.id === id))
    .filter((s): s is Series => {
      if (!s) return false;
      if (mediaFilter.value !== "all" && s.mediaType !== mediaFilter.value) return false;
      return true;
    })
    .slice(0, 8)
    .map((series) => {
      const latest = store.getSeriesLatestProgress(series.id);
      const percent = store.getSeriesProgressPercent(series.id);
      let label = "Not started";
      if (latest) {
        if (series.mediaType === "novel") {
          label = `Ch. ${latest.chapterNumber} / ${Math.round(latest.scrollPercent || percent)}%`;
        } else if (latest.totalPages > 1) {
          label = `Ch. ${latest.chapterNumber} / p.${latest.currentPage + 1} of ${latest.totalPages}`;
        } else {
          label = `Ch. ${latest.chapterNumber}`;
        }
      }
      return { series, latest, percent, label };
    });
});

function openSearch() {
  searchOpen.value = true;
  requestAnimationFrame(() => searchInputRef.value?.focus());
}

function clearSearch() {
  searchQuery.value = "";
  searchInputRef.value?.focus();
}

function closeSearchIfEmpty() {
  if (!searchQuery.value.trim()) searchOpen.value = false;
}

function handleCardClick(series: Series) {
  if (bulkMode.value) {
    const next = new Set(selectedIds.value);
    if (next.has(series.id)) next.delete(series.id);
    else next.add(series.id);
    selectedIds.value = next;
    return;
  }
  emit("select-series", series);
}

function toggleSelect(id: string) {
  const next = new Set(selectedIds.value);
  if (next.has(id)) next.delete(id);
  else next.add(id);
  selectedIds.value = next;
}

function toggleBulkMode() {
  bulkMode.value = !bulkMode.value;
  selectedIds.value = new Set();
  bulkColOpen.value = false;
}

function selectAllFiltered() {
  if (selectedIds.value.size === filteredSeries.value.length) {
    selectedIds.value = new Set();
  } else {
    selectedIds.value = new Set(filteredSeries.value.map((s) => s.id));
  }
}

async function applyBulkCollection(col: string) {
  await store.bulkMoveToCollection(Array.from(selectedIds.value), col);
  bulkColOpen.value = false;
  selectedIds.value = new Set();
  bulkMode.value = false;
}

async function applyBulkCompleted() {
  await store.bulkMarkCompleted(Array.from(selectedIds.value));
  selectedIds.value = new Set();
  bulkMode.value = false;
}

async function applyBulkRemove() {
  await store.bulkRemoveSeries(Array.from(selectedIds.value));
  selectedIds.value = new Set();
  bulkMode.value = false;
}

function startNewCollection() {
  addingCollection.value = true;
  requestAnimationFrame(() => newColInputRef.value?.focus());
}

async function submitNewCollection() {
  const ok = await store.createCollection(newCollectionName.value);
  if (ok) {
    activeCollection.value = newCollectionName.value.trim();
    newCollectionName.value = "";
    addingCollection.value = false;
  }
}

function formatBadgeLabel(series: Series): string {
  if (series.sourceId === "local") return "LOCAL";
  return series.mediaType === "novel" ? "NOVEL" : "MANGA";
}

function handleKeydown(e: KeyboardEvent) {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
    e.preventDefault();
    openSearch();
  } else if (e.key === "Escape") {
    if (sortMenuOpen.value) sortMenuOpen.value = false;
    else if (addingCollection.value) addingCollection.value = false;
    else if (bulkMode.value) toggleBulkMode();
  }
}

function handleOutsideClick(e: MouseEvent) {
  if (sortMenuOpen.value && sortWrapRef.value && !sortWrapRef.value.contains(e.target as Node)) {
    sortMenuOpen.value = false;
  }
}

onMounted(() => {
  window.addEventListener("keydown", handleKeydown);
  document.addEventListener("mousedown", handleOutsideClick);
});

onBeforeUnmount(() => {
  window.removeEventListener("keydown", handleKeydown);
  document.removeEventListener("mousedown", handleOutsideClick);
});
</script>

<template>
  <div class="relative flex-1 flex flex-col min-h-0 overflow-hidden">
    <!-- Top Control Bar -->
    <header class="shrink-0 h-14 px-6 border-b border-[var(--border-hairline)] flex items-center justify-between gap-4 bg-[var(--bg-canvas)]">
      <div class="flex items-center gap-3 min-w-0">
        <TapPillGlide
          :model-value="mediaFilter"
          :options="mediaOptions"
          @update:model-value="(v) => (mediaFilter = v as 'all' | 'manga' | 'novel')"
        />
      </div>

      <div class="flex items-center gap-2 shrink-0">
        <!-- Expanding Search -->
        <div
          class="relative flex items-center transition-[width] duration-200 ease-[cubic-bezier(0.22,1,0.36,1)]"
          :class="searchOpen || searchQuery ? 'w-64' : 'w-9'"
        >
          <button
            v-if="!searchOpen && !searchQuery"
            type="button"
            @click="openSearch"
            title="Filter library (Ctrl+K)"
            class="w-9 h-8.5 inline-flex items-center justify-center rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:border-[var(--border-strong)] btn-momentum"
          >
            <Search class="w-3.5 h-3.5" />
          </button>
          <template v-else>
            <Search class="w-3.5 h-3.5 absolute left-2.5 text-[var(--text-muted)] pointer-events-none" />
            <input
              ref="searchInputRef"
              v-model="searchQuery"
              type="text"
              placeholder="Filter library (Ctrl+K)"
              @blur="closeSearchIfEmpty"
              class="w-full h-8.5 pl-8 pr-8 rounded-lg text-xs bg-[var(--bg-surface)] border border-[var(--border-strong)] text-[var(--text-primary)] placeholder:text-[var(--text-muted)] focus:outline-none focus:border-[var(--accent-primary)] transition-colors"
            />
            <Transition name="dissolve">
              <button
                v-if="searchQuery"
                type="button"
                @mousedown.prevent="clearSearch"
                class="absolute right-2 p-0.5 rounded text-[var(--text-muted)] hover:text-[var(--text-primary)]"
                aria-label="Clear filter"
              >
                <X class="w-3.5 h-3.5" />
              </button>
            </Transition>
          </template>
        </div>

        <!-- Sort Dropdown -->
        <div ref="sortWrapRef" class="relative">
          <button
            type="button"
            @click="sortMenuOpen = !sortMenuOpen"
            class="h-8.5 px-2.5 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:border-[var(--border-strong)] btn-momentum"
          >
            <ArrowUpDown class="w-3.5 h-3.5 text-[var(--text-muted)]" />
            <span class="hidden sm:inline">{{ sortLabels[sortBy] }}</span>
          </button>

          <div
            v-if="sortMenuOpen"
            class="absolute right-0 top-full mt-1.5 w-44 p-1 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-strong)] z-40 dropdown-morph"
            :style="{ boxShadow: 'var(--shadow-popover)' }"
          >
            <button
              v-for="(label, key) in sortLabels"
              :key="key"
              type="button"
              @click="sortBy = key; sortMenuOpen = false"
              class="w-full flex items-center justify-between px-2.5 py-1.5 rounded-md text-xs font-medium transition-colors"
              :class="
                sortBy === key
                  ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)]'
                  : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60 hover:text-[var(--text-primary)]'
              "
            >
              <span>{{ label }}</span>
              <Check v-if="sortBy === key" class="w-3.5 h-3.5 text-[var(--accent-primary)]" />
            </button>
          </div>
        </div>

        <!-- Bulk Select Toggle -->
        <button
          type="button"
          @click="toggleBulkMode"
          :class="
            bulkMode
              ? 'border-[var(--accent-primary)]/50 bg-[var(--accent-primary)]/10 text-[var(--accent-primary)]'
              : 'border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:border-[var(--border-strong)]'
          "
          class="h-8.5 px-2.5 inline-flex items-center gap-1.5 rounded-lg border text-xs font-medium btn-momentum"
          title="Multi-select series"
        >
          <CheckSquare class="w-3.5 h-3.5" />
          <span class="hidden md:inline">{{ bulkMode ? 'Done' : 'Select' }}</span>
        </button>
      </div>
    </header>

    <!-- Scrollable Library Body -->
    <div class="flex-1 overflow-y-auto px-6 py-5 space-y-6 pb-24">
      <!-- Continue Reading Shelf (real progress computed from store.progress.items) -->
      <section v-if="continueReading.length > 0 && !searchQuery.trim()" class="space-y-3">
        <div class="flex items-center justify-between">
          <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">Continue Reading</h2>
          <span class="font-mono text-[11px] text-[var(--text-muted)]">
            {{ continueReading.length }} recent
          </span>
        </div>

        <div class="flex gap-3.5 overflow-x-auto pb-2 no-scrollbar">
          <button
            v-for="entry in continueReading"
            :key="entry.series.id"
            type="button"
            @click="emit('select-series', entry.series)"
            class="group flex items-center gap-3 w-[280px] shrink-0 p-2 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-hairline)] hover:border-[var(--border-strong)] text-left btn-momentum focus:outline-none"
          >
            <div class="w-12 h-[72px] rounded-md overflow-hidden shrink-0 border border-[var(--border-hairline)]">
              <ProxiedImage
                :src="entry.series.coverUrl"
                :referer="entry.series.referer"
                :alt="entry.series.title"
              />
            </div>
            <div class="flex-1 min-w-0 space-y-1.5">
              <p class="text-[12.5px] font-semibold text-[var(--text-primary)] truncate group-hover:text-[var(--accent-primary)] transition-colors">
                {{ entry.series.title }}
              </p>
              <p class="font-mono text-[11px] text-[var(--text-muted)] truncate">
                {{ entry.label }}
              </p>
              <div class="flex items-center gap-2">
                <div class="flex-1 h-1 rounded-full bg-[var(--bg-elevated)] overflow-hidden">
                  <div
                    class="h-full rounded-full transition-[width] duration-300"
                    :class="entry.series.mediaType === 'novel' ? 'bg-[var(--accent-novel)]' : 'bg-[var(--accent-primary)]'"
                    :style="{ width: `${entry.percent}%` }"
                  />
                </div>
                <span class="font-mono text-[10px] text-[var(--text-secondary)] w-7 text-right tabular-nums">
                  {{ entry.percent }}%
                </span>
              </div>
            </div>
          </button>
        </div>
      </section>

      <!-- Collections Tabs -->
      <div class="flex items-center justify-between gap-4 border-b border-[var(--border-hairline)]">
        <div class="flex items-center gap-1 overflow-x-auto no-scrollbar">
          <button
            v-for="col in ['All', ...store.library.collections]"
            :key="col"
            type="button"
            @click="activeCollection = col"
            class="relative px-3 py-2.5 text-xs font-medium whitespace-nowrap transition-colors"
            :class="
              activeCollection === col
                ? 'text-[var(--text-primary)]'
                : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
            "
          >
            {{ col }}
            <span
              v-if="activeCollection === col"
              class="absolute bottom-0 inset-x-2 h-[2px] rounded-t bg-[var(--accent-primary)]"
            />
          </button>

          <form
            v-if="addingCollection"
            @submit.prevent="submitNewCollection"
            class="flex items-center gap-1 ml-1 py-1"
          >
            <input
              ref="newColInputRef"
              v-model="newCollectionName"
              type="text"
              placeholder="Collection name"
              @keydown.esc="addingCollection = false"
              class="h-7 w-36 px-2 rounded-md text-xs bg-[var(--bg-surface)] border border-[var(--accent-primary)] text-[var(--text-primary)] focus:outline-none"
            />
            <button
              type="submit"
              class="h-7 px-2 rounded-md text-xs font-medium bg-[var(--accent-primary)] text-white btn-momentum"
            >
              Add
            </button>
            <button
              type="button"
              @click="addingCollection = false; newCollectionName = ''"
              class="h-7 w-7 inline-flex items-center justify-center rounded-md text-[var(--text-muted)] hover:text-[var(--text-primary)]"
            >
              <X class="w-3.5 h-3.5" />
            </button>
          </form>

          <button
            v-else
            type="button"
            @click="startNewCollection"
            class="ml-1 px-2.5 py-1.5 inline-flex items-center gap-1 rounded-md text-xs font-medium text-[var(--text-muted)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]/60 transition-colors"
          >
            <Plus class="w-3 h-3" />
            <span>New</span>
          </button>
        </div>

        <button
          v-if="bulkMode && filteredSeries.length > 0"
          type="button"
          @click="selectAllFiltered"
          class="text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] whitespace-nowrap pb-1"
        >
          {{ selectedIds.size === filteredSeries.length ? 'Clear all' : 'Select all' }}
        </button>
      </div>

      <!-- Empty State -->
      <div
        v-if="filteredSeries.length === 0"
        class="py-24 flex flex-col items-center justify-center text-center max-w-md mx-auto space-y-4"
      >
        <div class="w-12 h-12 rounded-xl border border-[var(--border-hairline)] bg-[var(--bg-surface)] flex items-center justify-center text-[var(--text-muted)]">
          <svg viewBox="0 0 24 24" fill="none" class="w-5 h-5" aria-hidden="true">
            <path d="M4 6.5A1.5 1.5 0 0 1 5.5 5H10a2 2 0 0 1 2 2v12a2 2 0 0 0-2-2H5.5A1.5 1.5 0 0 1 4 15.5v-9Z" stroke="currentColor" stroke-width="1.6"/>
            <path d="M20 6.5A1.5 1.5 0 0 0 18.5 5H14a2 2 0 0 0-2 2v12a2 2 0 0 1 2-2h4.5a1.5 1.5 0 0 0 1.5-1.5v-9Z" stroke="currentColor" stroke-width="1.6"/>
          </svg>
        </div>
        <div class="space-y-1">
          <h3 class="text-sm font-semibold text-[var(--text-primary)]">
            {{ searchQuery.trim() ? 'No matching series' : 'Your library is empty' }}
          </h3>
          <p class="text-xs text-[var(--text-secondary)] leading-relaxed">
            {{
              searchQuery.trim()
                ? 'Try clearing the search query or switching collections.'
                : 'Add manga or light novels from Browse, or import local CBZ and EPUB files directly.'
            }}
          </p>
        </div>
        <div class="flex items-center gap-2.5 pt-1">
          <button
            v-if="searchQuery.trim()"
            type="button"
            @click="clearSearch"
            class="h-9 px-4 rounded-lg text-xs font-medium bg-[var(--bg-elevated)] border border-[var(--border-strong)] text-[var(--text-primary)] btn-momentum"
          >
            Clear Filter
          </button>
          <template v-else>
            <button
              type="button"
              @click="emit('go-browse')"
              class="h-9 px-4 rounded-lg text-xs font-medium bg-[var(--accent-primary)] hover:bg-[var(--accent-primary-hover)] text-white btn-momentum"
            >
              Browse Sources
            </button>
            <button
              type="button"
              @click="emit('go-settings')"
              class="h-9 px-4 inline-flex items-center gap-1.5 rounded-lg text-xs font-medium bg-[var(--bg-surface)] border border-[var(--border-hairline)] hover:border-[var(--border-strong)] text-[var(--text-primary)] btn-momentum"
            >
              <Upload class="w-3.5 h-3.5 text-[var(--text-secondary)]" />
              Import Local File
            </button>
          </template>
        </div>
      </div>

      <!-- 2:3 Cover Grid -->
      <div
        v-else
        class="grid gap-x-4 gap-y-6"
        style="grid-template-columns: repeat(auto-fill, minmax(156px, 1fr));"
      >
        <div
          v-for="item in filteredSeries"
          :key="item.id"
          role="button"
          tabindex="0"
          @click="handleCardClick(item)"
          @keydown.enter="handleCardClick(item)"
          class="group text-left focus:outline-none cursor-pointer"
        >
          <div
            class="relative aspect-[2/3] rounded-lg overflow-hidden bg-[var(--bg-surface)] border transition-colors duration-150"
            :class="[
              bulkMode && selectedIds.has(item.id)
                ? 'border-[var(--accent-primary)] ring-2 ring-[var(--accent-primary)]/30'
                : 'border-[var(--border-hairline)] group-hover:border-[var(--border-strong)] tilt-card',
            ]"
          >
            <ProxiedImage
              :src="item.coverUrl"
              :referer="item.referer"
              :alt="item.title"
            />

            <!-- Subtle bottom vignette for legibility when progress bar is visible -->
            <div
              v-if="store.getSeriesProgressPercent(item.id) > 0"
              aria-hidden="true"
              class="absolute inset-x-0 bottom-0 h-10 bg-gradient-to-t from-black/70 to-transparent pointer-events-none"
            />

            <!-- Top-left unread badge OR bulk checkbox -->
            <div class="absolute top-2 left-2 flex items-center gap-1.5 z-10">
              <CheckboxCheck
                v-if="bulkMode"
                :checked="selectedIds.has(item.id)"
                :label="`Select ${item.title}`"
                @toggle="toggleSelect(item.id)"
              />
              <span
                v-else-if="item.unreadCount > 0"
                class="px-1.5 py-0.5 rounded bg-[var(--accent-primary)] text-white font-mono text-[10px] font-semibold leading-none tabular-nums shadow-sm"
              >
                {{ item.unreadCount }}
              </span>
              <span
                v-if="!bulkMode && item.favorite"
                class="inline-flex h-5 w-5 items-center justify-center rounded bg-black/65 backdrop-blur-sm"
                title="Favorite"
              >
                <Heart class="w-3 h-3 text-[var(--accent-primary)] fill-[var(--accent-primary)]" />
              </span>
            </div>

            <!-- Top-right format tag -->
            <span
              class="absolute top-2 right-2 px-1.5 py-0.5 rounded font-mono text-[9.5px] font-medium tracking-wide bg-black/70 text-white/95 backdrop-blur-sm leading-none"
            >
              {{ formatBadgeLabel(item) }}
            </span>

            <!-- Real progress hairline at cover bottom -->
            <div
              v-if="store.getSeriesProgressPercent(item.id) > 0"
              class="absolute bottom-0 inset-x-0 h-[3px] bg-black/55"
            >
              <div
                class="h-full transition-[width] duration-300"
                :class="item.mediaType === 'novel' ? 'bg-[var(--accent-novel)]' : 'bg-[var(--accent-primary)]'"
                :style="{ width: `${store.getSeriesProgressPercent(item.id)}%` }"
              />
            </div>
          </div>

          <div class="mt-2 space-y-0.5 px-0.5">
            <p class="text-[12.5px] font-medium text-[var(--text-primary)] line-clamp-2 leading-snug group-hover:text-[var(--accent-primary)] transition-colors">
              {{ item.title }}
            </p>
            <p class="text-[11px] text-[var(--text-muted)] truncate">
              {{ item.author }}
            </p>
          </div>
        </div>
      </div>
    </div>

    <!-- Floating Bulk Action Bar -->
    <Transition name="bar-up">
      <div
        v-if="bulkMode && selectedIds.size > 0"
        class="absolute bottom-5 left-1/2 -translate-x-1/2 z-30 flex items-center gap-2 px-3 py-2 rounded-xl bg-[var(--bg-elevated)] border border-[var(--border-strong)]"
        :style="{ boxShadow: 'var(--shadow-popover)' }"
      >
        <span class="font-mono text-xs font-medium text-[var(--text-primary)] px-2 tabular-nums">
          {{ selectedIds.size }} selected
        </span>

        <div class="h-4 w-px bg-[var(--border-hairline)]" />

        <div class="relative">
          <button
            type="button"
            @click="bulkColOpen = !bulkColOpen"
            class="h-8 px-2.5 inline-flex items-center gap-1.5 rounded-lg text-xs font-medium bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] hover:border-[var(--border-strong)] btn-momentum"
          >
            <FolderInput class="w-3.5 h-3.5 text-[var(--text-secondary)]" />
            Move to
          </button>
          <div
            v-if="bulkColOpen"
            class="absolute bottom-full left-0 mb-2 w-44 p-1 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-strong)] dropdown-morph-bottom"
            :style="{ boxShadow: 'var(--shadow-popover)' }"
          >
            <button
              v-for="col in store.library.collections"
              :key="col"
              type="button"
              @click="applyBulkCollection(col)"
              class="w-full text-left px-2.5 py-1.5 rounded-md text-xs text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)] hover:text-[var(--text-primary)]"
            >
              {{ col }}
            </button>
          </div>
        </div>

        <button
          type="button"
          @click="applyBulkCompleted"
          class="h-8 px-2.5 inline-flex items-center gap-1.5 rounded-lg text-xs font-medium bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] hover:border-[var(--border-strong)] btn-momentum"
        >
          <Check class="w-3.5 h-3.5 text-[var(--accent-success)]" />
          Mark Completed
        </button>

        <HoldToConfirmButton
          label="Remove"
          holding-label="Release to cancel"
          compact
          @confirm="applyBulkRemove"
        >
          <template #icon>
            <Trash2 class="w-3.5 h-3.5" />
          </template>
        </HoldToConfirmButton>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.bar-up-enter-active,
.bar-up-leave-active {
  transition: opacity 180ms ease, transform 220ms cubic-bezier(0.22, 1, 0.36, 1);
}
.bar-up-enter-from,
.bar-up-leave-to {
  opacity: 0;
  transform: translate(-50%, 14px) scale(0.97);
}
</style>
