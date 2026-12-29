<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from "vue";

const props = withDefaults(
  defineProps<{
    open: boolean;
    origin?: "top-right" | "top-left" | "bottom-left" | "bottom-right" | "left-bottom";
    widthClass?: string;
  }>(),
  {
    origin: "top-right",
    widthClass: "w-56",
  }
);

const emit = defineEmits<{
  (e: "close"): void;
}>();

const rootRef = ref<HTMLElement | null>(null);

const positionClass: Record<string, string> = {
  "top-right": "right-0 top-full mt-1.5 origin-top-right",
  "top-left": "left-0 top-full mt-1.5 origin-top-left",
  "bottom-left": "left-0 bottom-full mb-1.5 origin-bottom-left",
  "bottom-right": "right-0 bottom-full mb-1.5 origin-bottom-right",
  "left-bottom": "left-full bottom-0 ml-2 origin-bottom-left",
};

function handleDocClick(e: MouseEvent) {
  if (!props.open) return;
  if (rootRef.value && !rootRef.value.contains(e.target as Node)) {
    emit("close");
  }
}

function handleKey(e: KeyboardEvent) {
  if (props.open && e.key === "Escape") emit("close");
}

onMounted(() => {
  document.addEventListener("mousedown", handleDocClick);
  window.addEventListener("keydown", handleKey);
});

onBeforeUnmount(() => {
  document.removeEventListener("mousedown", handleDocClick);
  window.removeEventListener("keydown", handleKey);
});
</script>

<template>
  <div ref="rootRef" class="relative inline-flex">
    <slot name="trigger" />
    <div
      v-if="open"
      class="absolute z-40 rounded-lg border border-[var(--border-strong)] bg-[var(--bg-surface)] dropdown-morph"
      :class="[positionClass[origin], widthClass]"
      :style="{ boxShadow: 'var(--shadow-popover)' }"
    >
      <slot />
    </div>
  </div>
</template>
