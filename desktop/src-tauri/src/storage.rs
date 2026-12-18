use crate::models::{AchievementsData, LibraryData, ProgressData, SettingsData};
use anyhow::Result;
use std::fs;
use std::io::{Read, Write};
use std::path::PathBuf;
use tauri::{AppHandle, Manager};

pub fn get_data_dir(app: &AppHandle) -> Result<PathBuf> {
    let base = app.path().app_data_dir()?;
    let dir = base.join("readingspace");
    if !dir.exists() {
        fs::create_dir_all(&dir)?;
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

pub fn export_backup_zip(app: &AppHandle, target_path: &str) -> Result<()> {
    let dir = get_data_dir(app)?;
    let file = fs::File::create(target_path)?;
    let mut zip = zip::ZipWriter::new(file);
    let options = zip::write::SimpleFileOptions::default()
        .compression_method(zip::CompressionMethod::Deflated);

    for name in ["library.json", "progress.json", "achievements.json", "settings.json"] {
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
    Ok(())
}

pub fn import_backup_zip(app: &AppHandle, source_path: &str) -> Result<()> {
    let dir = get_data_dir(app)?;
    let file = fs::File::open(source_path)?;
    let mut archive = zip::ZipArchive::new(file)?;

    for i in 0..archive.len() {
        let mut entry = archive.by_index(i)?;
        let name = entry.name().to_string();
        if ["library.json", "progress.json", "achievements.json", "settings.json"].contains(&name.as_str()) {
            let mut out = fs::File::create(dir.join(&name))?;
            std::io::copy(&mut entry, &mut out)?;
        }
    }
    Ok(())
}
