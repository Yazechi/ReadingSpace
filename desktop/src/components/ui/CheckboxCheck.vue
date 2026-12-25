<script setup lang="ts">
defineProps<{
  checked: boolean;
  label?: string;
}>();

const emit = defineEmits<{
  (e: "toggle"): void;
}>();
</script>

<template>
  <button
    type="button"
    role="checkbox"
    :aria-checked="checked"
    :aria-label="label || 'Select item'"
    @click.stop="emit('toggle')"
    class="inline-flex h-[18px] w-[18px] shrink-0 items-center justify-center rounded-[5px] border transition-colors duration-150 focus:outline-none focus-visible:ring-2 focus-visible:ring-[var(--accent-primary)]/40"
    :class="
      checked
        ? 'bg-[var(--accent-primary)] border-[var(--accent-primary)] text-white'
        : 'bg-[var(--bg-canvas)]/80 border-[var(--border-strong)] hover:border-[var(--text-secondary)]'
    "
  >
    <svg
      v-if="checked"
      viewBox="0 0 16 16"
      fill="none"
      class="w-3 h-3 stroke-check"
    >
      <path
        d="M3.2 8.4L6.4 11.6L12.8 4.8"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      />
    </svg>
  </button>
</template>

<style scoped>
.stroke-check path {
  stroke-dasharray: 18;
  stroke-dashoffset: 0;
  animation: strokeIn 180ms cubic-bezier(0.22, 1, 0.36, 1) forwards;
}
@keyframes strokeIn {
  from { stroke-dashoffset: 18; }
  to { stroke-dashoffset: 0; }
}
</style>
