mod models;
mod sources;
mod storage;
mod sync;

use models::{
    AchievementsData, ChapterContent, LibraryData, ProgressData, SettingsData, SourceChapter,
    SourceSeries,
};
use tauri::AppHandle;

#[tauri::command]
fn get_library(app: AppHandle) -> Result<LibraryData, String> {
    storage::load_library(&app).map_err(|e| e.to_string())
}

#[tauri::command]
fn save_library(app: AppHandle, data: LibraryData) -> Result<(), String> {
    storage::save_library(&app, &data).map_err(|e| e.to_string())
}

#[tauri::command]
fn get_progress(app: AppHandle) -> Result<ProgressData, String> {
    storage::load_progress(&app).map_err(|e| e.to_string())
}

#[tauri::command]
fn save_progress(app: AppHandle, data: ProgressData) -> Result<(), String> {
    storage::save_progress(&app, &data).map_err(|e| e.to_string())
}

#[tauri::command]
fn get_achievements(app: AppHandle) -> Result<AchievementsData, String> {
    storage::load_achievements(&app).map_err(|e| e.to_string())
}

#[tauri::command]
fn save_achievements(app: AppHandle, data: AchievementsData) -> Result<(), String> {
    storage::save_achievements(&app, &data).map_err(|e| e.to_string())
}

#[tauri::command]
fn get_settings(app: AppHandle) -> Result<SettingsData, String> {
    storage::load_settings(&app).map_err(|e| e.to_string())
}

#[tauri::command]
fn save_settings(app: AppHandle, data: SettingsData) -> Result<(), String> {
    storage::save_settings(&app, &data).map_err(|e| e.to_string())
}

#[tauri::command]
fn export_backup(app: AppHandle, path: String) -> Result<(), String> {
    storage::export_backup_zip(&app, &path).map_err(|e| e.to_string())
}

#[tauri::command]
fn import_backup(app: AppHandle, path: String) -> Result<(), String> {
    storage::import_backup_zip(&app, &path).map_err(|e| e.to_string())
}

#[tauri::command]
async fn search_source(source_id: String, query: String) -> Result<Vec<SourceSeries>, String> {
    sources::search_source(&source_id, &query)
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn get_source_chapters(
    source_id: String,
    external_id: String,
) -> Result<Vec<SourceChapter>, String> {
    sources::get_chapters(&source_id, &external_id)
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn get_chapter_content(
    source_id: String,
    chapter_id: String,
    data_saver: bool,
) -> Result<ChapterContent, String> {
    sources::get_chapter_content(&source_id, &chapter_id, data_saver)
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn broadcast_lan_sync(device_id: String, device_name: String) -> Result<(), String> {
    sync::broadcast_presence(device_id, device_name)
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn discover_lan_peers() -> Vec<sync::PeerDevice> {
    sync::discover_peers(1500).await
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_opener::init())
        .invoke_handler(tauri::generate_handler![
            get_library,
            save_library,
            get_progress,
            save_progress,
            get_achievements,
            save_achievements,
            get_settings,
            save_settings,
            export_backup,
            import_backup,
            search_source,
            get_source_chapters,
            get_chapter_content,
            broadcast_lan_sync,
            discover_lan_peers,
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
