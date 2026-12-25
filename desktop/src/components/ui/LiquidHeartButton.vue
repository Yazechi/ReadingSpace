<script setup lang="ts">
import { Heart } from "lucide-vue-next";
import { ref } from "vue";

const props = withDefaults(
  defineProps<{
    active: boolean;
    size?: "sm" | "md";
  }>(),
  { size: "md" }
);

const emit = defineEmits<{
  (e: "toggle"): void;
}>();

const bursting = ref(false);
let timer: number | undefined;

function handleClick() {
  if (!props.active) {
    bursting.value = true;
    clearTimeout(timer);
    timer = window.setTimeout(() => {
      bursting.value = false;
    }, 460);
  }
  emit("toggle");
}
</script>

<template>
  <button
    type="button"
    @click.stop="handleClick"
    :aria-pressed="active"
    :title="active ? 'Remove from favorites' : 'Add to favorites'"
    :class="[
      size === 'sm' ? 'h-7 w-7' : 'h-8.5 w-8.5',
      active
        ? 'border-[var(--accent-primary)]/45 bg-[var(--accent-primary)]/12 text-[var(--accent-primary)]'
        : 'border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:border-[var(--border-strong)]',
    ]"
    class="relative inline-flex items-center justify-center rounded-lg border overflow-visible transition-colors duration-150 btn-momentum"
  >
    <span
      v-if="bursting"
      aria-hidden="true"
      class="absolute inset-0 rounded-lg border border-[var(--accent-primary)] animate-liquid-ring pointer-events-none"
    />
    <Heart
      :class="[
        size === 'sm' ? 'w-3.5 h-3.5' : 'w-4 h-4',
        active ? 'fill-[var(--accent-primary)] text-[var(--accent-primary)]' : '',
        bursting ? 'animate-liquid-pop' : '',
      ]"
      class="transition-transform duration-150"
    />
  </button>
</template>

<style scoped>
@keyframes liquidPop {
  0% { transform: scale(0.7); }
  45% { transform: scale(1.28); }
  75% { transform: scale(0.92); }
  100% { transform: scale(1); }
}
@keyframes liquidRing {
  0% { transform: scale(0.85); opacity: 0.75; }
  100% { transform: scale(1.55); opacity: 0; }
}
.animate-liquid-pop {
  animation: liquidPop 420ms cubic-bezier(0.22, 1, 0.36, 1);
}
.animate-liquid-ring {
  animation: liquidRing 450ms cubic-bezier(0.22, 1, 0.36, 1) forwards;
}
</style>
