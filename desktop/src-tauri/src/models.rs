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
    pub mode: Option<String>, // "paged-rtl" | "paged-ltr" | "double-page" | "webtoon" | "novel-scroll" | "novel-paged"
    pub font_size: Option<u32>,
    pub line_height: Option<f32>,
    pub novel_theme: Option<String>, // "daylight" | "warm-paper" | "dusk-slate" | "oled-ink"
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
    pub items: HashMap<String, ChapterProgress>, // key: "{series_id}:{chapter_id}"
    pub history: Vec<String>,                    // ordered series_ids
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
    pub theme: String, // "obsidian" | "daylight" | "warm-paper" | "dusk-slate"
    pub default_manga_mode: String,
    pub default_novel_mode: String,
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
            incognito: false,
            device_id: uuid::Uuid::new_v4().to_string(),
            device_name: "Desktop".to_string(),
            data_saver: false,
        }
    }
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
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ChapterContent {
    pub media_type: MediaType,
    pub pages: Vec<String>,       // for Manga
    pub html_content: Option<String>, // for Light Novel
}
