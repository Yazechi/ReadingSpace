<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from "vue";
import {
  ArrowLeft,
  ChevronLeft,
  ChevronRight,
  Maximize2,
  Pause,
  Play,
  Settings2,
  Square,
  Volume2,
} from "lucide-vue-next";
import { useAppStore } from "../stores/app";
import type {
  ChapterContent,
  MangaReaderMode,
  NovelCanvasTheme,
  NovelFontFamily,
  NovelReaderMode,
  Series,
  SourceChapter,
} from "../types";
import ProxiedImage from "./ui/ProxiedImage.vue";

const props = defineProps<{
  series: Series;
  chapter: SourceChapter;
  allChapters: SourceChapter[];
  incognito?: boolean;
}>();

const emit = defineEmits<{
  (e: "close"): void;
  (e: "change-chapter", chapter: SourceChapter): void;
}>();

const store = useAppStore();
const content = ref<ChapterContent | null>(null);
const loading = ref(true);
const loadError = ref<string | null>(null);
const currentPage = ref(0);
const showHud = ref(true);
const showSettings = ref(false);
const shiftSpread = ref(false);
const webtoonWidth = ref(820);
const naturalLandscape = ref<Record<number, boolean>>({});

// Novel settings
const novelMode = ref<NovelReaderMode>(
  (props.series.readerOverride?.mode as NovelReaderMode) || store.settings.defaultNovelMode
);
const novelFont = ref<NovelFontFamily>(
  props.series.readerOverride?.fontFamily || store.settings.defaultNovelFont || "literata"
);
const novelFontSize = ref(props.series.readerOverride?.fontSize || 18);
const novelLineHeight = ref(props.series.readerOverride?.lineHeight || 1.78);
const novelMeasure = ref(props.series.readerOverride?.measure || 68);
const novelAlign = ref<"left" | "justify">(props.series.readerOverride?.textAlign || "left");
const novelTheme = ref<NovelCanvasTheme>(
  props.series.readerOverride?.novelTheme || "warm-paper"
);

// Manga mode
const mangaMode = ref<MangaReaderMode>(
  (props.series.readerOverride?.mode as MangaReaderMode) || store.settings.defaultMangaMode
);

// TTS state
const ttsActive = ref(false);
const ttsPaused = ref(false);
const ttsRate = ref(1.0);
const ttsSleepMin = ref<number | null>(null);
let sleepTimer: number | null = null;

const isNovel = computed(() => props.series.mediaType === "novel");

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

const novelFontFamilyCss = computed(() => {
  switch (novelFont.value) {
    case "literata":
      return "'Literata', Georgia, serif";
    case "source-serif":
      return "'Source Serif 4', Georgia, serif";
    case "inter":
      return "'Inter', system-ui, sans-serif";
    default:
      return "system-ui, -apple-system, sans-serif";
  }
});

const currentIndex = computed(() =>
  props.allChapters.findIndex((c) => c.id === props.chapter.id)
);

const prevChapter = computed(() => {
  const idx = currentIndex.value;
  if (idx >= 0 && idx < props.allChapters.length - 1) return props.allChapters[idx + 1];
  return null;
});

const nextChapter = computed(() => {
  const idx = currentIndex.value;
  if (idx > 0) return props.allChapters[idx - 1];
  return null;
});

// Double-page pairing with auto landscape single-page exception
const currentSpreadPages = computed(() => {
  const pages = content.value?.pages || [];
  if (pages.length === 0) return [] as { url: string; index: number }[];
  const idx = currentPage.value;
  if (mangaMode.value !== "double-page") {
    return [{ url: pages[idx], index: idx }];
  }
  const first = { url: pages[idx], index: idx };
  // Cover exception unless shifted
  if ((idx === 0 && !shiftSpread.value) || naturalLandscape.value[idx]) {
    return [first];
  }
  const nextIdx = idx + 1;
  if (nextIdx >= pages.length || naturalLandscape.value[nextIdx]) {
    return [first];
  }
  const second = { url: pages[nextIdx], index: nextIdx };
  return [first, second];
});

