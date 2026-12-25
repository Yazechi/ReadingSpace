<script setup lang="ts">
import { onBeforeUnmount, ref } from "vue";

const props = withDefaults(
  defineProps<{
    label?: string;
    holdingLabel?: string;
    durationMs?: number;
    compact?: boolean;
    disabled?: boolean;
  }>(),
  {
    label: "Hold to Remove",
    holdingLabel: "Keep holding",
    durationMs: 650,
    compact: false,
    disabled: false,
  }
);

const emit = defineEmits<{
  (e: "confirm"): void;
}>();

const holding = ref(false);
const progress = ref(0);
let rafId: number | null = null;
let startTime = 0;

function tick(now: number) {
  if (!holding.value) return;
  const elapsed = now - startTime;
  const pct = Math.min(100, (elapsed / props.durationMs) * 100);
  progress.value = pct;
  if (pct >= 100) {
    holding.value = false;
    progress.value = 0;
    rafId = null;
    emit("confirm");
    return;
  }
  rafId = requestAnimationFrame(tick);
}

function startHold() {
  if (props.disabled) return;
  holding.value = true;
  startTime = performance.now();
  progress.value = 0;
  rafId = requestAnimationFrame(tick);
}

function cancelHold() {
  holding.value = false;
  progress.value = 0;
  if (rafId !== null) {
    cancelAnimationFrame(rafId);
    rafId = null;
  }
}

onBeforeUnmount(() => {
  cancelHold();
});
</script>

<template>
  <button
    type="button"
    :disabled="disabled"
    @pointerdown="startHold"
    @pointerup="cancelHold"
    @pointerleave="cancelHold"
    @pointercancel="cancelHold"
    @keydown.space.prevent="startHold"
    @keyup.space="cancelHold"
    :class="[
      compact ? 'h-8 px-2.5 text-xs' : 'h-8.5 px-3 text-xs',
      holding
        ? 'border-[var(--accent-primary)] text-white'
        : 'border-[var(--border-hairline)] text-[var(--text-secondary)] hover:border-[var(--accent-primary)]/50 hover:text-[var(--accent-primary)]',
    ]"
    class="relative overflow-hidden inline-flex items-center justify-center gap-1.5 rounded-lg border bg-[var(--bg-surface)] font-medium select-none touch-none transition-colors duration-150 btn-momentum disabled:opacity-40 disabled:pointer-events-none"
    :title="`Hold for ${durationMs}ms to confirm`"
  >
    <span
      aria-hidden="true"
      class="absolute inset-y-0 left-0 bg-[var(--accent-primary)] pointer-events-none"
      :style="{ width: `${progress}%`, transition: holding ? 'none' : 'width 180ms ease' }"
    />
    <span class="relative z-10 inline-flex items-center gap-1.5 whitespace-nowrap">
      <slot name="icon" />
      <span>{{ holding ? holdingLabel : label }}</span>
    </span>
  </button>
</template>
