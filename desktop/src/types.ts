export type MediaType = "manga" | "novel";

export type AppTheme = "obsidian" | "daylight" | "dusk-slate" | "warm-paper";

export type MangaReaderMode = "paged-rtl" | "paged-ltr" | "double-page" | "webtoon";
export type NovelReaderMode = "novel-scroll" | "novel-paged";

export interface ReaderOverride {
  mode?: string;
  fontSize?: number;
  lineHeight?: number;
  novelTheme?: string;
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
  incognito: boolean;
  deviceId: string;
  deviceName: string;
  dataSaver: boolean;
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
}

export interface PeerDevice {
  deviceId: string;
  deviceName: string;
  ip: string;
  port: number;
}
