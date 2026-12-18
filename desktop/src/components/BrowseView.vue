<script setup lang="ts">
import { ref } from "vue";
import { Check, Plus, Search, X } from "lucide-vue-next";
import { useAppStore } from "../stores/app";
import type { SourceSeries } from "../types";

const store = useAppStore();

const sources = [
  { id: "mangadex", name: "MangaDex", type: "Manga" },
  { id: "mangahook", name: "MangaHook", type: "Manga" },
  { id: "royalroad", name: "Royal Road", type: "Light Novel" },
];

const selectedSource = ref("mangadex");
const query = ref("");
const loading = ref(false);
const errorShake = ref(false);
const results = ref<SourceSeries[]>([]);

function isInLibrary(item: SourceSeries) {
  return store.library.series.some(
    (s) => s.sourceId === item.sourceId && s.externalId === item.externalId
  );
}

async function runSearch() {
  if (!query.value.trim()) {
    errorShake.value = true;
    setTimeout(() => (errorShake.value = false), 300);
    return;
  }
  loading.value = true;
  results.value = [];
  try {
    results.value = await store.searchSource(selectedSource.value, query.value.trim());
    if (results.value.length === 0) {
      store.showToast("No results found", "info");
    }
  } catch (e) {
    store.showToast(`Search failed: ${String(e)}`, "error");
    errorShake.value = true;
    setTimeout(() => (errorShake.value = false), 300);
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div class="flex-1 overflow-y-auto px-6 py-5 space-y-6">
    <header class="flex flex-wrap items-center justify-between gap-4">
      <div class="flex items-center gap-1 p-1 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-hairline)]">
        <button
          v-for="src in sources"
          :key="src.id"
          @click="selectedSource = src.id"
          :class="selectedSource === src.id ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          class="px-3 py-1.5 rounded-md text-xs font-medium btn-momentum"
        >
          {{ src.name }} <span class="text-[10px] text-[var(--text-muted)] ml-1">{{ src.type }}</span>
        </button>
      </div>

      <form @submit.prevent="runSearch" :class="{ 'error-shake': errorShake }" class="flex items-center gap-2 w-full sm:w-96">
        <div class="relative flex-1">
          <Search class="w-4 h-4 absolute left-3 top-1/2 -translate-y-1/2 text-[var(--text-muted)]" />
          <input
            v-model="query"
            type="text"
            placeholder="Search manga or light novels..."
            class="w-full pl-9 pr-8 py-2 text-sm rounded-lg bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] placeholder:text-[var(--text-muted)] focus:outline-none focus:border-[var(--accent-primary)]"
          />
          <button
            v-if="query"
            type="button"
            @click="query = ''"
            class="absolute right-2.5 top-1/2 -translate-y-1/2 text-[var(--text-muted)] hover:text-[var(--text-primary)]"
          >
            <X class="w-3.5 h-3.5" />
          </button>
        </div>
        <button
          type="submit"
          class="px-4 py-2 rounded-lg text-xs font-medium bg-[var(--accent-primary)] text-white btn-momentum"
        >
          Search
        </button>
      </form>
    </header>

    <div v-if="loading" class="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-5 lg:grid-cols-6 gap-4">
      <div v-for="n in 12" :key="n" class="space-y-2">
        <div class="aspect-[2/3] rounded-lg skeleton-shimmer"></div>
        <div class="h-3 w-3/4 rounded skeleton-shimmer"></div>
      </div>
    </div>

    <div v-else-if="results.length > 0" class="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-5 lg:grid-cols-6 gap-4">
      <div v-for="item in results" :key="item.externalId" class="group space-y-2 tilt-card">
        <div class="relative aspect-[2/3] rounded-lg overflow-hidden bg-[var(--bg-surface)] border border-[var(--border-hairline)]">
          <img
            v-if="item.coverUrl"
            :src="item.coverUrl"
            :alt="item.title"
            class="w-full h-full object-cover"
            loading="lazy"
          />
          <button
            @click="store.addSeriesToLibrary(item)"
            :class="isInLibrary(item) ? 'bg-emerald-600 text-white' : 'bg-black/75 text-white hover:bg-[var(--accent-primary)]'"
            class="absolute bottom-2 right-2 p-2 rounded-lg btn-momentum"
            :title="isInLibrary(item) ? 'In Library' : 'Add to Library'"
          >
            <Check v-if="isInLibrary(item)" class="w-4 h-4" />
            <Plus v-else class="w-4 h-4" />
          </button>
        </div>
        <p class="text-xs font-medium text-[var(--text-primary)] line-clamp-2">{{ item.title }}</p>
        <p class="text-[11px] text-[var(--text-muted)] truncate">{{ item.author }}</p>
      </div>
    </div>

    <div v-else class="py-20 text-center text-sm text-[var(--text-muted)]">
      Select a source and search to discover manga or light novels.
    </div>
  </div>
</template>
