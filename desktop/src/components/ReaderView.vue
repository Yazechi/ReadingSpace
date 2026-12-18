<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from "vue";
import { ArrowLeft, ChevronLeft, ChevronRight, Settings2 } from "lucide-vue-next";
import { useAppStore } from "../stores/app";
import type { ChapterContent, MangaReaderMode, Series, SourceChapter } from "../types";

const props = defineProps<{
  series: Series;
  chapter: SourceChapter;
  allChapters: SourceChapter[];
}>();

const emit = defineEmits<{
  (e: "close"): void;
  (e: "change-chapter", chapter: SourceChapter): void;
}>();

const store = useAppStore();
const content = ref<ChapterContent | null>(null);
const loading = ref(true);
const currentPage = ref(0);
const showHud = ref(true);
const showSettings = ref(false);

const mangaMode = ref<MangaReaderMode>(store.settings.defaultMangaMode);
const novelFontSize = ref(18);
const novelLineHeight = ref(1.75);
const novelTheme = ref<"daylight" | "warm-paper" | "dusk-slate" | "oled-ink">("warm-paper");

const novelThemeClasses = computed(() => {
  switch (novelTheme.value) {
    case "daylight":
      return "bg-white text-zinc-900";
    case "warm-paper":
      return "bg-[#F4EFE6] text-[#2C2620]";
    case "dusk-slate":
      return "bg-[#1E2128] text-[#D6D9E0]";
    case "oled-ink":
      return "bg-black text-zinc-200";
  }
});

async function loadChapter(ch: SourceChapter) {
  loading.value = true;
  currentPage.value = 0;
  try {
    content.value = await store.getChapterContent(props.series.sourceId, ch.id);
    await store.updateChapterProgress(
      props.series.id,
      ch.id,
      ch.number,
      ch.title,
      0,
      content.value.pages.length || 1,
      0,
      false
    );
  } catch (e) {
    store.showToast(`Failed to load chapter: ${String(e)}`, "error");
  } finally {
    loading.value = false;
  }
}

function nextPage() {
  if (!content.value || content.value.pages.length === 0) return;
  if (currentPage.value < content.value.pages.length - 1) {
    currentPage.value++;
    store.updateChapterProgress(
      props.series.id,
      props.chapter.id,
      props.chapter.number,
      props.chapter.title,
      currentPage.value,
      content.value.pages.length,
      0,
      currentPage.value === content.value.pages.length - 1
    );
  }
}

function prevPage() {
  if (currentPage.value > 0) {
    currentPage.value--;
  }
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === "Escape") emit("close");
  if (props.series.mediaType === "manga" && mangaMode.value !== "webtoon") {
    if (e.key === "ArrowRight") {
      mangaMode.value === "paged-rtl" ? prevPage() : nextPage();
    } else if (e.key === "ArrowLeft") {
      mangaMode.value === "paged-rtl" ? nextPage() : prevPage();
    } else if (e.key === " ") {
      e.preventDefault();
      nextPage();
    }
  }
}

watch(() => props.chapter.id, () => loadChapter(props.chapter));

onMounted(() => {
  loadChapter(props.chapter);
  window.addEventListener("keydown", handleKeydown);
});

onUnmounted(() => {
  window.removeEventListener("keydown", handleKeydown);
});
</script>

