<script setup lang="ts">
import {
  CheckCircle2,
  Download,
  ExternalLink,
  FileArchive,
  HelpCircle,
  Loader2,
  RefreshCw,
  ShieldAlert,
  Upload,
  Wifi,
  WifiOff,
} from "lucide-vue-next";
import { openUrl } from "@tauri-apps/plugin-opener";
import { computed, onMounted, ref } from "vue";
import { isTauri, normalizeSourceStatus, useAppStore } from "../stores/app";
import type {
  AppTheme,
  MangaReaderMode,
  NovelFontFamily,
  NovelReaderMode,
  PeerDevice,
  SourceHealthStatus,
  SourceInfo,
} from "../types";
import ToggleSquash from "./ui/ToggleSquash.vue";

const store = useAppStore();

const themes: {
  id: AppTheme;
  label: string;
  desc: string;
  bg: string;
  surface: string;
  ink: string;
  accent: string;
}[] = [
  {
    id: "obsidian",
    label: "Archival Obsidian",
    desc: "Default dark ink",
    bg: "#090A0D",
    surface: "#111318",
    ink: "#F4F5F7",
    accent: "#E5484D",
  },
  {
    id: "daylight",
    label: "Studio Daylight",
    desc: "Architectural light",
    bg: "#F5F6F8",
    surface: "#FFFFFF",
    ink: "#111318",
    accent: "#DC353A",
  },
  {
    id: "dusk-slate",
    label: "Dusk Slate",
    desc: "Low-contrast twilight",
    bg: "#14171F",
    surface: "#1B1F29",
    ink: "#E6E9EF",
    accent: "#4C72FF",
  },
  {
    id: "warm-paper",
    label: "Warm Paper",
    desc: "Opt-in print tone",
    bg: "#F4EFE6",
    surface: "#FBF8F3",
    ink: "#2C2620",
    accent: "#C93B40",
  },
];

// Local file import
const localFilePath = ref("");
const importingLocal = ref(false);
const dragActive = ref(false);

// LAN Sync
const peers = ref<PeerDevice[]>([]);
const scanning = ref(false);
const syncingPeerId = ref<string | null>(null);

// Backup
const backupImportPath = ref("");
const exporting = ref(false);
const importingBackup = ref(false);

// Source health
const checkingSources = ref(false);
const clearingCache = ref(false);

function formatCacheSize(bytes: number): string {
  if (!bytes || bytes <= 0) return "0 B";
  const units = ["B", "KB", "MB", "GB"];
  let val = bytes;
  let i = 0;
  while (val >= 1024 && i < units.length - 1) {
    val /= 1024;
    i += 1;
  }
  return `${val.toFixed(i === 0 ? 0 : 1)} ${units[i]}`;
}

async function handleClearImageCache() {
  clearingCache.value = true;
  try {
    await store.clearImageCache();
  } finally {
    clearingCache.value = false;
  }
}

onMounted(() => {
  store.refreshImageCacheSize();
});

const lastSyncLabel = computed(() => {
  if (!store.lastSyncedAt) return "Never synced";
  const diffMin = Math.floor((Date.now() - store.lastSyncedAt) / 60000);
  if (diffMin < 1) return "Synced just now";
  if (diffMin < 60) return `Synced ${diffMin}m ago`;
  return `Synced ${new Date(store.lastSyncedAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}`;
});

function srcStatus(src: SourceInfo): SourceHealthStatus {
  return normalizeSourceStatus(src);
}

function statusLabel(st: SourceHealthStatus): string {
  switch (st) {
    case "online":
      return "Online";
    case "blocked":
      return "ISP Blocked";
    case "cloudflare":
      return "Cloudflare";
    case "offline":
      return "Offline";
    case "checking":
      return "Checking";
    default:
      return "Unchecked";
  }
}

async function setMangaMode(mode: MangaReaderMode) {
  store.settings.defaultMangaMode = mode;
  await store.persistSettings();
}

async function setNovelMode(mode: NovelReaderMode) {
  store.settings.defaultNovelMode = mode;
  await store.persistSettings();
}

async function setNovelFont(font: NovelFontFamily) {
  store.settings.defaultNovelFont = font;
  await store.persistSettings();
}

