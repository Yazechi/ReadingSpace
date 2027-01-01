use crate::models::{AchievementsData, DownloadItem, LibraryData, ProgressData, SettingsData};
use anyhow::Result;
use chrono::Local;
use std::fs;
use std::io::{Read, Write};
use std::path::PathBuf;
use tauri::{AppHandle, Manager};

pub fn get_data_dir(app: &AppHandle) -> Result<PathBuf> {
    let base = app.path().app_data_dir()?;
    let dir = base.join("kotoma");
    if !dir.exists() {
        let legacy = base.join("readingspace");
        if legacy.exists() {
            let _ = fs::rename(&legacy, &dir);
        }
        if !dir.exists() {
            fs::create_dir_all(&dir)?;
        }
    }
    Ok(dir)
}

fn read_json<T: serde::de::DeserializeOwned + Default>(path: &PathBuf) -> T {
    if let Ok(content) = fs::read_to_string(path) {
        serde_json::from_str(&content).unwrap_or_default()
    } else {
        T::default()
    }
}

fn write_json<T: serde::Serialize>(path: &PathBuf, data: &T) -> Result<()> {
    let json = serde_json::to_string_pretty(data)?;
    fs::write(path, json)?;
    Ok(())
}

pub fn load_library(app: &AppHandle) -> Result<LibraryData> {
    let dir = get_data_dir(app)?;
    let mut data: LibraryData = read_json(&dir.join("library.json"));
    if data.collections.is_empty() {
        data.collections = vec![
            "Reading".to_string(),
            "Completed".to_string(),
            "Plan to Read".to_string(),
        ];
    }
    Ok(data)
}

pub fn save_library(app: &AppHandle, data: &LibraryData) -> Result<()> {
    let dir = get_data_dir(app)?;
    write_json(&dir.join("library.json"), data)
}

pub fn load_progress(app: &AppHandle) -> Result<ProgressData> {
    let dir = get_data_dir(app)?;
    Ok(read_json(&dir.join("progress.json")))
}

pub fn save_progress(app: &AppHandle, data: &ProgressData) -> Result<()> {
    let dir = get_data_dir(app)?;
    write_json(&dir.join("progress.json"), data)
}

pub fn load_achievements(app: &AppHandle) -> Result<AchievementsData> {
    let dir = get_data_dir(app)?;
    Ok(read_json(&dir.join("achievements.json")))
}

pub fn save_achievements(app: &AppHandle, data: &AchievementsData) -> Result<()> {
    let dir = get_data_dir(app)?;
    write_json(&dir.join("achievements.json"), data)
}

pub fn load_settings(app: &AppHandle) -> Result<SettingsData> {
    let dir = get_data_dir(app)?;
    Ok(read_json(&dir.join("settings.json")))
}

pub fn save_settings(app: &AppHandle, data: &SettingsData) -> Result<()> {
    let dir = get_data_dir(app)?;
    write_json(&dir.join("settings.json"), data)
}

pub fn load_downloads(app: &AppHandle) -> Result<Vec<DownloadItem>> {
    let dir = get_data_dir(app)?;
    Ok(read_json(&dir.join("downloads.json")))
}

pub fn save_downloads(app: &AppHandle, items: &[DownloadItem]) -> Result<()> {
    let dir = get_data_dir(app)?;
    write_json(&dir.join("downloads.json"), &items)
}

pub fn export_backup_zip(app: &AppHandle, target_path: Option<String>) -> Result<String> {
    let dir = get_data_dir(app)?;
    let out_path = if let Some(p) = target_path.filter(|s| !s.trim().is_empty()) {
        PathBuf::from(p)
    } else {
        let base_dir = app
            .path()
            .download_dir()
            .or_else(|_| app.path().document_dir())
            .unwrap_or_else(|_| dir.clone());
        let stamp = Local::now().format("%Y%m%d-%H%M%S");
        base_dir.join(format!("kotoma-backup-{}.zip", stamp))
    };

    if let Some(parent) = out_path.parent() {
        let _ = fs::create_dir_all(parent);
    }

    let file = fs::File::create(&out_path)?;
    let mut zip = zip::ZipWriter::new(file);
    let options = zip::write::SimpleFileOptions::default()
        .compression_method(zip::CompressionMethod::Deflated);

    for name in [
        "library.json",
        "progress.json",
        "achievements.json",
        "settings.json",
        "downloads.json",
    ] {
        let p = dir.join(name);
        if p.exists() {
            zip.start_file(name, options)?;
            let mut f = fs::File::open(p)?;
            let mut buf = Vec::new();
            f.read_to_end(&mut buf)?;
            zip.write_all(&buf)?;
        }
    }
    zip.finish()?;
    Ok(out_path.to_string_lossy().to_string())
}

pub fn import_backup_zip(app: &AppHandle, source_path: &str) -> Result<bool> {
    let dir = get_data_dir(app)?;
    let file = fs::File::open(source_path)?;
    let mut archive = zip::ZipArchive::new(file)?;
    let mut restored = false;

    for i in 0..archive.len() {
        let mut entry = archive.by_index(i)?;
        let name = entry.name().to_string();
        if [
            "library.json",
            "progress.json",
            "achievements.json",
            "settings.json",
            "downloads.json",
        ]
        .contains(&name.as_str())
        {
            let mut out = fs::File::create(dir.join(&name))?;
            std::io::copy(&mut entry, &mut out)?;
            restored = true;
        }
    }
    Ok(restored)
}

pub fn sanitize_segment(raw: &str) -> String {
    raw.chars()
        .map(|c| {
            if c.is_ascii_alphanumeric() || c == '-' || c == '_' {
                c
            } else {
                '_'
            }
        })
        .take(96)
        .collect()
}
