<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";

export interface PillOption {
  value: string;
  label: string;
  count?: number;
}

const props = withDefaults(
  defineProps<{
    modelValue: string;
    options: PillOption[];
    size?: "sm" | "md";
  }>(),
  { size: "sm" }
);

const emit = defineEmits<{
  (e: "update:modelValue", value: string): void;
}>();

const containerRef = ref<HTMLElement | null>(null);
const buttonRefs = ref<Record<string, HTMLButtonElement | null>>({});
const pillX = ref(0);
const pillW = ref(0);
const ready = ref(false);

let ro: ResizeObserver | null = null;

function setBtnRef(val: string, el: unknown) {
  buttonRefs.value[val] = el instanceof HTMLButtonElement ? el : null;
}

function measure() {
  const btn = buttonRefs.value[props.modelValue];
  const container = containerRef.value;
  if (!btn || !container) return;
  pillX.value = btn.offsetLeft;
  pillW.value = btn.offsetWidth;
  if (!ready.value) {
    requestAnimationFrame(() => {
      ready.value = true;
    });
  }
}

watch(
  () => [props.modelValue, props.options],
  async () => {
    await nextTick();
    measure();
  },
  { deep: true }
);

onMounted(() => {
  nextTick(measure);
  if (typeof ResizeObserver !== "undefined" && containerRef.value) {
    ro = new ResizeObserver(() => measure());
    ro.observe(containerRef.value);
  }
});

onBeforeUnmount(() => {
  ro?.disconnect();
});
</script>

<template>
  <div
    ref="containerRef"
    role="tablist"
    class="relative inline-flex items-center p-0.5 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-hairline)] select-none"
  >
    <span
      aria-hidden="true"
      class="absolute top-0.5 bottom-0.5 left-0 rounded-[6px] bg-[var(--bg-elevated)] border border-[var(--border-hairline)] pointer-events-none"
      :class="ready ? 'transition-[transform,width] duration-250 ease-[cubic-bezier(0.22,1,0.36,1)]' : ''"
      :style="{
        width: `${pillW}px`,
        transform: `translateX(${pillX}px)`,
        opacity: pillW > 0 ? 1 : 0,
      }"
    />

    <button
      v-for="opt in options"
      :key="opt.value"
      :ref="(el) => setBtnRef(opt.value, el)"
      type="button"
      role="tab"
      :aria-selected="modelValue === opt.value"
      @click="emit('update:modelValue', opt.value)"
      :class="[
        size === 'sm' ? 'px-2.5 py-1 text-xs' : 'px-3.5 py-1.5 text-[13px]',
        modelValue === opt.value
          ? 'text-[var(--text-primary)]'
          : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]',
      ]"
      class="relative z-10 inline-flex items-center gap-1.5 font-medium rounded-[6px] whitespace-nowrap transition-colors duration-150 focus:outline-none focus-visible:ring-1 focus-visible:ring-[var(--accent-primary)]"
    >
      <span>{{ opt.label }}</span>
      <span
        v-if="typeof opt.count === 'number'"
        class="font-mono text-[10px] opacity-65 tabular-nums"
      >
        {{ opt.count }}
      </span>
    </button>
  </div>
</template>
