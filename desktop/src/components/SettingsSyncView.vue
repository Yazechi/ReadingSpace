<script setup lang="ts">
import { ref } from "vue";
import { Award, Download, RefreshCw, Upload, Wifi } from "lucide-vue-next";
import { useAppStore } from "../stores/app";
import type { AppTheme, PeerDevice } from "../types";

const store = useAppStore();
const peers = ref<PeerDevice[]>([]);
const scanning = ref(false);

const themes: { id: AppTheme; label: string; desc: string }[] = [
  { id: "obsidian", label: "Archival Obsidian", desc: "Default dark slate" },
  { id: "daylight", label: "Studio Daylight", desc: "Crisp light mode" },
  { id: "dusk-slate", label: "Dusk Slate", desc: "Low-contrast twilight" },
  { id: "warm-paper", label: "Warm Paper", desc: "Editorial print tone" },
];

async function scanLan() {
  scanning.value = true;
  try {
    peers.value = await store.discoverLanPeers();
    store.showToast(
      peers.value.length > 0 ? `Found ${peers.value.length} device(s)` : "No LAN peers found",
      "info"
    );
  } finally {
    scanning.value = false;
  }
}
</script>

<template>
  <div class="flex-1 overflow-y-auto px-6 py-6 max-w-4xl space-y-8">
    <section class="space-y-3">
      <h2 class="text-base font-semibold text-[var(--text-primary)]">Theme Switcher</h2>
      <div class="grid grid-cols-2 sm:grid-cols-4 gap-3">
        <button
          v-for="t in themes"
          :key="t.id"
          @click="store.applyTheme(t.id); store.persistSettings()"
          :class="store.settings.theme === t.id ? 'border-[var(--accent-primary)] bg-[var(--bg-elevated)]' : 'border-[var(--border-hairline)] bg-[var(--bg-surface)]'"
          class="p-3 rounded-lg border text-left btn-momentum"
        >
          <p class="text-xs font-medium text-[var(--text-primary)]">{{ t.label }}</p>
          <p class="text-[11px] text-[var(--text-muted)] mt-0.5">{{ t.desc }}</p>
        </button>
      </div>
    </section>

    <section class="space-y-3 pt-4 border-t border-[var(--border-hairline)]">
      <div class="flex items-center justify-between">
        <div>
          <h2 class="text-base font-semibold text-[var(--text-primary)]">LAN / Wi-Fi Sync</h2>
          <p class="text-xs text-[var(--text-muted)]">
            Sync library and reading progress directly with Android on the same Wi-Fi.
          </p>
        </div>
        <button
          @click="scanLan"
          :disabled="scanning"
          class="flex items-center gap-2 px-3 py-1.5 rounded-lg text-xs font-medium bg-[var(--bg-elevated)] border border-[var(--border-hairline)] text-[var(--text-primary)] btn-momentum"
        >
          <RefreshCw class="w-3.5 h-3.5" :class="{ 'animate-spin': scanning }" />
          {{ scanning ? 'Scanning...' : 'Scan LAN' }}
        </button>
      </div>

      <div v-if="peers.length > 0" class="divide-y divide-[var(--border-hairline)] border border-[var(--border-hairline)] rounded-lg">
        <div v-for="p in peers" :key="p.deviceId" class="flex items-center justify-between px-4 py-3">
          <div class="flex items-center gap-3">
            <Wifi class="w-4 h-4 text-[var(--accent-primary)]" />
            <div>
              <p class="text-sm font-medium">{{ p.deviceName }}</p>
              <p class="text-[11px] font-mono text-[var(--text-muted)]">{{ p.ip }}:{{ p.port }}</p>
            </div>
          </div>
          <button class="px-3 py-1 rounded text-xs bg-[var(--accent-primary)] text-white btn-momentum">
            Sync Now
          </button>
        </div>
      </div>
    </section>

    <section class="space-y-3 pt-4 border-t border-[var(--border-hairline)]">
      <h2 class="text-base font-semibold text-[var(--text-primary)]">Local Backup</h2>
      <div class="flex items-center gap-3">
        <button
          @click="store.showToast('Use Tauri desktop dialog to export .zip backup', 'info')"
          class="flex items-center gap-2 px-3.5 py-2 rounded-lg text-xs font-medium bg-[var(--bg-surface)] border border-[var(--border-hairline)] btn-momentum"
        >
          <Download class="w-3.5 h-3.5" /> Export Backup (.zip)
        </button>
        <button
          @click="store.showToast('Use Tauri desktop dialog to import .zip backup', 'info')"
          class="flex items-center gap-2 px-3.5 py-2 rounded-lg text-xs font-medium bg-[var(--bg-surface)] border border-[var(--border-hairline)] btn-momentum"
        >
          <Upload class="w-3.5 h-3.5" /> Import Backup (.zip)
        </button>
      </div>
    </section>

    <section class="space-y-3 pt-4 border-t border-[var(--border-hairline)]">
      <div class="flex items-center gap-2">
        <Award class="w-4 h-4 text-[var(--accent-primary)]" />
        <h2 class="text-base font-semibold text-[var(--text-primary)]">Local Achievements & Stats</h2>
      </div>
      <div class="divide-y divide-[var(--border-hairline)] border border-[var(--border-hairline)] rounded-lg">
        <div v-for="ach in store.achievements.unlocked" :key="ach.id" class="flex items-center justify-between px-4 py-3">
          <div>
            <p class="text-sm font-medium text-[var(--text-primary)]">{{ ach.title }}</p>
            <p class="text-xs text-[var(--text-muted)]">{{ ach.description }}</p>
          </div>
          <span class="text-xs font-mono text-[var(--text-secondary)]">
            {{ ach.progress }} / {{ ach.target }}
          </span>
        </div>
      </div>
    </section>
  </div>
</template>
