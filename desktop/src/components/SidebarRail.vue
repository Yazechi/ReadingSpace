<script setup lang="ts">
import {
  BarChart3,
  BookOpen,
  Clock,
  Compass,
  Download,
  EyeOff,
  Palette,
  PanelLeftClose,
  PanelLeftOpen,
  Settings,
} from "lucide-vue-next";
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import { useAppStore } from "../stores/app";
import type { AppTheme, TabId } from "../types";

defineProps<{
  activeTab: TabId;
}>();

const emit = defineEmits<{
  (e: "update:activeTab", tab: TabId): void;
}>();

const store = useAppStore();
const collapsed = ref(false);
const themeMenuOpen = ref(false);
const themeWrapRef = ref<HTMLElement | null>(null);

const navItems: {
  id: TabId;
  label: string;
  shortcut: string;
  icon: typeof BookOpen;
}[] = [
  { id: "library", label: "Library", shortcut: "Ctrl+1", icon: BookOpen },
  { id: "updates", label: "Updates", shortcut: "Ctrl+2", icon: Clock },
  { id: "browse", label: "Browse", shortcut: "Ctrl+3", icon: Compass },
  { id: "downloads", label: "Downloads", shortcut: "Ctrl+4", icon: Download },
  { id: "stats", label: "Stats", shortcut: "Ctrl+5", icon: BarChart3 },
  { id: "settings", label: "Settings", shortcut: "Ctrl+6", icon: Settings },
];

const themes: { id: AppTheme; label: string; swatch: string; ink: string }[] = [
  { id: "obsidian", label: "Archival Obsidian", swatch: "#090A0D", ink: "#F4F5F7" },
  { id: "daylight", label: "Studio Daylight", swatch: "#F5F6F8", ink: "#111318" },
  { id: "dusk-slate", label: "Dusk Slate", swatch: "#14171F", ink: "#E6E9EF" },
  { id: "warm-paper", label: "Warm Paper", swatch: "#F4EFE6", ink: "#2C2620" },
];

const activeDownloadCount = computed(
  () =>
    store.downloads.filter(
      (d) => d.status === "downloading" || d.status === "queued"
    ).length
);

const totalUnread = computed(() =>
  store.library.series.reduce((sum, s) => sum + (s.unreadCount || 0), 0)
);

function selectTheme(id: AppTheme) {
  store.applyTheme(id);
  store.persistSettings();
  themeMenuOpen.value = false;
  const t = themes.find((x) => x.id === id);
  if (t) store.showToast(`Theme: ${t.label}`, "info");
}

function toggleIncognito() {
  store.settings.incognito = !store.settings.incognito;
  store.persistSettings();
  store.showToast(
    store.settings.incognito
      ? "Incognito enabled — progress will not be recorded"
      : "Incognito disabled",
    "info"
  );
}

function handleOutsideClick(e: MouseEvent) {
  if (
    themeMenuOpen.value &&
    themeWrapRef.value &&
    !themeWrapRef.value.contains(e.target as Node)
  ) {
    themeMenuOpen.value = false;
  }
}

onMounted(() => document.addEventListener("mousedown", handleOutsideClick));
onBeforeUnmount(() => document.removeEventListener("mousedown", handleOutsideClick));
</script>

