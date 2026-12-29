<script setup lang="ts">
import {
  ArrowUpDown,
  Check,
  CheckSquare,
  Compass,
  FolderInput,
  Play,
  Plus,
  Search,
  Trash2,
  Upload,
  X,
} from "lucide-vue-next";
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import { useCoverTilt, useMagnetic } from "../composables/useMotion";
import { useAppStore } from "../stores/app";
import type { Series } from "../types";
import CheckboxCheck from "./ui/CheckboxCheck.vue";
import CollectionStackCard from "./ui/CollectionStackCard.vue";
import HoldToConfirmButton from "./ui/HoldToConfirmButton.vue";
import LiquidHeartButton from "./ui/LiquidHeartButton.vue";
import OriginMenu from "./ui/OriginMenu.vue";
import ProxiedImage from "./ui/ProxiedImage.vue";
import TapPillGlide from "./ui/TapPillGlide.vue";
import ToggleSquash from "./ui/ToggleSquash.vue";

const emit = defineEmits<{
  (e: "select-series", series: Series): void;
  (e: "go-browse"): void;
  (e: "go-settings"): void;
}>();

const store = useAppStore();
const tilt = useCoverTilt(5.5);
const magnetic = useMagnetic(4);

const mediaFilter = ref<"all" | "manga" | "novel">("all");
const unreadOnly = ref(false);
const activeCollection = ref<string>("All");
const searchOpen = ref(false);
const searchQuery = ref("");
const searchInputRef = ref<HTMLInputElement | null>(null);

const sortBy = ref<"recent" | "title" | "added" | "unread">("recent");
const sortMenuOpen = ref(false);

const bulkMode = ref(false);
const selectedIds = ref<Set<string>>(new Set());
const bulkColOpen = ref(false);

const addingCollection = ref(false);
const newCollectionName = ref("");
const collectionShake = ref(false);
const newColInputRef = ref<HTMLInputElement | null>(null);

const mediaOptions = computed(() => {
  const all = store.library.series.length;
  const manga = store.library.series.filter((s) => s.mediaType === "manga").length;
  const novel = store.library.series.filter((s) => s.mediaType === "novel").length;
  return [
    { value: "all", label: "All", count: all },
    { value: "manga", label: "Manga", count: manga },
    { value: "novel", label: "Novels", count: novel },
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
    if (unreadOnly.value && (s.unreadCount || 0) === 0) return false;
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
          label = `Ch. ${latest.chapterNumber} / p. ${latest.currentPage + 1} of ${latest.totalPages}`;
        } else {
          label = `Ch. ${latest.chapterNumber}`;
        }
      }
      return { series, latest, percent, label };
    });
});

const collectionStacks = computed(() => {
  return store.library.collections.map((name) => ({
    name,
    items: store.library.series.filter((s) => s.collections.includes(name)),
  }));
});

function formatMetaLine(series: Series): string {
  const kind = series.sourceId === "local" ? "Local" : series.mediaType === "novel" ? "Novel" : "Manga";
  return `${series.author} / ${kind}`;
}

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
  const trimmed = newCollectionName.value.trim();
  if (!trimmed) {
    collectionShake.value = true;
    setTimeout(() => (collectionShake.value = false), 320);
    return;
  }
  const ok = await store.createCollection(trimmed);
  if (ok) {
    activeCollection.value = trimmed;
    newCollectionName.value = "";
    addingCollection.value = false;
  }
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

onMounted(() => window.addEventListener("keydown", handleKeydown));
onBeforeUnmount(() => window.removeEventListener("keydown", handleKeydown));
</script>

