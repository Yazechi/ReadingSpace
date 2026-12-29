use serde::{Deserialize, Serialize};
use std::collections::HashMap;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "lowercase")]
pub enum MediaType {
    Manga,
    Novel,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ReaderOverride {
    pub mode: Option<String>,
    pub font_size: Option<u32>,
    pub line_height: Option<f32>,
    pub novel_theme: Option<String>,
    pub font_family: Option<String>,
    pub measure: Option<u32>,
    pub text_align: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Series {
    pub id: String,
    pub source_id: String,
    pub external_id: String,
    pub title: String,
    pub author: String,
    pub cover_url: String,
    pub synopsis: String,
    pub status: String,
    pub media_type: MediaType,
    pub tags: Vec<String>,
    pub collections: Vec<String>,
    pub favorite: bool,
    pub unread_count: u32,
    pub total_chapters: u32,
    pub added_at: i64,
    pub updated_at: i64,
    pub reader_override: Option<ReaderOverride>,
    pub referer: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ChapterProgress {
    pub series_id: String,
    pub chapter_id: String,
    pub chapter_number: String,
    pub chapter_title: String,
    pub current_page: u32,
    pub total_pages: u32,
    pub scroll_percent: f32,
    pub completed: bool,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct LibraryData {
    pub series: Vec<Series>,
    pub collections: Vec<String>,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct ProgressData {
    pub items: HashMap<String, ChapterProgress>,
    pub history: Vec<String>,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct Achievement {
    pub id: String,
    pub title: String,
    pub description: String,
    pub unlocked_at: Option<i64>,
    pub progress: u32,
    pub target: u32,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct AchievementsData {
    pub chapters_read: u32,
    pub pages_read: u32,
    pub streak_days: u32,
    pub last_read_date: String,
    pub unlocked: Vec<Achievement>,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SettingsData {
    pub theme: String,
    pub default_manga_mode: String,
    pub default_novel_mode: String,
    pub default_novel_theme: Option<String>,
    pub default_novel_font: Option<String>,
    pub incognito: bool,
    pub device_id: String,
    pub device_name: String,
    pub data_saver: bool,
}

impl Default for SettingsData {
    fn default() -> Self {
        Self {
            theme: "obsidian".to_string(),
            default_manga_mode: "paged-rtl".to_string(),
            default_novel_mode: "novel-scroll".to_string(),
            default_novel_theme: Some("warm-paper".to_string()),
            default_novel_font: Some("literata".to_string()),
            incognito: false,
            device_id: uuid::Uuid::new_v4().to_string(),
            device_name: "Desktop".to_string(),
            data_saver: false,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SourceInfo {
    pub id: String,
    pub name: String,
    pub media_type: MediaType,
    pub base_url: String,
    pub status: String, // "online" | "blocked" | "cloudflare" | "error" | "unknown"
    pub status_message: Option<String>,
    pub is_default: bool,
    pub supports_popular: bool,
    pub referer: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SourceChapter {
    pub id: String,
    pub number: String,
    pub title: String,
    pub published_at: String,
    pub scanlator: String,
    pub external_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SourceSeries {
    pub external_id: String,
    pub source_id: String,
    pub title: String,
    pub author: String,
    pub cover_url: String,
    pub synopsis: String,
    pub status: String,
    pub media_type: MediaType,
    pub tags: Vec<String>,
    pub referer: Option<String>,
    #[serde(default)]
    pub is_mtl: bool,
    #[serde(default)]
    pub comic_type: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct BrowseFilters {
    pub comic_type: Option<String>,     // "Manga" | "Manhwa" | "Manhua" | "OEL"
    pub status: Option<String>,         // "ongoing" | "completed" | "hiatus" | "canceled"
    pub genre: Option<String>,          // e.g. "Action", "Fantasy", "romance"
    pub sort: Option<String>,           // "popular" | "latest" | "newest" | "alphabet" | "rating"
    pub exclude_ai_mtl: Option<bool>,   // true = filter out MTL / AI-generated novels
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ChapterContent {
    pub media_type: MediaType,
    pub pages: Vec<String>,
    pub html_content: Option<String>,
    pub referer: Option<String>,
    pub next_chapter_id: Option<String>,
    pub prev_chapter_id: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadItem {
    pub series_id: String,
    pub chapter_id: String,
    pub series_title: String,
    pub chapter_number: String,
    pub chapter_title: String,
    pub source_id: String,
    pub media_type: MediaType,
    pub status: String, // "queued" | "downloading" | "completed" | "failed" | "paused"
    pub progress: u32,
    pub total: u32,
    pub error: Option<String>,
    pub saved_path: Option<String>,
    pub bytes: u64,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncResult {
    pub success: bool,
    pub message: String,
    pub series_merged: u32,
    pub progress_merged: u32,
}
