<script setup lang="ts">
import { Award, CheckCircle2 } from "lucide-vue-next";
import { computed } from "vue";
import { useAppStore } from "../stores/app";
import type { Series } from "../types";
import ProxiedImage from "./ui/ProxiedImage.vue";

const emit = defineEmits<{
  (e: "select-series", series: Series): void;
}>();

const store = useAppStore();

const metrics = computed(() => [
  {
    label: "Chapters Read",
    value: store.achievements.chaptersRead,
  },
  {
    label: "Pages Read",
    value: store.achievements.pagesRead,
  },
  {
    label: "Day Streak",
    value: store.achievements.streakDays,
  },
  {
    label: "Series in Library",
    value: store.library.series.length,
  },
]);

const unlockedCount = computed(
  () => store.achievements.unlocked.filter((a) => Boolean(a.unlockedAt)).length
);

const historyEntries = computed(() => {
  return store.progress.history
    .map((id) => {
      const series = store.library.series.find((s) => s.id === id);
      if (!series) return null;
      const latest = store.getSeriesLatestProgress(id);
      return { series, latest };
    })
    .filter((x): x is { series: Series; latest: ReturnType<typeof store.getSeriesLatestProgress> } => Boolean(x));
});

function formatDate(ts?: number): string {
  if (!ts) return "Not unlocked";
  return new Date(ts).toLocaleDateString(undefined, {
    month: "short",
    day: "numeric",
    year: "numeric",
  });
}

function pct(progress: number, target: number): number {
  if (target <= 0) return 0;
  return Math.min(100, Math.round((progress / target) * 100));
}
</script>