<template>
  <div class="fixed inset-0 z-50 flex flex-col bg-black text-white select-none">
    <header
      v-show="showHud"
      class="flex items-center justify-between px-4 h-12 bg-black/85 backdrop-blur border-b border-white/10 z-20"
    >
      <div class="flex items-center gap-3 min-w-0">
        <button @click="emit('close')" class="p-1.5 rounded-lg hover:bg-white/10 btn-momentum">
          <ArrowLeft class="w-4 h-4" />
        </button>
        <div class="min-w-0">
          <p class="text-xs font-medium truncate">{{ series.title }}</p>
          <p class="text-[11px] text-zinc-400 truncate">Ch. {{ chapter.number }} {{ chapter.title ? `/ ${chapter.title}` : '' }}</p>
        </div>
      </div>

      <div class="flex items-center gap-2">
        <button
          @click="showSettings = !showSettings"
          class="p-1.5 rounded-lg hover:bg-white/10 btn-momentum"
          title="Reader Settings"
        >
          <Settings2 class="w-4 h-4" />
        </button>
      </div>
    </header>

    <div
      v-if="showSettings"
      class="absolute top-14 right-4 z-30 w-72 p-4 rounded-xl bg-[var(--bg-surface)] text-[var(--text-primary)] border border-[var(--border-hairline)] shadow-xl space-y-4"
    >
      <template v-if="series.mediaType === 'manga'">
        <div class="space-y-1.5">
          <label class="text-xs font-medium text-[var(--text-secondary)]">Reading Mode</label>
          <div class="grid grid-cols-2 gap-1.5">
            <button
              v-for="m in (['paged-rtl', 'paged-ltr', 'double-page', 'webtoon'] as const)"
              :key="m"
              @click="mangaMode = m"
              :class="mangaMode === m ? 'bg-[var(--accent-primary)] text-white' : 'bg-[var(--bg-elevated)] text-[var(--text-secondary)]'"
              class="px-2.5 py-1.5 rounded text-xs font-medium capitalize"
            >
              {{ m.replace('-', ' ') }}
            </button>
          </div>
        </div>
      </template>

      <template v-else>
        <div class="space-y-2">
          <label class="text-xs font-medium text-[var(--text-secondary)]">Novel Canvas</label>
          <div class="grid grid-cols-2 gap-1.5">
            <button
              v-for="t in (['daylight', 'warm-paper', 'dusk-slate', 'oled-ink'] as const)"
              :key="t"
              @click="novelTheme = t"
              :class="novelTheme === t ? 'bg-[var(--accent-novel)] text-white' : 'bg-[var(--bg-elevated)] text-[var(--text-secondary)]'"
              class="px-2.5 py-1.5 rounded text-xs font-medium capitalize"
            >
              {{ t.replace('-', ' ') }}
            </button>
          </div>
        </div>
        <div class="space-y-1">
          <label class="text-xs text-[var(--text-secondary)]">Font Size: {{ novelFontSize }}px</label>
          <input v-model.number="novelFontSize" type="range" min="14" max="28" class="w-full" />
        </div>
        <div class="space-y-1">
          <label class="text-xs text-[var(--text-secondary)]">Line Height: {{ novelLineHeight }}</label>
          <input v-model.number="novelLineHeight" type="range" min="1.3" max="2.2" step="0.05" class="w-full" />
        </div>
      </template>
    </div>

    <main class="flex-1 overflow-y-auto relative flex items-center justify-center" @click="showHud = !showHud">
      <div v-if="loading" class="text-sm text-zinc-400">Loading chapter...</div>

      <template v-else-if="content && series.mediaType === 'manga'">
        <div v-if="mangaMode === 'webtoon'" class="w-full max-w-3xl mx-auto flex flex-col">
          <img v-for="(src, idx) in content.pages" :key="idx" :src="src" class="w-full h-auto block" loading="lazy" />
        </div>

        <div v-else class="h-full w-full flex items-center justify-center p-2">
          <img
            v-if="content.pages[currentPage]"
            :src="content.pages[currentPage]"
            class="max-h-full max-w-full object-contain"
          />
        </div>
      </template>

      <template v-else-if="content && series.mediaType === 'novel'">
        <div :class="novelThemeClasses" class="w-full h-full overflow-y-auto px-6 py-10">
          <article
            class="max-w-[68ch] mx-auto font-serif space-y-4"
            :style="{ fontSize: `${novelFontSize}px`, lineHeight: novelLineHeight }"
            v-html="content.htmlContent"
          ></article>
        </div>
      </template>
    </main>

    <footer
      v-show="showHud && content && series.mediaType === 'manga' && mangaMode !== 'webtoon'"
      class="flex items-center justify-between px-4 h-12 bg-black/85 backdrop-blur border-t border-white/10 text-xs"
    >
      <button @click.stop="prevPage" class="flex items-center gap-1 px-3 py-1 rounded hover:bg-white/10">
        <ChevronLeft class="w-4 h-4" /> Prev
      </button>
      <span class="font-mono text-zinc-300">
        {{ currentPage + 1 }} / {{ content?.pages.length || 1 }}
      </span>
      <button @click.stop="nextPage" class="flex items-center gap-1 px-3 py-1 rounded hover:bg-white/10">
        Next <ChevronRight class="w-4 h-4" />
      </button>
    </footer>
  </div>
</template>
