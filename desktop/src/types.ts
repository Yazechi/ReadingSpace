export type MediaType = "manga" | "novel";

export type AppTheme = "obsidian" | "daylight" | "dusk-slate" | "warm-paper";

export type NovelCanvasTheme = "daylight" | "warm-paper" | "dusk-slate" | "oled-ink";

export type NovelFontFamily = "literata" | "source-serif" | "inter" | "system";

export type MangaReaderMode = "paged-rtl" | "paged-ltr" | "double-page" | "webtoon";
export type NovelReaderMode = "novel-scroll" | "novel-paged";

export type TabId = "library" | "updates" | "browse" | "downloads" | "stats" | "settings";

export interface ReaderOverride {
  mode?: string;
  fontSize?: number;
  lineHeight?: number;
  novelTheme?: NovelCanvasTheme;
  fontFamily?: NovelFontFamily;
  measure?: number;
  textAlign?: "left" | "justify";
  fitWidth?: number;
  shiftSpread?: boolean;
}

export interface Series {
  id: string;
  sourceId: string;
  externalId: string;
  title: string;
  author: string;
  coverUrl: string;
  synopsis: string;
  status: string;
  mediaType: MediaType;
  tags: string[];
  collections: string[];
  favorite: boolean;
  unreadCount: number;
  totalChapters: number;
  addedAt: number;
  updatedAt: number;
  referer?: string;
  readerOverride?: ReaderOverride;
}

export interface ChapterProgress {
  seriesId: string;
  chapterId: string;
  chapterNumber: string;
  chapterTitle: string;
  currentPage: number;
  totalPages: number;
  scrollPercent: number;
  completed: boolean;
  updatedAt: number;
}

export interface LibraryData {
  series: Series[];
  collections: string[];
  updatedAt: number;
}

export interface ProgressData {
  items: Record<string, ChapterProgress>;
  history: string[];
  updatedAt: number;
}

export interface Achievement {
  id: string;
  title: string;
  description: string;
  unlockedAt?: number;
  progress: number;
  target: number;
}

export interface AchievementsData {
  chaptersRead: number;
  pagesRead: number;
  streakDays: number;
  lastReadDate: string;
  unlocked: Achievement[];
  updatedAt: number;
}

export interface SettingsData {
  theme: AppTheme;
  defaultMangaMode: MangaReaderMode;
  defaultNovelMode: NovelReaderMode;
  defaultNovelTheme?: NovelCanvasTheme;
  defaultNovelFont?: NovelFontFamily;
  incognito: boolean;
  deviceId: string;
  deviceName: string;
  dataSaver: boolean;
}

export type SourceHealthStatus = "online" | "blocked" | "cloudflare" | "offline" | "checking" | "unknown";

export interface SourceInfo {
  id: string;
  name: string;
  mediaType: MediaType;
  baseUrl?: string;
  status?: SourceHealthStatus | string;
  healthy?: boolean;
  isDefault?: boolean;
  latencyMs?: number;
  message?: string;
  referer?: string;
}

export interface SourceSeries {
  externalId: string;
  sourceId: string;
  title: string;
  author: string;
  coverUrl: string;
  synopsis: string;
  status: string;
  mediaType: MediaType;
  tags: string[];
  referer?: string;
  isMtl?: boolean;
  comicType?: string;
}

export interface BrowseFilters {
  comicType?: string;
  status?: string;
  genre?: string;
  sort?: string;
  excludeAiMtl?: boolean;
}

export interface SourceChapter {
  id: string;
  number: string;
  title: string;
  publishedAt: string;
  scanlator: string;
  externalUrl?: string;
}

export interface ChapterContent {
  mediaType: MediaType;
  pages: string[];
  htmlContent?: string;
  referer?: string;
}

export type DownloadStatus = "queued" | "downloading" | "paused" | "completed" | "failed";

export interface DownloadItem {
  id: string;
  seriesId: string;
  seriesTitle: string;
  seriesCoverUrl?: string;
  sourceId: string;
  chapterId: string;
  chapterNumber: string;
  chapterTitle: string;
  mediaType: MediaType;
  status: DownloadStatus;
  progress: number; // 0..100
  pagesDownloaded?: number;
  totalPages?: number;
  sizeBytes?: number;
  error?: string;
  createdAt: number;
  updatedAt: number;
}

export interface PeerDevice {
  deviceId: string;
  deviceName: string;
  ip: string;
  port: number;
}

export interface SyncResult {
  success?: boolean;
  mergedSeries?: number;
  mergedProgress?: number;
  mergedCollections?: number;
  message?: string;
  syncedAt?: number;
}

export interface ToastItem {
  id: string;
  message: string;
  type: "info" | "error" | "success";
  actionLabel?: string;
  onAction?: () => void;
}

export interface UpdateEntry {
  key: string;
  series: Series;
  chapterId: string;
  chapterNumber: string;
  chapterTitle: string;
  timestamp: number;
  completed: boolean;
  progressPercent: number;
}