<template>
  <div class="flex-1 flex flex-col min-h-0 overflow-hidden">
    <header class="shrink-0 h-14 px-6 border-b border-[var(--border-hairline)] flex items-center justify-between bg-[var(--bg-canvas)]">
      <div class="flex items-baseline gap-3">
        <h1 class="text-[15px] font-semibold text-[var(--text-primary)] tracking-tight">Stats</h1>
        <span class="font-mono text-[11px] text-[var(--text-muted)]">
          Local-only reading ledger
        </span>
      </div>

      <span class="font-mono text-[11px] text-[var(--text-secondary)]">
        {{ unlockedCount }} / {{ store.achievements.unlocked.length }} unlocked
      </span>
    </header>

    <div class="flex-1 overflow-y-auto px-6 py-6">
      <div class="max-w-4xl space-y-10">
        <!-- Flat Hairline Metric Strip (no card boxes!) -->
        <section class="grid grid-cols-2 sm:grid-cols-4 border-y border-[var(--border-hairline)] divide-y sm:divide-y-0 sm:divide-x divide-[var(--border-hairline)]">
          <div
            v-for="m in metrics"
            :key="m.label"
            class="py-5 px-4 first:sm:pl-0 last:sm:pr-0 space-y-1"
          >
            <p class="text-[11.5px] font-medium text-[var(--text-muted)]">
              {{ m.label }}
            </p>
            <p class="font-mono text-2xl font-semibold tracking-tight text-[var(--text-primary)] tabular-nums">
              {{ m.value }}
            </p>
          </div>
        </section>

        <!-- Achievements Flat Hairline List -->
        <section class="space-y-3">
          <div class="flex items-center justify-between pb-2 border-b border-[var(--border-hairline)]">
            <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">Achievements</h2>
            <span class="font-mono text-[11px] text-[var(--text-muted)]">
              {{ store.achievements.lastReadDate ? `Last read ${store.achievements.lastReadDate}` : 'No sessions yet' }}
            </span>
          </div>

          <div class="divide-y divide-[var(--border-hairline)]">
            <div
              v-for="ach in store.achievements.unlocked"
              :key="ach.id"
              class="py-3.5 flex items-center gap-4"
            >
              <div
                class="w-8 h-8 rounded-md flex items-center justify-center shrink-0"
                :class="
                  ach.unlockedAt
                    ? 'text-[var(--accent-success)] bg-[var(--accent-success)]/12'
                    : 'text-[var(--text-muted)] bg-[var(--bg-surface)]'
                "
              >
                <CheckCircle2 v-if="ach.unlockedAt" class="w-4 h-4" />
                <Award v-else class="w-4 h-4" />
              </div>

              <div class="flex-1 min-w-0 space-y-1.5">
                <div class="flex items-baseline justify-between gap-3">
                  <div class="min-w-0">
                    <p
                      class="text-[13px] font-medium"
                      :class="ach.unlockedAt ? 'text-[var(--text-primary)]' : 'text-[var(--text-secondary)]'"
                    >
                      {{ ach.title }}
                    </p>
                    <p class="text-[11.5px] text-[var(--text-muted)]">
                      {{ ach.description }}
                    </p>
                  </div>
                  <span class="font-mono text-[11px] text-[var(--text-secondary)] shrink-0 tabular-nums">
                    {{ Math.min(ach.progress, ach.target) }} / {{ ach.target }}
                  </span>
                </div>

                <div class="flex items-center gap-3">
                  <div class="flex-1 h-[3px] rounded-full bg-[var(--bg-elevated)] overflow-hidden">
                    <div
                      class="h-full rounded-full transition-[width] duration-300"
                      :class="ach.unlockedAt ? 'bg-[var(--accent-success)]' : 'bg-[var(--accent-primary)]'"
                      :style="{ width: `${pct(ach.progress, ach.target)}%` }"
                    />
                  </div>
                  <span class="font-mono text-[10px] text-[var(--text-muted)] w-24 text-right">
                    {{ ach.unlockedAt ? formatDate(ach.unlockedAt) : `${pct(ach.progress, ach.target)}%` }}
                  </span>
                </div>
              </div>
            </div>
          </div>
        </section>

        <!-- Reading History Flat Hairline Timeline -->
        <section class="space-y-3">
          <div class="flex items-center justify-between pb-2 border-b border-[var(--border-hairline)]">
            <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">Reading History</h2>
            <span class="font-mono text-[11px] text-[var(--text-muted)]">
              {{ historyEntries.length }} series
            </span>
          </div>

          <div
            v-if="historyEntries.length === 0"
            class="py-12 text-center text-xs text-[var(--text-muted)]"
          >
            Reading sessions will appear here once you open a chapter outside Incognito mode.
          </div>

          <div v-else class="divide-y divide-[var(--border-hairline)]">
            <button
              v-for="entry in historyEntries"
              :key="entry.series.id"
              type="button"
              @click="emit('select-series', entry.series)"
              class="w-full flex items-center gap-3.5 py-2.5 px-2 -mx-2 rounded-md hover:bg-[var(--bg-surface)] text-left transition-colors"
            >
              <div class="w-8 h-12 rounded overflow-hidden border border-[var(--border-hairline)] shrink-0">
                <ProxiedImage
                  :src="entry.series.coverUrl"
                  :referer="entry.series.referer"
                  :alt="entry.series.title"
                />
              </div>

              <div class="flex-1 min-w-0">
                <p class="text-[13px] font-medium text-[var(--text-primary)] truncate">
                  {{ entry.series.title }}
                </p>
                <p class="text-[11.5px] text-[var(--text-secondary)] truncate">
                  <template v-if="entry.latest">
                    Ch. {{ entry.latest.chapterNumber }}
                    <span v-if="entry.latest.chapterTitle"> / {{ entry.latest.chapterTitle }}</span>
                  </template>
                  <template v-else>{{ entry.series.author }}</template>
                </p>
              </div>

              <span class="font-mono text-[11px] text-[var(--text-muted)] shrink-0">
                {{ entry.latest ? formatDate(entry.latest.updatedAt) : formatDate(entry.series.updatedAt) }}
              </span>
            </button>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>
