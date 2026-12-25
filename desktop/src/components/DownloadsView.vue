<script setup lang="ts">
import {
  AlertCircle,
  CheckCircle2,
  Download,
  HardDrive,
  Pause,
  Play,
  Trash2,
} from "lucide-vue-next";
import { computed, onMounted, ref } from "vue";
import { useAppStore } from "../stores/app";
import HoldToConfirmButton from "./ui/HoldToConfirmButton.vue";
import ProxiedImage from "./ui/ProxiedImage.vue";
import TapPillGlide from "./ui/TapPillGlide.vue";

const emit = defineEmits<{
  (e: "go-browse"): void;
}>();

const store = useAppStore();
const filter = ref<"all" | "active" | "completed" | "failed">("all");

function formatBytes(bytes: number): string {
  if (!bytes || bytes <= 0) return "0 B";
  const units = ["B", "KB", "MB", "GB"];
  let val = bytes;
  let i = 0;
  while (val >= 1024 && i < units.length - 1) {
    val /= 1024;
    i += 1;
  }
  return `${val.toFixed(i === 0 ? 0 : 1)} ${units[i]}`;
}

const filteredDownloads = computed(() => {
  return store.downloads.filter((d) => {
    if (filter.value === "active") return d.status === "downloading" || d.status === "queued" || d.status === "paused";
    if (filter.value === "completed") return d.status === "completed";
    if (filter.value === "failed") return d.status === "failed";
    return true;
  });
});

const filterOptions = computed(() => [
  { value: "all", label: "All", count: store.downloads.length },
  {
    value: "active",
    label: "Queue",
    count: store.downloads.filter((d) => d.status === "downloading" || d.status === "queued" || d.status === "paused").length,
  },
  {
    value: "completed",
    label: "Saved",
    count: store.downloads.filter((d) => d.status === "completed").length,
  },
  {
    value: "failed",
    label: "Failed",
    count: store.downloads.filter((d) => d.status === "failed").length,
  },
]);

onMounted(() => {
  store.refreshDownloadsSize();
});
</script>

