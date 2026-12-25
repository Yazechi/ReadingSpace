<script setup lang="ts">
import { ref, watch } from "vue";

const props = withDefaults(
  defineProps<{
    modelValue: boolean;
    disabled?: boolean;
    label?: string;
    accent?: "primary" | "novel";
  }>(),
  { disabled: false, accent: "primary" }
);

const emit = defineEmits<{
  (e: "update:modelValue", value: boolean): void;
}>();

const squashing = ref(false);
let timer: number | undefined;

watch(
  () => props.modelValue,
  () => {
    squashing.value = true;
    clearTimeout(timer);
    timer = window.setTimeout(() => {
      squashing.value = false;
    }, 180);
  }
);

function toggle() {
  if (props.disabled) return;
  emit("update:modelValue", !props.modelValue);
}
</script>

<template>
  <button
    type="button"
    role="switch"
    :aria-checked="modelValue"
    :aria-label="label || 'Toggle setting'"
    :disabled="disabled"
    @click="toggle"
    class="relative inline-flex h-[22px] w-[38px] shrink-0 items-center rounded-full border transition-colors duration-180 focus:outline-none focus-visible:ring-2 focus-visible:ring-[var(--accent-primary)]/50 disabled:opacity-45 disabled:cursor-not-allowed"
    :class="
      modelValue
        ? accent === 'novel'
          ? 'bg-[var(--accent-novel)] border-[var(--accent-novel)]'
          : 'bg-[var(--accent-primary)] border-[var(--accent-primary)]'
        : 'bg-[var(--bg-elevated)] border-[var(--border-strong)]'
    "
  >
    <span
      class="inline-block h-[16px] rounded-full bg-white shadow-sm transition-all duration-200 ease-[cubic-bezier(0.22,1,0.36,1)]"
      :class="[
        squashing ? 'w-[21px]' : 'w-[16px]',
        modelValue
          ? squashing
            ? 'translate-x-[14px]'
            : 'translate-x-[19px]'
          : 'translate-x-[2px]',
      ]"
    />
  </button>
</template>
