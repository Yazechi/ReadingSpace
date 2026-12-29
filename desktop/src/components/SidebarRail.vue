<script setup lang="ts">
import {
  BarChart3,
  BookOpen,
  Check,
  Clock,
  Compass,
  Download,
  Eye,
  EyeOff,
  Palette,
  PanelLeftClose,
  PanelLeftOpen,
  Settings,
} from "lucide-vue-next";
import { computed, ref } from "vue";
import { useAppStore } from "../stores/app";
import type { AppTheme, TabId } from "../types";
import OriginMenu from "./ui/OriginMenu.vue";

defineProps<{
  activeTab: TabId;
}>();

const emit = defineEmits<{
  (e: "update:activeTab", tab: TabId): void;
}>();

const store = useAppStore();
const collapsed = ref(false);
const themeOpen = ref(false);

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

const themes: { id: AppTheme; label: string; swatch: string; ring: string }[] = [
  { id: "obsidian", label: "Archival Obsidian", swatch: "#0b0c10", ring: "#e04f54" },
  { id: "daylight", label: "Studio Daylight", swatch: "#f6f7f9", ring: "#111318" },
  { id: "dusk-slate", label: "Dusk Slate", swatch: "#14171f", ring: "#5c7cfa" },
  { id: "warm-paper", label: "Warm Paper", swatch: "#f4efe6", ring: "#c93b40" },
];

const currentThemeLabel = computed(
  () => themes.find((t) => t.id === store.settings.theme)?.label || "Archival Obsidian"
);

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
  themeOpen.value = false;
}
</script>