function onImageLoad(index: number, e: Event) {
  const img = e.target as HTMLImageElement | null;
  if (img && img.naturalWidth > img.naturalHeight * 1.15) {
    naturalLandscape.value[index] = true;
  }
}

async function loadChapter(ch: SourceChapter) {
  stopTts();
  loading.value = true;
  loadError.value = null;
  currentPage.value = 0;
  naturalLandscape.value = {};
  try {
    content.value = await store.getChapterContent(
      props.series.sourceId,
      ch.id,
      props.series.id
    );
    const saved = store.progress.items[`${props.series.id}:${ch.id}`];
    if (saved && saved.currentPage > 0 && saved.currentPage < (content.value.pages.length || 1)) {
      currentPage.value = saved.currentPage;
    }
    if (!props.incognito) {
      await store.updateChapterProgress(
        props.series.id,
        ch.id,
        ch.number,
        ch.title,
        currentPage.value,
        content.value.pages.length || 1,
        0,
        false
      );
    }
  } catch (e) {
    loadError.value = String(e);
  } finally {
    loading.value = false;
  }
}

function advance(step: number) {
  const total = content.value?.pages.length || 0;
  if (total === 0) return;
  const delta = mangaMode.value === "double-page" ? step * (currentSpreadPages.value.length || 1) : step;
  const next = Math.max(0, Math.min(total - 1, currentPage.value + delta));
  if (next !== currentPage.value) {
    currentPage.value = next;
    if (!props.incognito) {
      const done = next >= total - 1;
      store.updateChapterProgress(
        props.series.id,
        props.chapter.id,
        props.chapter.number,
        props.chapter.title,
        next,
        total,
        Math.round(((next + 1) / total) * 100),
        done
      );
    }
  }
}

function goPrevPage() {
  advance(-1);
}

function goNextPage() {
  advance(1);
}

function onScrub(e: Event) {
  const val = Number((e.target as HTMLInputElement).value);
  currentPage.value = val;
}

function markNovelComplete() {
  if (props.incognito) return;
  store.updateChapterProgress(
    props.series.id,
    props.chapter.id,
    props.chapter.number,
    props.chapter.title,
    1,
    1,
    100,
    true
  );
  store.showToast(`Marked Ch. ${props.chapter.number} read`, "success");
}

function toggleFullscreen() {
  if (!document.fullscreenElement) {
    document.documentElement.requestFullscreen?.().catch(() => {});
  } else {
    document.exitFullscreen?.().catch(() => {});
  }
}

// TTS controls (Web Speech API)
function stripHtml(html: string): string {
  const div = document.createElement("div");
  div.innerHTML = html;
  return (div.textContent || div.innerText || "").trim();
}

function toggleTts() {
  if (typeof window === "undefined" || !("speechSynthesis" in window)) {
    store.showToast("Text-to-speech is unavailable in this environment", "error");
    return;
  }
  const synth = window.speechSynthesis;
  if (ttsActive.value && !ttsPaused.value) {
    synth.pause();
    ttsPaused.value = true;
    return;
  }
  if (ttsActive.value && ttsPaused.value) {
    synth.resume();
    ttsPaused.value = false;
    return;
  }
  const text = stripHtml(content.value?.htmlContent || "");
  if (!text) return;
  synth.cancel();
  const utter = new SpeechSynthesisUtterance(text);
  utter.rate = ttsRate.value;
  utter.onend = () => {
    ttsActive.value = false;
    ttsPaused.value = false;
  };
  synth.speak(utter);
  ttsActive.value = true;
  ttsPaused.value = false;
}

function stopTts() {
  if (typeof window !== "undefined" && "speechSynthesis" in window) {
    window.speechSynthesis.cancel();
  }
  ttsActive.value = false;
  ttsPaused.value = false;
  if (sleepTimer) {
    window.clearTimeout(sleepTimer);
    sleepTimer = null;
  }
}

