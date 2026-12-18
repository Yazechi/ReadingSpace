<script setup lang="ts">
import { computed, ref } from "vue";
import { Heart, Search, X } from "lucide-vue-next";
import { useAppStore } from "../stores/app";
import type { Series } from "../types";

const emit = defineEmits<{
  (e: "select-series", series: Series): void;
  (e: "go-browse"): void;
}>();

const store = useAppStore();
const mediaFilter = ref<"all" | "manga" | "novel">("all");
const activeCollection = ref<string>("All");
const searchQuery = ref("");

const filteredSeries = computed(() => {
  return store.library.series.filter((s) => {
    if (mediaFilter.value !== "all" && s.mediaType !== mediaFilter.value) return false;
    if (activeCollection.value !== "All" && !s.collections.includes(activeCollection.value)) return false;
    if (searchQuery.value.trim()) {
      const q = searchQuery.value.toLowerCase();
      return s.title.toLowerCase().includes(q) || s.author.toLowerCase().includes(q);
    }
    return true;
  });
});

const continueReading = computed(() => {
  return store.progress.history
    .map((id) => store.library.series.find((s) => s.id === id))
    .filter((s): s is Series => Boolean(s))
    .slice(0, 6);
});
</script>

<template>
  <div class="flex-1 overflow-y-auto px-6 py-5 space-y-6">
    <header class="flex flex-wrap items-center justify-between gap-4">
      <div class="flex items-center gap-1 p-1 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-hairline)]">
        <button
          v-for="tab in (['all', 'manga', 'novel'] as const)"
          :key="tab"
          @click="mediaFilter = tab"
          :class="mediaFilter === tab ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)] shadow-sm' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          class="px-3 py-1.5 rounded-md text-xs font-medium capitalize transition-all duration-150 btn-momentum"
        >
          {{ tab === 'novel' ? 'Light Novels' : tab }}
        </button>
      </div>

      <div class="relative w-64">
        <Search class="w-4 h-4 absolute left-3 top-1/2 -translate-y-1/2 text-[var(--text-muted)]" />
        <input
          v-model="searchQuery"
          type="text"
          placeholder="Filter library..."
          class="w-full pl-9 pr-8 py-1.5 text-sm rounded-lg bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] placeholder:text-[var(--text-muted)] focus:outline-none focus:border-[var(--accent-primary)] transition-colors"
        />
        <button
          v-if="searchQuery"
          @click="searchQuery = ''"
          class="absolute right-2.5 top-1/2 -translate-y-1/2 text-[var(--text-muted)] hover:text-[var(--text-primary)]"
        >
          <X class="w-3.5 h-3.5" />
        </button>
      </div>
    </header>

    <section v-if="continueReading.length > 0" class="space-y-3">
      <h2 class="text-sm font-semibold text-[var(--text-secondary)]">Continue Reading</h2>
      <div class="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-6 gap-4">
        <button
          v-for="item in continueReading"
          :key="item.id"
          @click="emit('select-series', item)"
          class="group text-left tilt-card btn-momentum focus:outline-none"
        >
          <div class="relative aspect-[2/3] rounded-lg overflow-hidden bg-[var(--bg-surface)] border border-[var(--border-hairline)]">
            <img
              v-if="item.coverUrl"
              :src="item.coverUrl"
              :alt="item.title"
              class="w-full h-full object-cover"
              loading="lazy"
            />
            <div class="absolute bottom-0 inset-x-0 h-1 bg-black/40">
              <div class="h-full bg-[var(--accent-primary)] w-1/2"></div>
            </div>
          </div>
          <p class="mt-1.5 text-xs font-medium text-[var(--text-primary)] truncate">{{ item.title }}</p>
        </button>
      </div>
    </section>

    <div class="flex items-center gap-2 overflow-x-auto pb-1 border-b border-[var(--border-hairline)]">
      <button
        v-for="col in ['All', ...store.library.collections]"
        :key="col"
        @click="activeCollection = col"
        :class="activeCollection === col ? 'text-[var(--text-primary)] border-b-2 border-[var(--accent-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
        class="px-3 py-2 text-xs font-medium whitespace-nowrap transition-colors"
      >
        {{ col }}
      </button>
    </div>

    <div v-if="filteredSeries.length === 0" class="py-20 text-center space-y-3">
      <p class="text-sm text-[var(--text-secondary)]">Your library is empty for this filter.</p>
      <button
        @click="emit('go-browse')"
        class="px-4 py-2 rounded-lg text-xs font-medium bg-[var(--accent-primary)] text-white btn-momentum"
      >
        Browse Sources
      </button>
    </div>

    <div v-else class="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-5 lg:grid-cols-6 gap-4">
      <button
        v-for="item in filteredSeries"
        :key="item.id"
        @click="emit('select-series', item)"
        class="group text-left tilt-card btn-momentum focus:outline-none"
      >
        <div class="relative aspect-[2/3] rounded-lg overflow-hidden bg-[var(--bg-surface)] border border-[var(--border-hairline)]">
          <img
            v-if="item.coverUrl"
            :src="item.coverUrl"
            :alt="item.title"
            class="w-full h-full object-cover"
            loading="lazy"
          />
          <div
            v-else
            class="w-full h-full flex items-center justify-center p-3 text-center text-xs text-[var(--text-muted)]"
          >
            {{ item.title }}
          </div>
          <span
            class="absolute top-2 right-2 px-1.5 py-0.5 rounded text-[10px] font-mono uppercase bg-black/70 text-white"
          >
            {{ item.mediaType }}
          </span>
          <Heart
            v-if="item.favorite"
            class="w-3.5 h-3.5 absolute top-2 left-2 text-[var(--accent-primary)] fill-[var(--accent-primary)]"
          />
        </div>
        <p class="mt-2 text-xs font-medium text-[var(--text-primary)] line-clamp-2">{{ item.title }}</p>
        <p class="text-[11px] text-[var(--text-muted)] truncate">{{ item.author }}</p>
      </button>
    </div>
  </div>
</template>