async function toggleDataSaver(val: boolean) {
  store.settings.dataSaver = val;
  await store.persistSettings();
}

async function toggleIncognito(val: boolean) {
  store.settings.incognito = val;
  await store.persistSettings();
}

async function checkAllSources() {
  checkingSources.value = true;
  try {
    await store.checkAllSourcesHealth();
  } finally {
    checkingSources.value = false;
  }
}

async function runLocalImport() {
  if (!localFilePath.value.trim()) return;
  importingLocal.value = true;
  try {
    const res = await store.importLocalFile(localFilePath.value);
    if (res) localFilePath.value = "";
  } finally {
    importingLocal.value = false;
  }
}

function handleFileInput(e: Event) {
  const input = e.target as HTMLInputElement;
  const file = input.files?.[0] as (File & { path?: string }) | undefined;
  if (file) {
    if (file.path) {
      localFilePath.value = file.path;
      runLocalImport();
    } else {
      store.showToast(
        `Selected "${file.name}". Paste its full disk path above when importing in desktop mode.`,
        "info"
      );
    }
  }
  input.value = "";
}

function handleDrop(e: DragEvent) {
  e.preventDefault();
  dragActive.value = false;
  const file = e.dataTransfer?.files?.[0] as (File & { path?: string }) | undefined;
  if (file?.path) {
    localFilePath.value = file.path;
    runLocalImport();
  } else if (file) {
    store.showToast(`Dropped "${file.name}". Full path import runs in desktop mode.`, "info");
  }
}

async function scanLan() {
  scanning.value = true;
  try {
    peers.value = await store.discoverLanPeers();
    store.showToast(
      peers.value.length > 0
        ? `Found ${peers.value.length} LAN device(s)`
        : "No LAN peers discovered on this network",
      "info"
    );
  } finally {
    scanning.value = false;
  }
}

async function syncPeer(peer: PeerDevice) {
  syncingPeerId.value = peer.deviceId;
  try {
    await store.syncWithPeer(peer.ip, peer.port);
  } finally {
    syncingPeerId.value = null;
  }
}

async function openExternal(url: string) {
  if (isTauri()) {
    try {
      await openUrl(url);
      return;
    } catch {
      // Fallback below
    }
  }
  window.open(url, "_blank", "noopener,noreferrer");
}

async function handleExportBackup() {
  exporting.value = true;
  try {
    await store.exportBackup();
  } finally {
    exporting.value = false;
  }
}

async function handleImportBackup() {
  if (!backupImportPath.value.trim()) {
    store.showToast("Provide a .zip backup archive path to restore", "error");
    return;
  }
  importingBackup.value = true;
  try {
    const ok = await store.importBackup(backupImportPath.value);
    if (ok) backupImportPath.value = "";
  } finally {
    importingBackup.value = false;
  }
}
</script>