<template>
  <aside
    :class="collapsed ? 'w-[60px]' : 'w-[220px]'"
    class="relative flex flex-col justify-between border-r border-[var(--border-hairline)] bg-[var(--bg-surface)] transition-[width] duration-200 ease-[cubic-bezier(0.22,1,0.36,1)] select-none shrink-0 z-20"
  >
    <div>
      <!-- Brand header -->
      <div
        class="flex items-center h-14 border-b border-[var(--border-hairline)]"
        :class="collapsed ? 'justify-center px-2' : 'justify-between px-3.5'"
      >
        <div
          v-if="!collapsed"
          class="flex items-center gap-2.5 min-w-0"
        >
          <!-- Geometric open-book brand mark -->
          <svg
            viewBox="0 0 24 24"
            fill="none"
            class="w-5 h-5 shrink-0 text-[var(--accent-primary)]"
            aria-hidden="true"
          >
            <path
              d="M3 6.2C3 5.54 3.54 5 4.2 5H9.6C10.93 5 12 6.07 12 7.4V19.2C11.4 18.45 10.48 18 9.45 18H4.2C3.54 18 3 17.46 3 16.8V6.2Z"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linejoin="round"
            />
            <path
              d="M21 6.2C21 5.54 20.46 5 19.8 5H14.4C13.07 5 12 6.07 12 7.4V19.2C12.6 18.45 13.52 18 14.55 18H19.8C20.46 18 21 17.46 21 16.8V6.2Z"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linejoin="round"
            />
            <path d="M16 5V10.5L17.6 9.3L19.2 10.5V5" fill="currentColor" />
          </svg>
          <span class="font-semibold tracking-tight text-[13.5px] text-[var(--text-primary)] truncate">
            ReadingSpace
          </span>
        </div>

        <button
          type="button"
          @click="collapsed = !collapsed"
          class="p-1.5 rounded-md text-[var(--text-muted)] hover:bg-[var(--bg-elevated)] hover:text-[var(--text-primary)] btn-momentum"
          :title="collapsed ? 'Expand sidebar' : 'Collapse sidebar'"
        >
          <PanelLeftOpen v-if="collapsed" class="w-4 h-4" />
          <PanelLeftClose v-else class="w-4 h-4" />
        </button>
      </div>

      <!-- Primary Navigation -->
      <nav class="p-2 space-y-0.5" aria-label="Primary navigation">
        <button
          v-for="item in navItems"
          :key="item.id"
          type="button"
          @click="emit('update:activeTab', item.id)"
          :title="collapsed ? `${item.label} (${item.shortcut})` : undefined"
          :class="[
            collapsed ? 'justify-center px-0' : 'justify-between px-2.5',
            activeTab === item.id
              ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)]'
              : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/55 hover:text-[var(--text-primary)]',
          ]"
          class="group w-full h-9 flex items-center rounded-md text-[13px] font-medium btn-momentum relative"
        >
          <span class="flex items-center gap-2.5 min-w-0">
            <component
              :is="item.icon"
              class="w-4 h-4 shrink-0"
              :class="activeTab === item.id ? 'text-[var(--accent-primary)]' : 'text-[var(--text-muted)] group-hover:text-[var(--text-secondary)]'"
            />
            <span v-if="!collapsed" class="truncate">{{ item.label }}</span>
          </span>

          <template v-if="!collapsed">
            <span
              v-if="item.id === 'downloads' && activeDownloadCount > 0"
              class="font-mono text-[10px] px-1.5 py-0.5 rounded bg-[var(--accent-primary)]/15 text-[var(--accent-primary)] tabular-nums"
            >
              {{ activeDownloadCount }}
            </span>
            <span
              v-else-if="item.id === 'library' && totalUnread > 0"
              class="font-mono text-[10px] text-[var(--text-muted)] tabular-nums"
            >
              {{ totalUnread }}
            </span>
            <span
              v-else
              class="font-mono text-[10px] text-[var(--text-muted)] opacity-0 group-hover:opacity-75 transition-opacity"
            >
              {{ item.shortcut.replace('Ctrl+', '^') }}
            </span>
          </template>
          <span
            v-else-if="item.id === 'downloads' && activeDownloadCount > 0"
            class="absolute top-1.5 right-2 h-1.5 w-1.5 rounded-full bg-[var(--accent-primary)]"
          />
        </button>
      </nav>
    </div>

    <!-- Bottom Cluster -->
    <div class="p-2 border-t border-[var(--border-hairline)] space-y-0.5">
      <button
        type="button"
        @click="toggleIncognito"
        :title="store.settings.incognito ? 'Incognito active' : 'Toggle Incognito mode'"
        :class="[
          collapsed ? 'justify-center px-0' : 'justify-between px-2.5',
          store.settings.incognito
            ? 'text-[var(--accent-primary)] bg-[var(--accent-primary)]/10'
            : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60 hover:text-[var(--text-primary)]',
        ]"
        class="w-full h-9 flex items-center rounded-md text-[12.5px] font-medium btn-momentum"
      >
        <span class="flex items-center gap-2.5 min-w-0">
          <EyeOff class="w-4 h-4 shrink-0" />
          <span v-if="!collapsed" class="truncate">Incognito</span>
        </span>
        <span
          v-if="!collapsed"
          class="font-mono text-[10px] uppercase"
          :class="store.settings.incognito ? 'text-[var(--accent-primary)]' : 'text-[var(--text-muted)]'"
        >
          {{ store.settings.incognito ? 'On' : 'Off' }}
        </span>
      </button>

      <!-- Theme Switcher Popover -->
      <div ref="themeWrapRef" class="relative">
        <button
          type="button"
          @click="themeMenuOpen = !themeMenuOpen"
          :class="collapsed ? 'justify-center px-0' : 'justify-between px-2.5'"
          class="w-full h-9 flex items-center rounded-md text-[12.5px] font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60 hover:text-[var(--text-primary)] btn-momentum"
          title="Switch theme"
        >
          <span class="flex items-center gap-2.5 min-w-0">
            <Palette class="w-4 h-4 shrink-0 text-[var(--text-muted)]" />
            <span v-if="!collapsed" class="truncate capitalize">
              {{ store.settings.theme.replace('-', ' ') }}
            </span>
          </span>
        </button>

        <div
          v-if="themeMenuOpen"
          class="absolute bottom-full mb-1.5 w-52 p-1.5 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-strong)] z-50 dropdown-morph-bottom"
          :class="collapsed ? 'left-full ml-2 bottom-0 mb-0' : 'left-0'"
          :style="{ boxShadow: 'var(--shadow-popover)' }"
        >
          <p class="px-2 py-1 text-[11px] font-medium text-[var(--text-muted)]">
            Appearance
          </p>
          <button
            v-for="t in themes"
            :key="t.id"
            type="button"
            @click="selectTheme(t.id)"
            class="w-full flex items-center justify-between px-2 py-1.5 rounded-md text-xs font-medium transition-colors"
            :class="
              store.settings.theme === t.id
                ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)]'
                : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60 hover:text-[var(--text-primary)]'
            "
          >
            <span class="flex items-center gap-2">
              <span
                class="w-3.5 h-3.5 rounded-[4px] border border-white/15 shrink-0"
                :style="{ backgroundColor: t.swatch }"
              />
              <span>{{ t.label }}</span>
            </span>
            <span
              v-if="store.settings.theme === t.id"
              class="font-mono text-[10px] text-[var(--accent-primary)]"
            >
              Active
            </span>
          </button>
        </div>
      </div>
    </div>
  </aside>
</template>