<template>
  <div class="flex-1 flex flex-col min-h-0 overflow-hidden">
    <header class="shrink-0 h-14 px-6 border-b border-[var(--border-hairline)] flex items-center justify-between gap-4 bg-[var(--bg-canvas)]">
      <div class="flex items-center gap-4 min-w-0">
        <h1 class="text-[15px] font-semibold text-[var(--text-primary)] tracking-tight">Downloads</h1>
        <TapPillGlide
          :model-value="filter"
          :options="filterOptions"
          @update:model-value="(v) => (filter = v as 'all' | 'active' | 'completed' | 'failed')"
        />
      </div>

      <div class="flex items-center gap-3 shrink-0">
        <div class="hidden sm:flex items-center gap-1.5 font-mono text-[11px] text-[var(--text-secondary)]">
          <HardDrive class="w-3.5 h-3.5 text-[var(--text-muted)]" />
          <span>{{ formatBytes(store.downloadsSizeBytes) }}</span>
        </div>

        <HoldToConfirmButton
          v-if="store.downloads.length > 0"
          label="Purge All"
          holding-label="Keep holding"
          compact
          @confirm="store.purgeAllDownloads()"
        >
          <template #icon>
            <Trash2 class="w-3.5 h-3.5" />
          </template>
        </HoldToConfirmButton>
      </div>
    </header>

    <div class="flex-1 overflow-y-auto px-6 py-5">
      <div
        v-if="filteredDownloads.length === 0"
        class="py-24 flex flex-col items-center justify-center text-center max-w-sm mx-auto space-y-3"
      >
        <Download class="w-7 h-7 text-[var(--text-muted)]" />
        <p class="text-sm font-semibold text-[var(--text-primary)]">
          {{ store.downloads.length === 0 ? 'No offline chapters saved' : 'No downloads in this filter' }}
        </p>
        <p class="text-xs text-[var(--text-secondary)] leading-relaxed">
          Download chapters from any series detail view to read offline on disk without needing a connection.
        </p>
        <button
          v-if="store.downloads.length === 0"
          type="button"
          @click="emit('go-browse')"
          class="mt-1 h-9 px-4 rounded-lg text-xs font-medium bg-[var(--accent-primary)] text-white btn-momentum"
        >
          Browse Sources
        </button>
      </div>

      <div v-else class="max-w-4xl divide-y divide-[var(--border-hairline)]">
        <div
          v-for="item in filteredDownloads"
          :key="item.id"
          class="flex items-center gap-4 py-3"
        >
          <div class="w-9 h-[54px] rounded overflow-hidden border border-[var(--border-hairline)] shrink-0">
            <ProxiedImage
              :src="item.seriesCoverUrl"
              :alt="item.seriesTitle"
            />
          </div>

          <div class="flex-1 min-w-0 space-y-1">
            <div class="flex items-center justify-between gap-2">
              <p class="text-[13px] font-medium text-[var(--text-primary)] truncate">
                {{ item.seriesTitle }}
              </p>
              <span
                class="font-mono text-[10.5px] shrink-0"
                :class="
                  item.status === 'completed'
                    ? 'text-[var(--accent-success)]'
                    : item.status === 'failed'
                    ? 'text-[var(--accent-primary)]'
                    : 'text-[var(--text-secondary)]'
                "
              >
                <span v-if="item.status === 'completed'" class="inline-flex items-center gap-1">
                  <CheckCircle2 class="w-3 h-3" /> Saved
                </span>
                <span v-else-if="item.status === 'failed'" class="inline-flex items-center gap-1">
                  <AlertCircle class="w-3 h-3" /> Failed
                </span>
                <span v-else class="capitalize">
                  {{ item.status }} / {{ Math.round(item.progress) }}%
                </span>
              </span>
            </div>

            <p class="text-xs text-[var(--text-secondary)] truncate">
              Ch. {{ item.chapterNumber }}
              <span v-if="item.chapterTitle"> / {{ item.chapterTitle }}</span>
            </p>

            <div class="flex items-center gap-3">
              <div
                v-if="item.status !== 'completed'"
                class="flex-1 max-w-sm h-[3px] rounded-full bg-[var(--bg-elevated)] overflow-hidden"
              >
                <div
                  class="h-full rounded-full transition-[width] duration-200"
                  :class="item.status === 'failed' ? 'bg-[var(--accent-primary)]' : 'bg-[var(--accent-novel)]'"
                  :style="{ width: `${Math.max(4, Math.min(100, item.progress || 0))}%` }"
                />
              </div>
              <span class="font-mono text-[10.5px] text-[var(--text-muted)]">
                {{ item.sizeBytes ? formatBytes(item.sizeBytes) : item.sourceId }}
              </span>
            </div>

            <p v-if="item.error" class="text-[11px] text-[var(--accent-primary)] truncate">
              {{ item.error }}
            </p>
          </div>

          <div class="flex items-center gap-1 shrink-0">
            <button
              v-if="item.status !== 'completed'"
              type="button"
              @click="store.toggleDownloadPause(item.id)"
              :title="item.status === 'downloading' ? 'Pause' : 'Resume / Retry'"
              class="h-8 w-8 inline-flex items-center justify-center rounded-md border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] btn-momentum"
            >
              <Pause v-if="item.status === 'downloading' || item.status === 'queued'" class="w-3.5 h-3.5" />
              <Play v-else class="w-3.5 h-3.5" />
            </button>

            <button
              type="button"
              @click="store.deleteChapterDownload(item.seriesId, item.chapterId)"
              title="Delete downloaded chapter"
              class="h-8 w-8 inline-flex items-center justify-center rounded-md border border-transparent hover:border-[var(--border-hairline)] hover:bg-[var(--bg-elevated)] text-[var(--text-muted)] hover:text-[var(--accent-primary)] btn-momentum"
            >
              <Trash2 class="w-3.5 h-3.5" />
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