<template>
  <aside
    :class="collapsed ? 'w-[58px]' : 'w-[212px]'"
    class="flex flex-col justify-between bg-[var(--bg-rail)] border-r border-[var(--border-hairline)] transition-[width] duration-200 ease-[cubic-bezier(0.22,1,0.36,1)] select-none shrink-0"
  >
    <div>
      <!-- Brand Header -->
      <div
        class="h-14 flex items-center border-b border-[var(--border-hairline)]"
        :class="collapsed ? 'justify-center px-2' : 'justify-between px-4'"
      >
        <div v-if="!collapsed" class="flex items-center gap-2.5 min-w-0">
          <svg
            viewBox="0 0 24 24"
            class="w-[18px] h-[18px] text-[var(--accent-primary)] shrink-0"
            fill="none"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M2 5.5A2.5 2.5 0 0 1 4.5 3H12v17H4.5A2.5 2.5 0 0 0 2 22V5.5Z" />
            <path d="M22 5.5A2.5 2.5 0 0 0 19.5 3H12v17h7.5a2.5 2.5 0 0 1 2.5 2V5.5Z" />
          </svg>
          <span class="text-[13.5px] font-semibold tracking-[-0.02em] text-[var(--text-primary)] truncate">
            ReadingSpace
          </span>
        </div>

        <button
          type="button"
          @click="collapsed = !collapsed"
          class="p-1.5 rounded-md text-[var(--text-muted)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)] btn-momentum"
          :title="collapsed ? 'Expand sidebar' : 'Collapse sidebar'"
        >
          <Transition name="icon-swap" mode="out-in">
            <PanelLeftOpen v-if="collapsed" key="open" class="w-4 h-4" />
            <PanelLeftClose v-else key="close" class="w-4 h-4" />
          </Transition>
        </button>
      </div>

      <!-- Navigation Links -->
      <nav class="p-2.5 space-y-0.5">
        <button
          v-for="item in navItems"
          :key="item.id"
          type="button"
          @click="emit('update:activeTab', item.id)"
          :title="`${item.label} (${item.shortcut})`"
          :class="[
            collapsed ? 'justify-center px-0' : 'px-2.5 gap-2.5',
            activeTab === item.id
              ? 'bg-[var(--bg-elevated)]/90 text-[var(--text-primary)] font-medium'
              : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]/45',
          ]"
          class="relative w-full h-9 flex items-center rounded-lg text-[13px] btn-momentum focus:outline-none"
        >
          <span
            v-if="activeTab === item.id && !collapsed"
            class="absolute left-0 top-1/2 -translate-y-1/2 w-[2.5px] h-4 rounded-r bg-[var(--accent-primary)]"
          />
          <component
            :is="item.icon"
            class="w-[16px] h-[16px] shrink-0"
            :class="activeTab === item.id ? 'text-[var(--text-primary)]' : 'text-[var(--text-muted)]'"
          />
          <span v-if="!collapsed" class="flex-1 text-left truncate">{{ item.label }}</span>

          <span
            v-if="!collapsed && item.id === 'library' && totalUnread > 0"
            :key="totalUnread"
            class="number-pop font-mono text-[10.5px] px-1.5 py-0.5 rounded bg-[var(--bg-canvas)] text-[var(--text-secondary)]"
          >
            {{ totalUnread > 99 ? '99+' : totalUnread }}
          </span>
          <span
            v-if="!collapsed && item.id === 'downloads' && activeDownloadCount > 0"
            :key="activeDownloadCount"
            class="number-pop font-mono text-[10.5px] px-1.5 py-0.5 rounded bg-[var(--accent-primary)]/15 text-[var(--accent-primary)]"
          >
            {{ activeDownloadCount }}
          </span>
        </button>
      </nav>
    </div>

    <!-- Bottom Utility Cluster -->
    <div class="p-2.5 border-t border-[var(--border-hairline)] space-y-1">
      <button
        type="button"
        @click="store.settings.incognito = !store.settings.incognito; store.persistSettings()"
        :title="store.settings.incognito ? 'Incognito active (history paused)' : 'Turn on Incognito mode'"
        :class="[
          collapsed ? 'justify-center px-0' : 'px-2.5 gap-2.5',
          store.settings.incognito
            ? 'bg-[var(--accent-primary)]/12 text-[var(--accent-primary)]'
            : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]/45',
        ]"
        class="w-full h-9 flex items-center rounded-lg text-[12.5px] btn-momentum"
      >
        <Transition name="icon-swap" mode="out-in">
          <EyeOff v-if="store.settings.incognito" key="off" class="w-4 h-4 shrink-0" />
          <Eye v-else key="on" class="w-4 h-4 shrink-0" />
        </Transition>
        <span v-if="!collapsed" class="flex-1 text-left truncate">
          {{ store.settings.incognito ? 'Incognito On' : 'Incognito' }}
        </span>
      </button>

      <OriginMenu
        :open="themeOpen"
        :origin="collapsed ? 'left-bottom' : 'bottom-left'"
        width-class="w-52"
        class="w-full"
        @close="themeOpen = false"
      >
        <template #trigger>
          <button
            type="button"
            @click="themeOpen = !themeOpen"
            :title="`Theme: ${currentThemeLabel}`"
            :class="collapsed ? 'justify-center px-0' : 'px-2.5 gap-2.5'"
            class="w-full h-9 flex items-center rounded-lg text-[12.5px] text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-elevated)]/45 btn-momentum"
          >
            <Palette class="w-4 h-4 shrink-0 text-[var(--text-muted)]" />
            <span v-if="!collapsed" class="flex-1 text-left truncate">{{ currentThemeLabel }}</span>
          </button>
        </template>

        <div class="p-1.5 space-y-0.5">
          <button
            v-for="t in themes"
            :key="t.id"
            type="button"
            @click="selectTheme(t.id)"
            class="w-full flex items-center justify-between gap-2 px-2.5 py-2 rounded-md text-xs transition-colors"
            :class="
              store.settings.theme === t.id
                ? 'bg-[var(--bg-elevated)] text-[var(--text-primary)] font-medium'
                : 'text-[var(--text-secondary)] hover:bg-[var(--bg-elevated)]/60 hover:text-[var(--text-primary)]'
            "
          >
            <span class="flex items-center gap-2.5 min-w-0">
              <span
                class="w-3.5 h-3.5 rounded-full border border-[var(--border-strong)] shrink-0"
                :style="{ backgroundColor: t.swatch, boxShadow: `inset 0 0 0 2px ${t.swatch}, 0 0 0 1px ${t.ring}40` }"
              />
              <span class="truncate">{{ t.label }}</span>
            </span>
            <Check v-if="store.settings.theme === t.id" class="w-3.5 h-3.5 text-[var(--accent-primary)] shrink-0" />
          </button>
        </div>
      </OriginMenu>
    </div>
  </aside>
</template>