<template>
  <div class="flex-1 flex flex-col min-h-0 overflow-hidden">
    <header class="shrink-0 h-14 px-6 border-b border-[var(--border-hairline)] flex items-center justify-between bg-[var(--bg-canvas)]">
      <h1 class="text-[15px] font-semibold text-[var(--text-primary)] tracking-tight">Settings</h1>
      <span class="font-mono text-[11px] text-[var(--text-muted)]">
        {{ lastSyncLabel }}
      </span>
    </header>

    <div class="flex-1 overflow-y-auto px-6 py-6">
      <div class="max-w-3xl space-y-10 pb-12">
        <!-- Appearance -->
        <section class="space-y-3">
          <div class="pb-2 border-b border-[var(--border-hairline)]">
            <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">Appearance</h2>
            <p class="text-xs text-[var(--text-muted)] mt-0.5">
              Choose the chrome palette across the desktop workspace.
            </p>
          </div>

          <div class="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-1">
            <button
              v-for="t in themes"
              :key="t.id"
              type="button"
              @click="store.applyTheme(t.id); store.persistSettings()"
              :class="
                store.settings.theme === t.id
                  ? 'border-[var(--accent-primary)] ring-1 ring-[var(--accent-primary)]/40'
                  : 'border-[var(--border-hairline)] hover:border-[var(--border-strong)]'
              "
              class="rounded-lg border bg-[var(--bg-surface)] p-2 text-left transition-colors btn-momentum"
            >
              <!-- Mini visual preview tile -->
              <div
                class="h-14 rounded-md border border-black/15 p-2 flex flex-col justify-between mb-2"
                :style="{ backgroundColor: t.bg }"
              >
                <div class="flex items-center justify-between">
                  <span
                    class="h-1.5 w-8 rounded-full opacity-75"
                    :style="{ backgroundColor: t.ink }"
                  />
                  <span
                    class="h-2 w-2 rounded-full"
                    :style="{ backgroundColor: t.accent }"
                  />
                </div>
                <div class="grid grid-cols-3 gap-1">
                  <span class="h-5 rounded-[3px]" :style="{ backgroundColor: t.surface }" />
                  <span class="h-5 rounded-[3px]" :style="{ backgroundColor: t.surface }" />
                  <span class="h-5 rounded-[3px]" :style="{ backgroundColor: t.surface }" />
                </div>
              </div>
              <p class="text-xs font-medium text-[var(--text-primary)] leading-snug">{{ t.label }}</p>
              <p class="text-[11px] text-[var(--text-muted)]">{{ t.desc }}</p>
            </button>
          </div>
        </section>

        <!-- Reader Defaults (flat hairline rows!) -->
        <section class="space-y-1">
          <div class="pb-2 border-b border-[var(--border-hairline)]">
            <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">Reader Defaults</h2>
            <p class="text-xs text-[var(--text-muted)] mt-0.5">
              Per-series overrides always take precedence over these defaults.
            </p>
          </div>

          <div class="divide-y divide-[var(--border-hairline)]">
            <div class="py-3.5 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Manga Reading Mode</p>
                <p class="text-xs text-[var(--text-muted)]">Initial layout when opening a manga chapter</p>
              </div>
              <select
                :value="store.settings.defaultMangaMode"
                @change="setMangaMode(($event.target as HTMLSelectElement).value as MangaReaderMode)"
                class="h-8 px-2.5 rounded-md border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
              >
                <option value="paged-rtl">Paged RTL</option>
                <option value="paged-ltr">Paged LTR</option>
                <option value="double-page">Double-Page Spread</option>
                <option value="webtoon">Webtoon Vertical Strip</option>
              </select>
            </div>

            <div class="py-3.5 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Data Saver</p>
                <p class="text-xs text-[var(--text-muted)]">Downscale and compress covers and manga pages locally via the proxy to cut bandwidth and speed up loading</p>
              </div>
              <ToggleSquash
                :model-value="store.settings.dataSaver"
                label="Data Saver"
                @update:model-value="toggleDataSaver"
              />
            </div>

            <div class="py-3.5 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Image Disk Cache</p>
                <p class="text-xs text-[var(--text-muted)]">
                  Cached covers and pages on disk ({{ formatCacheSize(store.imageCacheSizeBytes) }}) for faster reloads
                </p>
              </div>
              <button
                type="button"
                :disabled="clearingCache || store.imageCacheSizeBytes === 0"
                @click="handleClearImageCache"
                class="h-8 px-3 rounded-md border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum disabled:opacity-45"
              >
                {{ clearingCache ? 'Clearing...' : 'Clear Cache' }}
              </button>
            </div>

            <div class="py-3.5 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Light Novel Mode</p>
                <p class="text-xs text-[var(--text-muted)]">Continuous scroll or multi-column paginated book mode</p>
              </div>
              <select
                :value="store.settings.defaultNovelMode"
                @change="setNovelMode(($event.target as HTMLSelectElement).value as NovelReaderMode)"
                class="h-8 px-2.5 rounded-md border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-novel)]"
              >
                <option value="novel-scroll">Continuous Scroll</option>
                <option value="novel-paged">Paginated Book Mode</option>
              </select>
            </div>

            <div class="py-3.5 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Light Novel Font</p>
                <p class="text-xs text-[var(--text-muted)]">Typography family used in the novel reader canvas</p>
              </div>
              <select
                :value="store.settings.defaultNovelFont || 'literata'"
                @change="setNovelFont(($event.target as HTMLSelectElement).value as NovelFontFamily)"
                class="h-8 px-2.5 rounded-md border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-novel)]"
              >
                <option value="literata">Literata</option>
                <option value="source-serif">Source Serif 4</option>
                <option value="inter">Inter</option>
                <option value="system">System Serif</option>
              </select>
            </div>

            <div class="py-3.5 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Incognito Mode</p>
                <p class="text-xs text-[var(--text-muted)]">Pause reading history, progress updates, and achievement counters</p>
              </div>
              <ToggleSquash
                :model-value="store.settings.incognito"
                label="Incognito Mode"
                @update:model-value="toggleIncognito"
              />
            </div>
          </div>
        </section>

        <!-- Sources & Health Check -->
        <section class="space-y-1">
          <div class="pb-2 border-b border-[var(--border-hairline)] flex items-center justify-between gap-3">
            <div>
              <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">Sources & Health Check</h2>
              <p class="text-xs text-[var(--text-muted)] mt-0.5">
                Live reachability checks run natively from the desktop runtime.
              </p>
            </div>
            <button
              type="button"
              :disabled="checkingSources"
              @click="checkAllSources"
              class="h-8 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum disabled:opacity-50"
            >
              <RefreshCw class="w-3.5 h-3.5 text-[var(--text-secondary)]" :class="{ 'animate-spin': checkingSources }" />
              <span>Check Health</span>
            </button>
          </div>

          <div class="divide-y divide-[var(--border-hairline)]">
            <div
              v-for="src in store.sources"
              :key="src.id"
              class="py-3 flex items-center justify-between gap-4"
            >
              <div class="min-w-0">
                <div class="flex items-center gap-2">
                  <p class="text-[13px] font-medium text-[var(--text-primary)]">{{ src.name }}</p>
                  <span class="font-mono text-[10px] uppercase text-[var(--text-muted)]">
                    {{ src.mediaType }}
                  </span>
                  <span
                    v-if="src.isDefault"
                    class="font-mono text-[10px] px-1.5 py-0.5 rounded bg-[var(--bg-elevated)] text-[var(--text-secondary)]"
                  >
                    default
                  </span>
                </div>
                <p class="text-[11.5px] text-[var(--text-muted)] truncate">
                  {{
                    src.message ||
                    (srcStatus(src) === 'blocked'
                      ? 'ISP SSL block or reset detected on this network.'
                      : srcStatus(src) === 'cloudflare'
                      ? 'Protected by Cloudflare challenge. Use direct sources instead.'
                      : src.baseUrl || src.id)
                  }}
                </p>
              </div>

              <div class="flex items-center gap-3 shrink-0">
                <span
                  v-if="src.latencyMs"
                  class="font-mono text-[10.5px] text-[var(--text-muted)] tabular-nums"
                >
                  {{ src.latencyMs }}ms
                </span>

                <span
                  class="inline-flex items-center gap-1.5 font-mono text-[11px]"
                  :class="
                    srcStatus(src) === 'online'
                      ? 'text-[var(--accent-success)]'
                      : srcStatus(src) === 'cloudflare'
                      ? 'text-[var(--accent-warning)]'
                      : srcStatus(src) === 'blocked' || srcStatus(src) === 'offline'
                      ? 'text-[var(--accent-primary)]'
                      : 'text-[var(--text-muted)]'
                  "
                >
                  <Loader2 v-if="srcStatus(src) === 'checking'" class="w-3.5 h-3.5 animate-spin" />
                  <CheckCircle2 v-else-if="srcStatus(src) === 'online'" class="w-3.5 h-3.5" />
                  <ShieldAlert v-else-if="srcStatus(src) === 'cloudflare'" class="w-3.5 h-3.5" />
                  <WifiOff v-else-if="srcStatus(src) === 'blocked' || srcStatus(src) === 'offline'" class="w-3.5 h-3.5" />
                  <HelpCircle v-else class="w-3.5 h-3.5" />
                  <span>{{ statusLabel(srcStatus(src)) }}</span>
                </span>
              </div>
            </div>
          </div>
        </section>

        <!-- Local Library Import -->
        <section class="space-y-3">
          <div class="pb-2 border-b border-[var(--border-hairline)]">
            <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">Local Library Import</h2>
            <p class="text-xs text-[var(--text-muted)] mt-0.5">
              Parse local CBZ, ZIP, and EPUB files with ComicInfo.xml and OPF metadata directly on disk.
            </p>
          </div>

          <div class="flex items-center gap-2">
            <input
              v-model="localFilePath"
              type="text"
              placeholder="C:\Books\volume-01.cbz or .epub"
              class="flex-1 h-9 px-3 rounded-lg text-xs font-mono bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] placeholder:text-[var(--text-muted)] focus:outline-none focus:border-[var(--accent-primary)]"
            />
            <button
              type="button"
              :disabled="importingLocal || !localFilePath.trim()"
              @click="runLocalImport"
              class="h-9 px-4 rounded-lg text-xs font-medium bg-[var(--accent-primary)] text-white btn-momentum disabled:opacity-45"
            >
              {{ importingLocal ? 'Importing...' : 'Import' }}
            </button>
          </div>

          <label
            @dragover.prevent="dragActive = true"
            @dragleave="dragActive = false"
            @drop="handleDrop"
            :class="
              dragActive
                ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/5'
                : 'border-[var(--border-strong)] bg-[var(--bg-surface)]/60 hover:bg-[var(--bg-surface)]'
            "
            class="flex items-center justify-center gap-2.5 h-16 rounded-lg border border-dashed cursor-pointer transition-colors"
          >
            <FileArchive class="w-4 h-4 text-[var(--text-muted)]" />
            <span class="text-xs text-[var(--text-secondary)]">
              Drop a .cbz, .zip, or .epub file here, or click to select
            </span>
            <input
              type="file"
              accept=".cbz,.zip,.epub"
              class="hidden"
              @change="handleFileInput"
            />
          </label>
        </section>

        <!-- LAN / Wi-Fi Sync -->
        <section class="space-y-3">
          <div class="pb-2 border-b border-[var(--border-hairline)] flex items-center justify-between gap-4">
            <div>
              <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">LAN / Wi-Fi Sync</h2>
              <p class="text-xs text-[var(--text-muted)] mt-0.5">
                Peer-to-peer delta sync with Kotoma on Android without a central server.
              </p>
            </div>
            <button
              type="button"
              :disabled="scanning"
              @click="scanLan"
              class="h-8 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum disabled:opacity-50"
            >
              <RefreshCw class="w-3.5 h-3.5 text-[var(--text-secondary)]" :class="{ 'animate-spin': scanning }" />
              <span>{{ scanning ? 'Scanning...' : 'Scan LAN' }}</span>
            </button>
          </div>

          <div class="divide-y divide-[var(--border-hairline)]">
            <div class="py-3 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Device Name</p>
                <p class="text-xs text-[var(--text-muted)]">Advertised to peers on your local network</p>
              </div>
              <input
                v-model="store.settings.deviceName"
                @change="store.persistSettings()"
                type="text"
                class="h-8 w-52 px-2.5 rounded-md border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-xs text-[var(--text-primary)] focus:outline-none focus:border-[var(--accent-primary)]"
              />
            </div>

            <div class="py-3 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Local Sync Port</p>
                <p class="text-xs text-[var(--text-muted)]">HTTP delta endpoint listening on LAN</p>
              </div>
              <span class="font-mono text-xs text-[var(--text-secondary)]">
                {{ store.syncServerPort > 0 ? `Port ${store.syncServerPort}` : 'Desktop only' }}
              </span>
            </div>
          </div>

          <div v-if="peers.length > 0" class="divide-y divide-[var(--border-hairline)] border-t border-[var(--border-hairline)]">
            <div
              v-for="p in peers"
              :key="p.deviceId"
              class="py-3 flex items-center justify-between gap-4"
            >
              <div class="flex items-center gap-3 min-w-0">
                <Wifi class="w-4 h-4 text-[var(--accent-success)] shrink-0" />
                <div class="min-w-0">
                  <p class="text-[13px] font-medium text-[var(--text-primary)] truncate">{{ p.deviceName }}</p>
                  <p class="font-mono text-[11px] text-[var(--text-muted)]">{{ p.ip }}:{{ p.port }}</p>
                </div>
              </div>
              <button
                type="button"
                :disabled="syncingPeerId === p.deviceId"
                @click="syncPeer(p)"
                class="h-8 px-3 rounded-md bg-[var(--accent-primary)] text-white text-xs font-medium btn-momentum disabled:opacity-50"
              >
                {{ syncingPeerId === p.deviceId ? 'Syncing...' : 'Sync Now' }}
              </button>
            </div>
          </div>
        </section>

        <!-- Backup & Restore -->
        <section class="space-y-3">
          <div class="pb-2 border-b border-[var(--border-hairline)]">
            <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">Backup & Restore</h2>
            <p class="text-xs text-[var(--text-muted)] mt-0.5">
              Export or restore library, collections, reading progress, achievements, and settings as a single archive.
            </p>
          </div>

          <div class="divide-y divide-[var(--border-hairline)]">
            <div class="py-3.5 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Export Archive</p>
                <p class="text-xs text-[var(--text-muted)]">Writes a portable .zip backup of local JSON state</p>
              </div>
              <button
                type="button"
                :disabled="exporting"
                @click="handleExportBackup"
                class="h-8.5 px-3.5 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum disabled:opacity-50"
              >
                <Download class="w-3.5 h-3.5 text-[var(--text-secondary)]" />
                <span>{{ exporting ? 'Exporting...' : 'Export Backup (.zip)' }}</span>
              </button>
            </div>

            <div class="py-3.5 space-y-2.5">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Import Archive</p>
                <p class="text-xs text-[var(--text-muted)]">Restore state from an existing Kotoma backup file</p>
              </div>
              <div class="flex items-center gap-2">
                <input
                  v-model="backupImportPath"
                  type="text"
                  placeholder="C:\Backups\kotoma-backup.zip"
                  class="flex-1 h-8.5 px-3 rounded-lg text-xs font-mono bg-[var(--bg-surface)] border border-[var(--border-hairline)] text-[var(--text-primary)] placeholder:text-[var(--text-muted)] focus:outline-none focus:border-[var(--accent-primary)]"
                />
                <button
                  type="button"
                  :disabled="importingBackup || !backupImportPath.trim()"
                  @click="handleImportBackup"
                  class="h-8.5 px-3.5 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum disabled:opacity-45"
                >
                  <Upload class="w-3.5 h-3.5 text-[var(--text-secondary)]" />
                  <span>{{ importingBackup ? 'Restoring...' : 'Import Backup (.zip)' }}</span>
                </button>
              </div>
            </div>
          </div>
        </section>

        <!-- About & Credits -->
        <section class="space-y-1">
          <div class="pb-2 border-b border-[var(--border-hairline)]">
            <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">About Kotoma</h2>
            <p class="text-xs text-[var(--text-muted)] mt-0.5">
              From Japanese koto (word) and koma (comic panel). Built local-first with zero central servers.
            </p>
          </div>

          <div class="divide-y divide-[var(--border-hairline)]">
            <div class="py-3 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Version</p>
                <p class="text-xs text-[var(--text-muted)]">Desktop release (Tauri v2 / Vue 3 / Rust)</p>
              </div>
              <span class="font-mono text-xs text-[var(--text-secondary)]">v1.1.0</span>
            </div>

            <div class="py-3 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Author</p>
                <p class="text-xs text-[var(--text-muted)]">github.com/Yazechi</p>
              </div>
              <button
                type="button"
                @click="openExternal('https://github.com/Yazechi')"
                class="h-8 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum"
              >
                <span>Yazechi</span>
                <ExternalLink class="w-3.5 h-3.5 text-[var(--text-muted)]" />
              </button>
            </div>

            <div class="py-3 flex items-center justify-between gap-4">
              <div>
                <p class="text-[13px] font-medium text-[var(--text-primary)]">Source Repository</p>
                <p class="text-xs text-[var(--text-muted)]">github.com/Yazechi/Kotoma</p>
              </div>
              <button
                type="button"
                @click="openExternal('https://github.com/Yazechi/Kotoma')"
                class="h-8 px-3 inline-flex items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-surface)] hover:border-[var(--border-strong)] text-xs font-medium text-[var(--text-primary)] btn-momentum"
              >
                <span>Open GitHub</span>
                <ExternalLink class="w-3.5 h-3.5 text-[var(--text-muted)]" />
              </button>
            </div>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>
