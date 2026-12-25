<script setup lang="ts">
import { Download, RotateCcw } from "lucide-vue-next";
import { computed } from "vue";
import type { DownloadStatus } from "../../types";

const props = withDefaults(
  defineProps<{
    status?: DownloadStatus;
    progress?: number;
    disabled?: boolean;
  }>(),
  { progress: 0, disabled: false }
);

const emit = defineEmits<{
  (e: "click"): void;
}>();

const radius = 8;
const circumference = 2 * Math.PI * radius;
const dashOffset = computed(() => {
  const clamped = Math.max(0, Math.min(100, props.progress || 0));
  return circumference - (clamped / 100) * circumference;
});

const label = computed(() => {
  switch (props.status) {
    case "completed":
      return "Downloaded";
    case "downloading":
      return `Downloading ${Math.round(props.progress)}%`;
    case "queued":
      return "Queued";
    case "failed":
      return "Retry download";
    case "paused":
      return "Resume download";
    default:
      return "Download chapter";
  }
});
</script>

<template>
  <button
    type="button"
    :disabled="disabled"
    :title="label"
    :aria-label="label"
    @click.stop="emit('click')"
    class="inline-flex h-8 w-8 items-center justify-center rounded-md border border-transparent hover:bg-[var(--bg-elevated)] hover:border-[var(--border-hairline)] transition-colors duration-150 btn-momentum disabled:opacity-40"
    :class="
      status === 'completed'
        ? 'text-[var(--accent-success)]'
        : status === 'failed'
        ? 'text-[var(--accent-primary)]'
        : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
    "
  >
    <svg
      v-if="status === 'completed'"
      viewBox="0 0 20 20"
      class="w-4 h-4 check-draw"
      fill="none"
    >
      <path
        d="M4.5 10.5L8.2 14.2L15.5 6"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      />
    </svg>

    <svg
      v-else-if="status === 'downloading' || status === 'queued'"
      viewBox="0 0 22 22"
      class="w-4 h-4 -rotate-90"
    >
      <circle
        cx="11"
        cy="11"
        :r="radius"
        fill="none"
        stroke="currentColor"
        stroke-opacity="0.2"
        stroke-width="2"
      />
      <circle
        cx="11"
        cy="11"
        :r="radius"
        fill="none"
        stroke="var(--accent-primary)"
        stroke-width="2"
        stroke-linecap="round"
        :stroke-dasharray="circumference"
        :stroke-dashoffset="dashOffset"
        class="transition-[stroke-dashoffset] duration-200 ease-out"
      />
    </svg>

    <RotateCcw v-else-if="status === 'failed'" class="w-3.5 h-3.5" />

    <Download v-else class="w-3.5 h-3.5" />
  </button>
</template>

<style scoped>
.check-draw path {
  stroke-dasharray: 20;
  stroke-dashoffset: 0;
  animation: drawCheck 240ms cubic-bezier(0.22, 1, 0.36, 1) forwards;
}
@keyframes drawCheck {
  from { stroke-dashoffset: 20; }
  to { stroke-dashoffset: 0; }
}
</style>
