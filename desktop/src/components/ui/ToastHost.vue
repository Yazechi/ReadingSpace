<script setup lang="ts">
import { AlertCircle, CheckCircle2, Info, X } from "lucide-vue-next";
import { useAppStore } from "../../stores/app";
import type { ToastItem } from "../../types";

const store = useAppStore();

function triggerAction(toast: ToastItem) {
  toast.onAction?.();
  store.dismissToast(toast.id);
}
</script>

<template>
  <div
    class="fixed bottom-5 right-5 z-[70] flex flex-col gap-2 pointer-events-none max-w-sm w-full items-end"
    aria-live="polite"
  >
    <TransitionGroup name="toast-slide">
      <div
        v-for="t in store.toasts"
        :key="t.id"
        class="pointer-events-auto flex items-center gap-2.5 px-3.5 py-2.5 rounded-lg bg-[var(--bg-elevated)] border border-[var(--border-strong)] text-[13px] text-[var(--text-primary)] max-w-full"
        :style="{ boxShadow: 'var(--shadow-popover)' }"
      >
        <CheckCircle2
          v-if="t.type === 'success'"
          class="w-4 h-4 shrink-0 text-[var(--accent-success)]"
        />
        <AlertCircle
          v-else-if="t.type === 'error'"
          class="w-4 h-4 shrink-0 text-[var(--accent-primary)]"
        />
        <Info
          v-else
          class="w-4 h-4 shrink-0 text-[var(--text-secondary)]"
        />

        <span class="leading-snug flex-1 min-w-0 break-words text-xs font-medium">
          {{ t.message }}
        </span>

        <button
          v-if="t.actionLabel"
          type="button"
          @click="triggerAction(t)"
          class="shrink-0 px-2 py-0.5 rounded text-xs font-semibold text-[var(--accent-primary)] hover:bg-[var(--accent-primary)]/10 transition-colors btn-momentum"
        >
          {{ t.actionLabel }}
        </button>

        <button
          type="button"
          @click="store.dismissToast(t.id)"
          aria-label="Dismiss notification"
          class="shrink-0 p-0.5 rounded text-[var(--text-muted)] hover:text-[var(--text-primary)] transition-colors"
        >
          <X class="w-3.5 h-3.5" />
        </button>
      </div>
    </TransitionGroup>
  </div>
</template>

<style scoped>
.toast-slide-enter-active,
.toast-slide-leave-active {
  transition:
    opacity 180ms cubic-bezier(0.22, 1, 0.36, 1),
    transform 220ms cubic-bezier(0.22, 1, 0.36, 1);
}
.toast-slide-enter-from {
  opacity: 0;
  transform: translateY(10px) scale(0.96);
}
.toast-slide-leave-to {
  opacity: 0;
  transform: translateX(18px) scale(0.96);
}
</style>
