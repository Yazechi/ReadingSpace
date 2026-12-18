<script setup lang="ts">
import { BookOpen, Compass, EyeOff, Palette, Settings, PanelLeftClose, PanelLeftOpen } from "lucide-vue-next";
import { ref } from "vue";
import { useAppStore } from "../stores/app";
import type { AppTheme } from "../types";

defineProps<{
  activeTab: "library" | "browse" | "settings";
}>();

const emit = defineEmits<{
  (e: "update:activeTab", tab: "library" | "browse" | "settings"): void;
}>();

const store = useAppStore();
const collapsed = ref(false);

const themes: { id: AppTheme; label: string }[] = [
  { id: "obsidian", label: "Obsidian" },
  { id: "daylight", label: "Daylight" },
  { id: "dusk-slate", label: "Dusk" },
  { id: "warm-paper", label: "Paper" },
];

function cycleTheme() {
  const idx = themes.findIndex((t) => t.id === store.settings.theme);
  const next = themes[(idx + 1) % themes.length];
  store.applyTheme(next.id);
  store.persistSettings();
  store.showToast(`Theme switched to ${next.label}`, "info");
}
</script>

<template>
  <aside
    :class="collapsed ? 'w-16' : 'w-56'"
    class="flex flex-col justify-between border-r border-[var(--border-hairline)] bg-[var(--bg-surface)] transition-all duration-200 select-none shrink-0"
  >
    <div>
      <div class="flex items-center justify-between h-14 px-4 border-b border-[var(--border-hairline)]">
        <span v-if="!collapsed" class="font-semibold tracking-tight text-sm text-[var(--text-primary)]">
          ReadingSpace
        </span>
        <button
          @click="collapsed = !collapsed"
          class="p-1.5 rounded-md text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)] hover:text-[var(--text-primary)] btn-momentum"
          title="Toggle sidebar"
        >
          <PanelLeftClose v-if="!collapsed" class="w-4 h-4" />
          <PanelLeftOpen v-else class="w-4 h-4" />
        </button>
      </div>

      <nav class="p-2 space-y-1">
        <button
          @click="emit('update:activeTab', 'library')"
          :class="activeTab === 'library' ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60'"
          class="w-full flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium btn-momentum"
        >
          <BookOpen class="w-4 h-4 shrink-0" />
          <span v-if="!collapsed">Library</span>
        </button>

        <button
          @click="emit('update:activeTab', 'browse')"
          :class="activeTab === 'browse' ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60'"
          class="w-full flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium btn-momentum"
        >
          <Compass class="w-4 h-4 shrink-0" />
          <span v-if="!collapsed">Browse</span>
        </button>

        <button
          @click="emit('update:activeTab', 'settings')"
          :class="activeTab === 'settings' ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60'"
          class="w-full flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium btn-momentum"
        >
          <Settings class="w-4 h-4 shrink-0" />
          <span v-if="!collapsed">Sync & Settings</span>
        </button>
      </nav>
    </div>

    <div class="p-2 border-t border-[var(--border-hairline)] space-y-1">
      <button
        @click="store.settings.incognito = !store.settings.incognito; store.persistSettings()"
        :class="store.settings.incognito ? 'text-[var(--accent-primary)] bg-[var(--accent-primary)]/10' : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]'"
        class="w-full flex items-center gap-3 px-3 py-2 rounded-lg text-sm btn-momentum"
        title="Incognito Mode"
      >
        <EyeOff class="w-4 h-4 shrink-0" />
        <span v-if="!collapsed">{{ store.settings.incognito ? 'Incognito On' : 'Incognito Off' }}</span>
      </button>

      <button
        @click="cycleTheme"
        class="w-full flex items-center gap-3 px-3 py-2 rounded-lg text-sm text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)] btn-momentum"
        title="Switch Theme"
      >
        <Palette class="w-4 h-4 shrink-0" />
        <span v-if="!collapsed" class="capitalize">{{ store.settings.theme.replace('-', ' ') }}</span>
      </button>
    </div>
  </aside>
</template>