function setSleepTimer(min: number | null) {
  ttsSleepMin.value = min;
  if (sleepTimer) window.clearTimeout(sleepTimer);
  if (min) {
    sleepTimer = window.setTimeout(() => {
      stopTts();
      store.showToast("TTS sleep timer ended", "info");
    }, min * 60 * 1000);
  }
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === "Escape") {
    if (showSettings.value) showSettings.value = false;
    else emit("close");
    return;
  }
  if (e.key.toLowerCase() === "f") {
    toggleFullscreen();
    return;
  }
  if (!isNovel.value && mangaMode.value !== "webtoon") {
    if (e.key === "ArrowRight") {
      mangaMode.value === "paged-rtl" ? goPrevPage() : goNextPage();
    } else if (e.key === "ArrowLeft") {
      mangaMode.value === "paged-rtl" ? goNextPage() : goPrevPage();
    } else if (e.key === " ") {
      e.preventDefault();
      goNextPage();
    }
  }
}

watch(() => props.chapter.id, () => loadChapter(props.chapter));

onMounted(() => {
  loadChapter(props.chapter);
  window.addEventListener("keydown", handleKeydown);
});

onUnmounted(() => {
  stopTts();
  window.removeEventListener("keydown", handleKeydown);
});
</script>

<template>
  <div class="fixed inset-0 z-50 flex flex-col bg-[#08090C] text-zinc-100 select-none">
    <!-- Top HUD -->
    <header
      v-show="showHud"
      class="flex items-center justify-between px-4 h-12 bg-[#08090C]/90 backdrop-blur border-b border-white/10 z-20 clip-reveal"
    >
      <div class="flex items-center gap-3 min-w-0">
        <button @click="emit('close')" class="p-1.5 rounded-md hover:bg-white/10 btn-momentum" title="Back">
          <ArrowLeft class="w-4 h-4" />
        </button>
        <div class="min-w-0">
          <p class="text-xs font-semibold truncate">{{ series.title }}</p>
          <p class="text-[11px] text-zinc-400 truncate">
            Ch. {{ chapter.number }}{{ chapter.title ? ` / ${chapter.title}` : '' }}
            <span v-if="incognito" class="ml-2 text-[#E5484D] font-mono">Incognito</span>
          </p>
        </div>
      </div>

      <div class="flex items-center gap-1.5">
        <button
          v-if="prevChapter"
          @click="emit('change-chapter', prevChapter)"
          class="px-2.5 py-1 rounded-md text-[11px] text-zinc-300 hover:bg-white/10 btn-momentum"
          title="Previous Chapter"
        >
          Prev Ch.
        </button>
        <button
          v-if="nextChapter"
          @click="emit('change-chapter', nextChapter)"
          class="px-2.5 py-1 rounded-md text-[11px] text-zinc-300 hover:bg-white/10 btn-momentum"
          title="Next Chapter"
        >
          Next Ch.
        </button>
        <button
          v-if="isNovel"
          @click="toggleTts"
          :class="ttsActive ? 'bg-[#4C72FF] text-white' : 'hover:bg-white/10 text-zinc-300'"
          class="p-1.5 rounded-md btn-momentum"
          title="Read aloud (TTS)"
        >
          <Volume2 class="w-4 h-4" />
        </button>
        <button @click="toggleFullscreen" class="p-1.5 rounded-md hover:bg-white/10 text-zinc-300 btn-momentum" title="Fullscreen (F)">
          <Maximize2 class="w-4 h-4" />
        </button>
        <button
          @click="showSettings = !showSettings"
          :class="showSettings ? 'bg-white/15 text-white' : 'hover:bg-white/10 text-zinc-300'"
          class="p-1.5 rounded-md btn-momentum"
          title="Reader Settings"
        >
          <Settings2 class="w-4 h-4" />
        </button>
      </div>
    </header>

    <!-- Reader Settings Popover -->
    <div
      v-if="showSettings"
      class="absolute top-14 right-4 z-30 w-80 p-4 rounded-xl bg-[#111318] text-zinc-100 border border-white/10 shadow-2xl space-y-4"
      @click.stop
    >
      <template v-if="!isNovel">
        <div class="space-y-1.5">
          <label class="text-[11px] font-medium text-zinc-400">Reading Mode</label>
          <div class="grid grid-cols-2 gap-1.5">
            <button
              v-for="m in (['paged-rtl', 'paged-ltr', 'double-page', 'webtoon'] as const)"
              :key="m"
              @click="mangaMode = m"
              :class="mangaMode === m ? 'bg-[#E5484D] text-white' : 'bg-white/5 text-zinc-300 hover:bg-white/10'"
              class="px-2.5 py-1.5 rounded-md text-xs font-medium capitalize btn-momentum"
            >
              {{ m.replace('-', ' ') }}
            </button>
          </div>
        </div>
        <div v-if="mangaMode === 'double-page'" class="flex items-center justify-between text-xs text-zinc-300">
          <span>Shift 1 page (cover pairing)</span>
          <button
            @click="shiftSpread = !shiftSpread"
            :class="shiftSpread ? 'bg-[#E5484D] text-white' : 'bg-white/10 text-zinc-300'"
            class="px-2.5 py-1 rounded text-[11px]"
          >
            {{ shiftSpread ? 'Shifted' : 'Normal' }}
          </button>
        </div>
        <div v-if="mangaMode === 'webtoon'" class="space-y-1">
          <label class="text-[11px] text-zinc-400">Strip Width: {{ webtoonWidth }}px</label>
          <input v-model.number="webtoonWidth" type="range" min="480" max="1280" step="20" class="w-full accent-[#E5484D]" />
        </div>
      </template>

      <template v-else>
        <div class="space-y-1.5">
          <label class="text-[11px] font-medium text-zinc-400">Layout</label>
          <div class="grid grid-cols-2 gap-1.5">
            <button
              @click="novelMode = 'novel-scroll'"
              :class="novelMode === 'novel-scroll' ? 'bg-[#4C72FF] text-white' : 'bg-white/5 text-zinc-300'"
              class="px-2.5 py-1.5 rounded-md text-xs font-medium"
            >
              Scroll
            </button>
            <button
              @click="novelMode = 'novel-paged'"
              :class="novelMode === 'novel-paged' ? 'bg-[#4C72FF] text-white' : 'bg-white/5 text-zinc-300'"
              class="px-2.5 py-1.5 rounded-md text-xs font-medium"
            >
              Paginated
            </button>
          </div>
        </div>
        <div class="space-y-1.5">
          <label class="text-[11px] font-medium text-zinc-400">Canvas Theme</label>
          <div class="grid grid-cols-2 gap-1.5">
            <button
              v-for="t in (['daylight', 'warm-paper', 'dusk-slate', 'oled-ink'] as const)"
              :key="t"
              @click="novelTheme = t"
              :class="novelTheme === t ? 'bg-[#4C72FF] text-white' : 'bg-white/5 text-zinc-300'"
              class="px-2.5 py-1.5 rounded-md text-xs font-medium capitalize"
            >
              {{ t.replace('-', ' ') }}
            </button>
          </div>
        </div>
        <div class="space-y-1.5">
          <label class="text-[11px] font-medium text-zinc-400">Font Family</label>
          <div class="grid grid-cols-2 gap-1.5">
            <button
              v-for="f in (['literata', 'source-serif', 'inter', 'system'] as const)"
              :key="f"
              @click="novelFont = f"
              :class="novelFont === f ? 'bg-[#4C72FF] text-white' : 'bg-white/5 text-zinc-300'"
              class="px-2.5 py-1.5 rounded-md text-xs font-medium capitalize"
            >
              {{ f.replace('-', ' ') }}
            </button>
          </div>
        </div>
        <div class="space-y-1">
          <label class="text-[11px] text-zinc-400">Font Size: {{ novelFontSize }}px</label>
          <input v-model.number="novelFontSize" type="range" min="14" max="30" class="w-full accent-[#4C72FF]" />
        </div>
        <div class="space-y-1">
          <label class="text-[11px] text-zinc-400">Line Height: {{ novelLineHeight.toFixed(2) }}</label>
          <input v-model.number="novelLineHeight" type="range" min="1.3" max="2.2" step="0.05" class="w-full accent-[#4C72FF]" />
        </div>
        <div class="space-y-1">
          <label class="text-[11px] text-zinc-400">Measure: {{ novelMeasure }}ch</label>
          <input v-model.number="novelMeasure" type="range" min="52" max="84" step="2" class="w-full accent-[#4C72FF]" />
        </div>
        <div class="flex items-center justify-between text-xs text-zinc-300">
          <span>Alignment</span>
          <div class="flex gap-1">
            <button @click="novelAlign = 'left'" :class="novelAlign === 'left' ? 'bg-[#4C72FF] text-white' : 'bg-white/10'" class="px-2 py-1 rounded text-[11px]">Left</button>
            <button @click="novelAlign = 'justify'" :class="novelAlign === 'justify' ? 'bg-[#4C72FF] text-white' : 'bg-white/10'" class="px-2 py-1 rounded text-[11px]">Justify</button>
          </div>
        </div>
      </template>
    </div>

    <!-- TTS Mini Bar -->
    <div
      v-if="isNovel && ttsActive"
      class="absolute bottom-4 left-1/2 -translate-x-1/2 z-30 flex items-center gap-3 px-4 py-2 rounded-full bg-[#111318] border border-white/15 shadow-2xl text-xs"
      @click.stop
    >
      <button @click="toggleTts" class="p-1.5 rounded-full bg-[#4C72FF] text-white btn-momentum">
        <Pause v-if="!ttsPaused" class="w-3.5 h-3.5" />
        <Play v-else class="w-3.5 h-3.5" />
      </button>
      <button @click="stopTts" class="p-1.5 rounded-full hover:bg-white/10 text-zinc-300">
        <Square class="w-3.5 h-3.5" />
      </button>
      <label class="flex items-center gap-1.5 text-zinc-300 font-mono">
        <span>{{ ttsRate.toFixed(2) }}x</span>
        <input v-model.number="ttsRate" type="range" min="0.75" max="2.25" step="0.25" class="w-16 accent-[#4C72FF]" />
      </label>
      <select
        :value="ttsSleepMin ?? ''"
        @change="setSleepTimer(($event.target as HTMLSelectElement).value ? Number(($event.target as HTMLSelectElement).value) : null)"
        class="bg-white/10 text-zinc-200 rounded px-1.5 py-0.5 text-[11px]"
      >
        <option value="">Timer off</option>
        <option value="15">15m</option>
        <option value="30">30m</option>
        <option value="60">60m</option>
      </select>
    </div>

    <!-- Main Canvas -->
    <main class="flex-1 overflow-y-auto relative flex items-center justify-center" @click="showHud = !showHud; showSettings = false">
      <div v-if="loading" class="text-sm text-zinc-400">Loading chapter...</div>

      <div v-else-if="loadError" class="max-w-md text-center space-y-3 p-6">
        <p class="text-sm text-[#E5484D] font-medium">Unable to load chapter</p>
        <p class="text-xs text-zinc-400">{{ loadError }}</p>
        <button @click.stop="loadChapter(chapter)" class="px-4 py-1.5 rounded-lg bg-[#E5484D] text-white text-xs font-medium btn-momentum">
          Retry
        </button>
      </div>

      <!-- Manga Engine -->
      <template v-else-if="content && !isNovel">
        <div v-if="mangaMode === 'webtoon'" class="w-full mx-auto flex flex-col items-center py-2">
          <div :style="{ width: `min(100%, ${webtoonWidth}px)` }">
            <ProxiedImage
              v-for="(src, idx) in content.pages"
              :key="idx"
              :src="src"
              :referer="content.referer || series.referer"
              class="w-full block"
              img-class="w-full h-auto block"
            />
          </div>
          <div class="py-10 flex items-center gap-3">
            <button v-if="prevChapter" @click.stop="emit('change-chapter', prevChapter)" class="px-4 py-2 rounded-lg bg-white/10 text-xs font-medium">
              Prev Chapter
            </button>
            <button v-if="nextChapter" @click.stop="emit('change-chapter', nextChapter)" class="px-4 py-2 rounded-lg bg-[#E5484D] text-white text-xs font-medium">
              Next Chapter
            </button>
          </div>
        </div>

        <div v-else class="h-full w-full flex items-center justify-center gap-2 p-2 relative">
          <!-- Click Zones -->
          <div
            class="absolute inset-y-0 left-0 w-1/4 z-10 cursor-w-resize"
            @click.stop="mangaMode === 'paged-rtl' ? goNextPage() : goPrevPage()"
          ></div>
          <div
            class="absolute inset-y-0 right-0 w-1/4 z-10 cursor-e-resize"
            @click.stop="mangaMode === 'paged-rtl' ? goPrevPage() : goNextPage()"
          ></div>

          <div
            class="h-full max-w-full flex items-center justify-center gap-0.5"
            :class="mangaMode === 'paged-rtl' && currentSpreadPages.length === 2 ? 'flex-row-reverse' : 'flex-row'"
          >
            <img
              v-for="p in currentSpreadPages"
              :key="p.index"
              :src="store.proxiedImageUrl(p.url, content.referer || series.referer)"
              @load="onImageLoad(p.index, $event)"
              class="max-h-full max-w-full object-contain"
              :class="currentSpreadPages.length === 2 ? 'max-w-[49vw]' : ''"
            />
          </div>
        </div>
      </template>

      <!-- Light Novel Engine -->
      <template v-else-if="content && isNovel">
        <div :class="novelThemeClasses" class="w-full h-full overflow-y-auto px-6 py-12" @click.stop="showHud = !showHud; showSettings = false">
          <div
            class="mx-auto"
            :style="{
              maxWidth: novelMode === 'novel-paged' ? 'none' : `${novelMeasure}ch`,
              columnWidth: novelMode === 'novel-paged' ? `${Math.round(novelMeasure * 0.72)}ch` : undefined,
              columnGap: novelMode === 'novel-paged' ? '4rem' : undefined,
            }"
          >
            <h1 class="text-2xl font-semibold mb-8" :style="{ fontFamily: novelFontFamilyCss }">
              {{ chapter.title || `Chapter ${chapter.number}` }}
            </h1>
            <article
              class="space-y-4 select-text"
              :style="{
                fontFamily: novelFontFamilyCss,
                fontSize: `${novelFontSize}px`,
                lineHeight: novelLineHeight,
                textAlign: novelAlign,
              }"
              v-html="content.htmlContent"
            ></article>

            <div class="mt-14 pt-6 border-t border-current/15 flex items-center justify-between gap-3">
              <button
                v-if="prevChapter"
                @click.stop="emit('change-chapter', prevChapter)"
                class="px-4 py-2 rounded-lg border border-current/20 text-xs font-medium btn-momentum"
              >
                Prev Chapter
              </button>
              <button
                @click.stop="markNovelComplete"
                class="px-4 py-2 rounded-lg bg-[#4C72FF] text-white text-xs font-medium btn-momentum"
              >
                Mark Chapter Read
              </button>
              <button
                v-if="nextChapter"
                @click.stop="emit('change-chapter', nextChapter)"
                class="px-4 py-2 rounded-lg border border-current/20 text-xs font-medium btn-momentum"
              >
                Next Chapter
              </button>
            </div>
          </div>
        </div>
      </template>
    </main>

    <!-- Bottom HUD Scrubber (Manga Paged / Spread) -->
    <footer
      v-show="showHud && content && !isNovel && mangaMode !== 'webtoon'"
      class="flex items-center gap-4 px-4 h-12 bg-[#08090C]/90 backdrop-blur border-t border-white/10 text-xs"
      @click.stop
    >
      <button @click="goPrevPage" class="flex items-center gap-1 px-2.5 py-1 rounded hover:bg-white/10 btn-momentum">
        <ChevronLeft class="w-4 h-4" /> Prev
      </button>
      <input
        type="range"
        min="0"
        :max="Math.max(0, (content?.pages.length || 1) - 1)"
        :value="currentPage"
        @input="onScrub"
        class="flex-1 accent-[#E5484D]"
        :dir="mangaMode === 'paged-rtl' ? 'rtl' : 'ltr'"
      />
      <span class="font-mono text-zinc-300 w-16 text-center">
        {{ currentPage + 1 }} / {{ content?.pages.length || 1 }}
      </span>
      <button @click="goNextPage" class="flex items-center gap-1 px-2.5 py-1 rounded hover:bg-white/10 btn-momentum">
        Next <ChevronRight class="w-4 h-4" />
      </button>
    </footer>
  </div>
</template>
