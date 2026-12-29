<script setup lang="ts">
import type { Series } from "../../types";
import ProxiedImage from "./ProxiedImage.vue";

defineProps<{
  name: string;
  items: Series[];
  active: boolean;
}>();

const emit = defineEmits<{
  (e: "select"): void;
}>();
</script>

<template>
  <button
    type="button"
    @click="emit('select')"
    class="group flex flex-col items-start gap-2.5 shrink-0 w-[132px] p-2 rounded-lg text-left transition-colors focus:outline-none"
    :class="
      active
        ? 'bg-[var(--bg-elevated)] ring-1 ring-[var(--border-strong)]'
        : 'hover:bg-[var(--bg-surface)]/80'
    "
  >
    <!-- Fanned 3-Cover Card Stack -->
    <div class="relative w-full h-[88px] flex items-center justify-center">
      <!-- Back Left -->
      <div
        v-if="items[2]"
        class="absolute w-[54px] aspect-[2/3] rounded-[4px] overflow-hidden border border-[var(--border-hairline)] bg-[var(--bg-surface)] shadow-md transition-transform duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] -translate-x-2 translate-y-1 scale-90 opacity-65 group-hover:-translate-x-7 group-hover:-translate-y-0.5 group-hover:-rotate-8 group-hover:opacity-95"
      >
        <ProxiedImage :src="items[2].coverUrl" :referer="items[2].referer" :alt="items[2].title" />
      </div>

      <!-- Back Right -->
      <div
        v-if="items[1]"
        class="absolute w-[54px] aspect-[2/3] rounded-[4px] overflow-hidden border border-[var(--border-hairline)] bg-[var(--bg-surface)] shadow-md transition-transform duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] translate-x-2 translate-y-0.5 scale-95 opacity-80 group-hover:translate-x-7 group-hover:-translate-y-0.5 group-hover:rotate-8 group-hover:opacity-100"
      >
        <ProxiedImage :src="items[1].coverUrl" :referer="items[1].referer" :alt="items[1].title" />
      </div>

      <!-- Front Cover -->
      <div
        class="relative z-10 w-[56px] aspect-[2/3] rounded-[4px] overflow-hidden border border-[var(--border-strong)] bg-[var(--bg-surface)] shadow-lg transition-transform duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] group-hover:-translate-y-1.5 group-hover:scale-105"
      >
        <ProxiedImage
          v-if="items[0]"
          :src="items[0].coverUrl"
          :referer="items[0].referer"
          :alt="items[0].title"
        />
        <div v-else class="w-full h-full flex items-center justify-center text-[10px] font-mono text-[var(--text-muted)]">
          0
        </div>
      </div>
    </div>

    <div class="w-full flex items-baseline justify-between gap-2 px-0.5">
      <span
        class="text-[12px] font-medium truncate"
        :class="active ? 'text-[var(--text-primary)]' : 'text-[var(--text-secondary)] group-hover:text-[var(--text-primary)]'"
      >
        {{ name }}
      </span>
      <span :key="items.length" class="number-pop font-mono text-[10.5px] text-[var(--text-muted)] shrink-0">
        {{ items.length }}
      </span>
    </div>
  </button>
</template>
