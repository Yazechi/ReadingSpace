<script setup lang="ts">
import { ImageOff, RotateCcw } from "lucide-vue-next";
import { computed, ref, watch } from "vue";
import { useAppStore } from "../../stores/app";

const props = withDefaults(
  defineProps<{
    src?: string;
    referer?: string;
    alt?: string;
    imgClass?: string;
    showRetry?: boolean;
    eager?: boolean;
    autoHeight?: boolean;
    maxWidth?: number;
  }>(),
  {
    src: "",
    referer: "",
    alt: "",
    imgClass: "w-full h-full object-cover",
    showRetry: false,
    eager: false,
    autoHeight: false,
    maxWidth: 0,
  }
);

const emit = defineEmits<{
  (e: "loaded", dims: { width: number; height: number }): void;
  (e: "error"): void;
}>();

const store = useAppStore();
const loaded = ref(false);
const failed = ref(false);
const retryCount = ref(0);

const resolvedUrl = computed(() => {
  if (!props.src) return "";
  const widthHint = props.maxWidth > 0 ? props.maxWidth : props.autoHeight ? 900 : 360;
  const base = store.proxiedImageUrl(props.src, props.referer, widthHint);
  if (retryCount.value > 0 && !base.startsWith("data:") && !base.startsWith("blob:")) {
    const sep = base.includes("?") ? "&" : "?";
    return `${base}${sep}rs_retry=${retryCount.value}`;
  }
  return base;
});

const monogram = computed(() => {
  const words = (props.alt || "KT").trim().split(/\s+/).filter(Boolean);
  if (words.length === 0) return "KT";
  if (words.length === 1) return words[0].slice(0, 2).toUpperCase();
  return `${words[0][0]}${words[1][0]}`.toUpperCase();
});

watch(
  () => [props.src, store.imageProxyPort, store.settings.dataSaver],
  () => {
    loaded.value = false;
    failed.value = false;
    retryCount.value = 0;
  }
);

function handleLoad(ev: Event) {
  loaded.value = true;
  failed.value = false;
  const img = ev.target as HTMLImageElement | null;
  if (img) {
    emit("loaded", { width: img.naturalWidth, height: img.naturalHeight });
  }
}

function handleError() {
  // Automatic one-shot retry for flaky CDNs before showing error state
  if (retryCount.value < 1 && props.src) {
    retryCount.value += 1;
    return;
  }
  loaded.value = false;
  failed.value = true;
  emit("error");
}

function retry() {
  failed.value = false;
  loaded.value = false;
  retryCount.value += 1;
}
</script>

<template>
  <div
    class="relative w-full overflow-hidden bg-[var(--bg-subtle)]"
    :class="autoHeight ? (loaded ? 'min-h-0' : failed ? 'min-h-[160px]' : 'min-h-[320px]') : 'h-full'"
  >
    <div
      v-if="resolvedUrl && !loaded && !failed"
      aria-hidden="true"
      class="absolute inset-0 skeleton-shimmer"
    />

    <img
      v-if="resolvedUrl && !failed"
      :src="resolvedUrl"
      :alt="alt"
      :loading="autoHeight || eager ? 'eager' : 'lazy'"
      decoding="async"
      referrerpolicy="no-referrer"
      @load="handleLoad"
      @error="handleError"
      :class="[imgClass, loaded ? 'opacity-100' : 'opacity-0']"
      class="transition-opacity duration-200 ease-out"
    />

    <div
      v-else
      class="inset-0 flex flex-col items-center justify-center gap-2 p-3 text-center bg-[var(--bg-surface)] text-[var(--text-muted)]"
      :class="autoHeight ? 'py-10 min-h-[160px]' : 'absolute'"
    >
      <template v-if="showRetry && src">
        <ImageOff class="w-5 h-5 opacity-60" />
        <p class="text-[11px] font-medium text-[var(--text-secondary)]">Image failed to load</p>
        <button
          type="button"
          @click.stop="retry"
          class="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md text-[11px] font-medium border border-[var(--border-hairline)] bg-[var(--bg-elevated)] text-[var(--text-primary)] hover:border-[var(--border-strong)] btn-momentum"
        >
          <RotateCcw class="w-3 h-3" /> Retry
        </button>
      </template>
      <template v-else>
        <span class="font-mono text-sm font-semibold tracking-wider text-[var(--text-secondary)]/70">
          {{ monogram }}
        </span>
        <span v-if="alt" class="text-[10px] leading-tight line-clamp-2 max-w-[110px] opacity-70">
          {{ alt }}
        </span>
      </template>
    </div>
  </div>
</template>