<template>
  <div class="relative flex-1 flex flex-col min-h-0 overflow-hidden bg-[var(--bg-canvas)]">
    <!-- Editorial Header -->
    <header class="shrink-0 pt-6 pb-4 px-7 flex items-end justify-between gap-4">
      <div class="flex items-baseline gap-3 min-w-0">
        <h1 class="text-[22px] font-semibold tracking-[-0.025em] leading-[1.2] text-[var(--text-primary)]">
          Library
        </h1>
        <span
          :key="filteredSeries.length"
          class="number-pop font-mono text-[11.5px] text-[var(--text-muted)]"
        >
          {{ filteredSeries.length }} {{ filteredSeries.length === 1 ? 'title' : 'titles' }}
        </span>
      </div>

      <div class="flex items-center gap-2 shrink-0">
        <!-- Search Expand -->
        <div
          class="relative flex items-center transition-[width] duration-220 ease-[cubic-bezier(0.22,1,0.36,1)]"
          :class="searchOpen || searchQuery ? 'w-60' : 'w-9'"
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
              placeholder="Filter titles or authors..."
              @blur="closeSearchIfEmpty"
              class="w-full h-8.5 pl-8 pr-8 rounded-lg text-xs bg-[var(--bg-surface)] border border-[var(--border-strong)] text-[var(--text-primary)] placeholder:text-[var(--text-muted)] focus:outline-none focus:border-[var(--accent-primary)] transition-colors"
            />
            <Transition name="dissolve">
              <button
                v-if="searchQuery"
                type="button"
                @mousedown.prevent="clearSearch"
                class="absolute right-2 p-0.5 text-[var(--text-muted)] hover:text-[var(--text-primary)]"
                aria-label="Clear filter"
              >
                <X class="w-3.5 h-3.5" />
              </button>
            </Transition>
          </template>
        </div>

        <!-- Origin-Aware Sort Menu -->
        <OriginMenu :open="sortMenuOpen" origin="top-right" width-class="w-44" @close="sortMenuOpen = false">
          <template #trigger>
            <button
              type="button"
              @click="sortMenuOpen = !sortMenuOpen"
              class="h-8.5 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:border-[var(--border-strong)] btn-momentum"
            >
              <ArrowUpDown class="w-3.5 h-3.5 text-[var(--text-muted)]" />
              <span class="hidden sm:inline">{{ sortLabels[sortBy] }}</span>
            </button>
          </template>

          <div class="p-1.5 space-y-0.5">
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
        </OriginMenu>

        <!-- Select Mode -->
        <button
          type="button"
          @click="toggleBulkMode"
          :class="
            bulkMode
              ? 'border-[var(--accent-primary)]/50 bg-[var(--accent-primary)]/12 text-[var(--accent-primary)]'
              : 'border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:border-[var(--border-strong)]'
          "
          class="h-8.5 px-3 inline-flex items-center gap-1.5 rounded-lg border text-xs font-medium btn-momentum"
        >
          <CheckSquare class="w-3.5 h-3.5" />
          <span class="hidden md:inline">{{ bulkMode ? 'Done' : 'Select' }}</span>
        </button>
      </div>
    </header>

    <!-- Filter Rail -->
    <div class="shrink-0 px-7 pb-4 border-b border-[var(--border-hairline)] flex flex-wrap items-center justify-between gap-3">
      <TapPillGlide
        :model-value="mediaFilter"
        :options="mediaOptions"
        @update:model-value="(v) => (mediaFilter = v as 'all' | 'manga' | 'novel')"
      />

      <div class="flex items-center gap-3">
        <label class="flex items-center gap-2 text-xs text-[var(--text-secondary)] cursor-pointer select-none">
          <span>Unread only</span>
          <ToggleSquash v-model="unreadOnly" />
        </label>
      </div>
    </div>

    <!-- Scrollable Studio Body -->
    <div class="flex-1 overflow-y-auto px-7 py-6 space-y-8 pb-28">
      <!-- Asymmetric Continue Reading Stage -->
      <section v-if="continueReading.length > 0 && !searchQuery.trim()" class="space-y-4">
        <div class="flex items-baseline justify-between">
          <h2 class="text-[13.5px] font-semibold tracking-[-0.01em] text-[var(--text-primary)]">
            Continue Reading
          </h2>
          <span class="font-mono text-[11px] text-[var(--text-muted)]">
            {{ continueReading.length }} recent
          </span>
        </div>

        <div class="flex flex-col lg:flex-row gap-5 items-stretch">
          <!-- Featured #1 Spotlight -->
          <div
            class="group flex items-center gap-4 p-4 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-hairline)] lg:w-[400px] shrink-0"
          >
            <button
              type="button"
              class="book-cover w-[72px] aspect-[2/3] shrink-0 focus:outline-none"
              @mousemove="tilt.onMouseMove"
              @mouseleave="tilt.onMouseLeave"
              @click="emit('select-series', continueReading[0].series)"
            >
              <ProxiedImage
                :src="continueReading[0].series.coverUrl"
                :referer="continueReading[0].series.referer"
                :alt="continueReading[0].series.title"
              />
              <span class="book-cover-glare" />
            </button>

            <div class="flex-1 min-w-0 space-y-2.5">
              <div>
                <p class="text-[14.5px] font-semibold leading-snug text-[var(--text-primary)] line-clamp-2">
                  {{ continueReading[0].series.title }}
                </p>
                <p class="mt-0.5 font-mono text-[11px] text-[var(--text-muted)] truncate">
                  {{ continueReading[0].label }}
                </p>
              </div>

              <div class="flex items-center gap-2.5">
                <div class="flex-1 h-[3px] rounded-full bg-[var(--bg-elevated)] overflow-hidden">
                  <div
                    class="h-full rounded-full transition-[width] duration-300"
                    :class="continueReading[0].series.mediaType === 'novel' ? 'bg-[var(--accent-novel)]' : 'bg-[var(--accent-primary)]'"
                    :style="{ width: `${continueReading[0].percent}%` }"
                  />
                </div>
                <span class="font-mono text-[10.5px] text-[var(--text-secondary)]">
                  {{ continueReading[0].percent }}%
                </span>
              </div>

              <button
                type="button"
                @mousemove="magnetic.onMouseMove"
                @mouseleave="magnetic.onMouseLeave"
                @click="emit('select-series', continueReading[0].series)"
                class="magnetic-cta inline-flex items-center gap-1.5 h-8 px-3.5 rounded-lg text-xs font-semibold bg-[var(--cta-bg)] text-[var(--cta-fg)] hover:bg-[var(--cta-hover)]"
              >
                <Play class="w-3 h-3 fill-current" />
                <span>Resume</span>
              </button>
            </div>
          </div>

          <!-- Items #2-#8 Frameless Cover Shelf -->
          <div v-if="continueReading.length > 1" class="flex-1 flex gap-4 overflow-x-auto pb-1 no-scrollbar items-start">
            <button
              v-for="entry in continueReading.slice(1)"
              :key="entry.series.id"
              type="button"
              @click="emit('select-series', entry.series)"
              class="group w-[92px] shrink-0 text-left focus:outline-none"
            >
              <div
                class="book-cover w-full aspect-[2/3]"
                @mousemove="tilt.onMouseMove"
                @mouseleave="tilt.onMouseLeave"
              >
                <ProxiedImage
                  :src="entry.series.coverUrl"
                  :referer="entry.series.referer"
                  :alt="entry.series.title"
                />
                <div class="absolute bottom-0 inset-x-0 h-[2.5px] bg-black/45">
                  <div
                    class="h-full"
                    :class="entry.series.mediaType === 'novel' ? 'bg-[var(--accent-novel)]' : 'bg-[var(--accent-primary)]'"
                    :style="{ width: `${entry.percent}%` }"
                  />
                </div>
                <span class="book-cover-glare" />
              </div>
              <p class="mt-2 text-[11.5px] font-medium text-[var(--text-primary)] truncate group-hover:text-[var(--accent-primary)] transition-colors">
                {{ entry.series.title }}
              </p>
              <p class="font-mono text-[10px] text-[var(--text-muted)] truncate">
                {{ entry.latest ? `Ch. ${entry.latest.chapterNumber}` : 'Ready' }}
              </p>
            </button>
          </div>
        </div>
      </section>

      <!-- Collections (Fanned Card Stack Hover) -->
      <section v-if="store.library.series.length > 0" class="space-y-3">
        <div class="flex items-center justify-between gap-4">
          <div class="flex items-center gap-4 overflow-x-auto no-scrollbar">
            <button
              type="button"
              @click="activeCollection = 'All'"
              class="text-[12.5px] font-medium pb-1 border-b-2 transition-colors whitespace-nowrap"
              :class="
                activeCollection === 'All'
                  ? 'text-[var(--text-primary)] border-[var(--accent-primary)]'
                  : 'text-[var(--text-muted)] border-transparent hover:text-[var(--text-primary)]'
              "
            >
              All Shelves
            </button>
            <button
              v-for="col in store.library.collections"
              :key="col"
              type="button"
              @click="activeCollection = col"
              class="text-[12.5px] font-medium pb-1 border-b-2 transition-colors whitespace-nowrap"
              :class="
                activeCollection === col
                  ? 'text-[var(--text-primary)] border-[var(--accent-primary)]'
                  : 'text-[var(--text-muted)] border-transparent hover:text-[var(--text-primary)]'
              "
            >
              {{ col }}
            </button>
          </div>

          <form
            v-if="addingCollection"
            :class="{ 'error-shake': collectionShake }"
            @submit.prevent="submitNewCollection"
            class="flex items-center gap-1.5 shrink-0"
          >
            <input
              ref="newColInputRef"
              v-model="newCollectionName"
              type="text"
              placeholder="Shelf name"
              class="w-36 h-7 px-2.5 rounded-md text-xs bg-[var(--bg-surface)] border border-[var(--border-strong)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
            />
            <button type="submit" class="h-7 px-2.5 rounded-md bg-[var(--cta-bg)] text-[var(--cta-fg)] text-xs font-medium">
              Add
            </button>
            <button type="button" @click="addingCollection = false" class="p-1 text-[var(--text-muted)] hover:text-[var(--text-primary)]">
              <X class="w-3.5 h-3.5" />
            </button>
          </form>
          <button
            v-else
            type="button"
            @click="startNewCollection"
            class="inline-flex items-center gap-1 text-xs font-medium text-[var(--text-muted)] hover:text-[var(--text-primary)] shrink-0 btn-momentum"
          >
            <Plus class="w-3.5 h-3.5" />
            <span>New Shelf</span>
          </button>
        </div>

        <div v-if="activeCollection === 'All' && !searchQuery.trim()" class="flex gap-3 overflow-x-auto pb-1 no-scrollbar">
          <CollectionStackCard
            v-for="stack in collectionStacks"
            :key="stack.name"
            :name="stack.name"
            :items="stack.items"
            :active="activeCollection === stack.name"
            @select="activeCollection = stack.name"
          />
        </div>
      </section>

      <!-- Empty State -->
      <div
        v-if="filteredSeries.length === 0"
        class="py-24 flex flex-col items-center justify-center text-center space-y-4"
      >
        <div class="w-12 h-12 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-hairline)] flex items-center justify-center text-[var(--text-muted)]">
          <Compass class="w-5 h-5" />
        </div>
        <div class="space-y-1 max-w-sm">
          <p class="text-[15px] font-semibold text-[var(--text-primary)]">
            {{ store.library.series.length === 0 ? 'Your shelf is empty' : 'No matching titles' }}
          </p>
          <p class="text-xs text-[var(--text-muted)]">
            {{
              store.library.series.length === 0
                ? 'Browse online manga and light novel catalogs or import your own CBZ and EPUB files.'
                : 'Try adjusting your search query, shelf, or unread filter.'
            }}
          </p>
        </div>
        <div class="flex items-center gap-2.5 pt-1">
          <button
            type="button"
            @mousemove="magnetic.onMouseMove"
            @mouseleave="magnetic.onMouseLeave"
            @click="emit('go-browse')"
            class="magnetic-cta h-9 px-4 rounded-lg text-xs font-semibold bg-[var(--cta-bg)] text-[var(--cta-fg)] hover:bg-[var(--cta-hover)]"
          >
            Browse Sources
          </button>
          <button
            type="button"
            @click="emit('go-settings')"
            class="h-9 px-4 inline-flex items-center gap-1.5 rounded-lg text-xs font-medium bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] hover:border-[var(--border-strong)] btn-momentum"
          >
            <Upload class="w-3.5 h-3.5" />
            <span>Import Local File</span>
          </button>
        </div>
      </div>

      <!-- Dense Physical 2:3 Cover Grid -->
      <div
        v-else
        class="grid gap-x-5 gap-y-7"
        style="grid-template-columns: repeat(auto-fill, minmax(158px, 1fr))"
      >
        <div
          v-for="(item, idx) in filteredSeries"
          :key="item.id"
          class="group stagger-reveal text-left focus:outline-none cursor-pointer"
          :style="{ animationDelay: `${Math.min(idx * 16, 180)}ms` }"
          @click="handleCardClick(item)"
        >
          <div
            class="book-cover w-full aspect-[2/3]"
            :class="
              bulkMode && selectedIds.has(item.id)
                ? 'ring-2 ring-[var(--accent-primary)] ring-offset-2 ring-offset-[var(--bg-canvas)]'
                : ''
            "
            @mousemove="!bulkMode && tilt.onMouseMove($event)"
            @mouseleave="tilt.onMouseLeave"
          >
            <ProxiedImage
              :src="item.coverUrl"
              :referer="item.referer"
              :alt="item.title"
              img-class="transition-transform duration-300 group-hover:scale-[1.03]"
            />

            <!-- Unread Badge (ONLY visible if unread > 0) -->
            <span
              v-if="item.unreadCount > 0 && !bulkMode"
              :key="item.unreadCount"
              class="number-pop absolute top-2 left-2 z-10 px-1.5 py-0.5 rounded-[4px] font-mono text-[10.5px] font-semibold bg-[var(--accent-primary)] text-white shadow"
            >
              {{ item.unreadCount }}
            </span>

            <!-- Hover Favorite Action -->
            <div
              v-if="!bulkMode"
              class="absolute top-1.5 right-1.5 z-10 transition-opacity duration-150"
              :class="item.favorite ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'"
              @click.stop
            >
              <LiquidHeartButton
                :active="item.favorite"
                size="sm"
                @toggle="store.toggleFavorite(item.id)"
              />
            </div>

            <!-- Bulk Checkbox -->
            <div
              v-if="bulkMode"
              class="absolute top-2 left-2 z-20"
              @click.stop="toggleSelect(item.id)"
            >
              <CheckboxCheck :checked="selectedIds.has(item.id)" />
            </div>

            <!-- Flush 2px Reading Progress Hairline -->
            <div
              v-if="store.getSeriesProgressPercent(item.id) > 0"
              class="absolute bottom-0 inset-x-0 h-[2.5px] bg-black/45 z-10"
            >
              <div
                class="h-full"
                :class="item.mediaType === 'novel' ? 'bg-[var(--accent-novel)]' : 'bg-[var(--accent-primary)]'"
                :style="{ width: `${store.getSeriesProgressPercent(item.id)}%` }"
              />
            </div>

            <span class="book-cover-glare" />
          </div>

          <div class="mt-2.5 space-y-0.5 px-0.5">
            <p class="text-[13px] font-medium leading-[1.35] text-[var(--text-primary)] line-clamp-2 group-hover:text-[var(--accent-primary)] transition-colors">
              {{ item.title }}
            </p>
            <p class="text-[11px] text-[var(--text-muted)] truncate">
              {{ formatMetaLine(item) }}
            </p>
          </div>
        </div>
      </div>
    </div>

    <!-- Bulk Action Bar -->
    <Transition name="view-swap">
      <div
        v-if="bulkMode && selectedIds.size > 0"
        class="fixed bottom-5 left-1/2 -translate-x-1/2 z-40 flex items-center gap-2 px-3 py-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-strong)]"
        :style="{ boxShadow: 'var(--shadow-popover)' }"
      >
        <span :key="selectedIds.size" class="number-pop font-mono text-xs text-[var(--text-primary)] px-2">
          {{ selectedIds.size }} selected
        </span>
        <button
          type="button"
          @click="selectAllFiltered"
          class="h-7.5 px-2.5 rounded-md text-xs text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)] hover:text-[var(--text-primary)]"
        >
          {{ selectedIds.size === filteredSeries.length ? 'Clear' : 'All' }}
        </button>

        <OriginMenu :open="bulkColOpen" origin="bottom-left" width-class="w-44" @close="bulkColOpen = false">
          <template #trigger>
            <button
              type="button"
              @click="bulkColOpen = !bulkColOpen"
              class="h-7.5 px-2.5 inline-flex items-center gap-1.5 rounded-md text-xs bg-[var(--bg-elevated)] text-[var(--text-primary)]"
            >
              <FolderInput class="w-3.5 h-3.5" />
              <span>Move</span>
            </button>
          </template>
          <div class="p-1.5 space-y-0.5">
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
        </OriginMenu>

        <button
          type="button"
          @click="applyBulkCompleted"
          class="h-7.5 px-2.5 inline-flex items-center gap-1.5 rounded-md text-xs bg-[var(--bg-elevated)] text-[var(--text-primary)]"
        >
          <Check class="w-3.5 h-3.5" />
          <span>Complete</span>
        </button>

        <HoldToConfirmButton
          label="Hold to Remove"
          confirming-label="Removing..."
          size="sm"
          @confirm="applyBulkRemove"
        >
          <template #icon><Trash2 class="w-3.5 h-3.5" /></template>
        </HoldToConfirmButton>
      </div>
    </Transition>
  </div>
</template>
