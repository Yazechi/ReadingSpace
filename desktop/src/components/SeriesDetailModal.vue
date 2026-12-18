<script setup lang="ts">
import { onMounted, ref } from "vue";
import { Heart, Trash2, X } from "lucide-vue-next";
import { useAppStore } from "../stores/app";
import type { Series, SourceChapter } from "../types";

const props = defineProps<{
  series: Series;
}>();

const emit = defineEmits<{
  (e: "close"): void;
  (e: "open-chapter", series: Series, chapter: SourceChapter, allChapters: SourceChapter[]): void;
}>();

const store = useAppStore();
const chapters = ref<SourceChapter[]>([]);
const loading = ref(true);

onMounted(async () => {
  try {
    chapters.value = await store.getSourceChapters(props.series.sourceId, props.series.externalId);
  } catch (e) {
    store.showToast(`Failed to load chapters: ${String(e)}`, "error");
  } finally {
    loading.value = false;
  }
});

function isCompleted(chapterId: string) {
  return store.progress.items[`${props.series.id}:${chapterId}`]?.completed ?? false;
}
</script>

<template>
  <div class="fixed inset-0 z-40 flex items-center justify-center bg-black/70 backdrop-blur-sm p-4" @click.self="emit('close')">
    <div class="w-full max-w-3xl max-h-[85vh] flex flex-col rounded-xl bg-[var(--bg-surface)] border border-[var(--border-hairline)] overflow-hidden clip-reveal">
      <div class="flex items-start gap-5 p-6 border-b border-[var(--border-hairline)]">
        <img
          v-if="series.coverUrl"
          :src="series.coverUrl"
          :alt="series.title"
          class="w-28 aspect-[2/3] object-cover rounded-lg border border-[var(--border-hairline)] shrink-0"
        />
        <div class="flex-1 min-w-0 space-y-2">
          <div class="flex items-start justify-between gap-3">
            <h2 class="text-lg font-semibold text-[var(--text-primary)] leading-tight">{{ series.title }}</h2>
            <button @click="emit('close')" class="p-1.5 rounded-lg text-[var(--text-muted)] hover:bg-[var(--bg-elevated)] btn-momentum">
              <X class="w-4 h-4" />
            </button>
          </div>
          <p class="text-xs text-[var(--text-secondary)]">
            {{ series.author }} / {{ series.sourceId }} / {{ series.status }}
          </p>
          <p class="text-xs text-[var(--text-muted)] line-clamp-3">{{ series.synopsis }}</p>

          <div class="flex items-center gap-2 pt-2">
            <button
              v-if="chapters.length > 0"
              @click="emit('open-chapter', series, chapters[chapters.length - 1], chapters)"
              class="px-4 py-1.5 rounded-lg text-xs font-medium bg-[var(--accent-primary)] text-white btn-momentum"
            >
              Start Reading
            </button>
            <button
              @click="store.toggleFavorite(series.id)"
              :class="series.favorite ? 'text-[var(--accent-primary)] border-[var(--accent-primary)]' : 'text-[var(--text-secondary)] border-[var(--border-hairline)]'"
              class="p-1.5 rounded-lg border btn-momentum"
              title="Favorite"
            >
              <Heart class="w-4 h-4" :class="series.favorite ? 'fill-[var(--accent-primary)]' : ''" />
            </button>
            <button
              @click="store.removeSeries(series.id); emit('close')"
              class="p-1.5 rounded-lg border border-[var(--border-hairline)] text-[var(--text-muted)] hover:text-[var(--accent-primary)] btn-momentum"
              title="Remove from Library"
            >
              <Trash2 class="w-4 h-4" />
            </button>
          </div>
        </div>
      </div>

      <div class="flex-1 overflow-y-auto divide-y divide-[var(--border-hairline)]">
        <div v-if="loading" class="p-6 space-y-3">
          <div v-for="n in 6" :key="n" class="h-10 rounded skeleton-shimmer"></div>
        </div>

        <button
          v-else
          v-for="ch in chapters"
          :key="ch.id"
          @click="emit('open-chapter', series, ch, chapters)"
          class="w-full flex items-center justify-between px-6 py-3 text-left hover:bg-[var(--bg-elevated)]/60 transition-colors"
        >
          <div class="min-w-0 pr-4">
            <p :class="isCompleted(ch.id) ? 'text-[var(--text-muted)]' : 'text-[var(--text-primary)]'" class="text-sm font-medium truncate">
              Ch. {{ ch.number }} {{ ch.title ? `/ ${ch.title}` : '' }}
            </p>
            <p class="text-[11px] text-[var(--text-muted)]">{{ ch.scanlator }}</p>
          </div>
          <span class="text-[11px] font-mono text-[var(--text-muted)] shrink-0">
            {{ isCompleted(ch.id) ? 'Read' : 'Unread' }}
          </span>
        </button>
      </div>
    </div>
  </div>
</template>
