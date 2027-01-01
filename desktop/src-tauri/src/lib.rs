mod downloads;
mod local_import;
mod models;
mod proxy;
mod sources;
mod storage;
mod sync;

use models::{
    AchievementsData, BrowseFilters, ChapterContent, DownloadItem, LibraryData, ProgressData,
    Series, SettingsData, SourceChapter, SourceInfo, SourceSeries, SyncResult,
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
fn get_downloads(app: AppHandle) -> Result<Vec<DownloadItem>, String> {
    storage::load_downloads(&app).map_err(|e| e.to_string())
}

#[tauri::command]
fn save_downloads(app: AppHandle, items: Vec<DownloadItem>) -> Result<(), String> {
    storage::save_downloads(&app, &items).map_err(|e| e.to_string())
}

#[tauri::command]
fn export_backup(app: AppHandle, path: Option<String>) -> Result<String, String> {
    storage::export_backup_zip(&app, path).map_err(|e| e.to_string())
}

#[tauri::command]
fn import_backup(app: AppHandle, path: String) -> Result<bool, String> {
    storage::import_backup_zip(&app, &path).map_err(|e| e.to_string())
}

#[tauri::command]
fn get_image_proxy_port() -> u16 {
    proxy::get_port()
}

#[tauri::command]
fn get_image_cache_size() -> u64 {
    proxy::get_image_cache_size()
}

#[tauri::command]
fn clear_image_cache() -> u64 {
    proxy::clear_image_cache()
}

#[tauri::command]
fn get_sync_server_port() -> u16 {
    sync::get_port()
}

#[tauri::command]
fn list_sources() -> Vec<SourceInfo> {
    sources::list_sources()
}

#[tauri::command]
async fn check_source_health(source_id: String) -> SourceInfo {
    sources::check_source_health(&source_id).await
}

#[tauri::command]
async fn get_popular_source(
    source_id: String,
    page: Option<u32>,
    filters: Option<BrowseFilters>,
) -> Result<Vec<SourceSeries>, String> {
    sources::get_popular(&source_id, page.unwrap_or(1), filters.as_ref())
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn search_source(
    source_id: String,
    query: String,
    page: Option<u32>,
    filters: Option<BrowseFilters>,
) -> Result<Vec<SourceSeries>, String> {
    sources::search_source(&source_id, &query, page.unwrap_or(1), filters.as_ref())
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn get_source_details(source_id: String, external_id: String) -> Result<SourceSeries, String> {
    sources::get_details(&source_id, &external_id)
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn get_source_chapters(
    app: AppHandle,
    source_id: String,
    external_id: String,
) -> Result<Vec<SourceChapter>, String> {
    if source_id == "local" {
        return local_import::get_local_chapters(&app, &external_id).map_err(|e| e.to_string());
    }
    sources::get_chapters(&source_id, &external_id)
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn get_chapter_content(
    app: AppHandle,
    source_id: String,
    chapter_id: String,
    data_saver: Option<bool>,
) -> Result<ChapterContent, String> {
    if source_id == "local" {
        return local_import::get_local_content(&app, &chapter_id).map_err(|e| e.to_string());
    }
    sources::get_chapter_content(&source_id, &chapter_id, data_saver.unwrap_or(false))
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn download_chapter(
    app: AppHandle,
    series: Series,
    chapter: SourceChapter,
    data_saver: Option<bool>,
) -> Result<DownloadItem, String> {
    downloads::download_chapter(&app, series, chapter, data_saver.unwrap_or(false))
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
fn delete_chapter_download(
    app: AppHandle,
    series_id: String,
    chapter_id: String,
) -> Result<(), String> {
    downloads::delete_chapter_download(&app, &series_id, &chapter_id).map_err(|e| e.to_string())
}

#[tauri::command]
fn purge_all_downloads(app: AppHandle) -> Result<(), String> {
    downloads::purge_all_downloads(&app).map_err(|e| e.to_string())
}

#[tauri::command]
fn get_downloaded_chapter_content(
    app: AppHandle,
    series_id: String,
    chapter_id: String,
) -> Option<ChapterContent> {
    downloads::get_downloaded_chapter_content(&app, &series_id, &chapter_id)
}

#[tauri::command]
fn get_downloads_size(app: AppHandle) -> Result<u64, String> {
    downloads::get_downloads_size(&app).map_err(|e| e.to_string())
}

#[tauri::command]
fn import_local_file(app: AppHandle, path: String) -> Result<Series, String> {
    local_import::import_local_file(&app, &path).map_err(|e| e.to_string())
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

#[tauri::command]
async fn sync_with_peer(app: AppHandle, ip: String, port: u16) -> Result<SyncResult, String> {
    sync::sync_with_peer(&app, &ip, port)
        .await
        .map_err(|e| e.to_string())
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_opener::init())
        .setup(|app| {
            if let Ok(dir) = storage::get_data_dir(app.handle()) {
                proxy::set_cache_dir(dir.join("image_cache"));
            }
            proxy::spawn_image_proxy();
            sync::spawn_sync_server(app.handle().clone());
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            get_library,
            save_library,
            get_progress,
            save_progress,
            get_achievements,
            save_achievements,
            get_settings,
            save_settings,
            get_downloads,
            save_downloads,
            export_backup,
            import_backup,
            get_image_proxy_port,
            get_image_cache_size,
            clear_image_cache,
            get_sync_server_port,
            list_sources,
            check_source_health,
            get_popular_source,
            search_source,
            get_source_details,
            get_source_chapters,
            get_chapter_content,
            download_chapter,
            delete_chapter_download,
            purge_all_downloads,
            get_downloaded_chapter_content,
            get_downloads_size,
            import_local_file,
            broadcast_lan_sync,
            discover_lan_peers,
            sync_with_peer,
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
