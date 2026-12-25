use crate::models::{ChapterContent, DownloadItem, MediaType, Series, SourceChapter};
use crate::proxy::BROWSER_UA;
use crate::sources;
use crate::storage::{get_data_dir, load_downloads, sanitize_segment, save_downloads};
use anyhow::Result;
use chrono::Utc;
use std::fs;
use std::path::{Path, PathBuf};
use std::time::Duration;
use tauri::AppHandle;

fn chapter_dir(app: &AppHandle, series_id: &str, chapter_id: &str) -> Result<PathBuf> {
    Ok(get_data_dir(app)?
        .join("downloads")
        .join(sanitize_segment(series_id))
        .join(sanitize_segment(chapter_id)))
}

pub async fn download_chapter(
    app: &AppHandle,
    series: Series,
    chapter: SourceChapter,
    data_saver: bool,
) -> Result<DownloadItem> {
    let dir = chapter_dir(app, &series.id, &chapter.id)?;
    fs::create_dir_all(&dir)?;

    let content = sources::get_chapter_content(&series.source_id, &chapter.id, data_saver).await?;
    let mut bytes_total: u64 = 0;

    if content.media_type == MediaType::Novel {
        let html = content.html_content.unwrap_or_default();
        let file_path = dir.join("chapter.html");
        bytes_total = html.len() as u64;
        fs::write(&file_path, &html)?;
        let item = DownloadItem {
            series_id: series.id,
            chapter_id: chapter.id,
            series_title: series.title,
            chapter_number: chapter.number,
            chapter_title: chapter.title,
            source_id: series.source_id,
            media_type: MediaType::Novel,
            status: "completed".to_string(),
            progress: 1,
            total: 1,
            error: None,
            saved_path: Some(dir.to_string_lossy().to_string()),
            bytes: bytes_total,
            updated_at: Utc::now().timestamp_millis(),
        };
        upsert_download(app, item.clone())?;
        return Ok(item);
    }

    let client = reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(20))
        .build()?;

    let total = content.pages.len() as u32;
    let mut saved_files = Vec::new();
    for (idx, page_url) in content.pages.iter().enumerate() {
        let ext = if page_url.to_lowercase().contains(".png") {
            "png"
        } else if page_url.to_lowercase().contains(".webp") {
            "webp"
        } else {
            "jpg"
        };
        let filename = format!("{:04}.{}", idx + 1, ext);
        let target = dir.join(&filename);

        let mut req = client.get(page_url).header("User-Agent", BROWSER_UA);
        if let Some(ref r) = content.referer.as_ref().or(series.referer.as_ref()) {
            req = req.header("Referer", r.as_str());
        }
        if let Ok(resp) = req.send().await {
            if resp.status().is_success() {
                if let Ok(data) = resp.bytes().await {
                    bytes_total += data.len() as u64;
                    let _ = fs::write(&target, &data);
                    saved_files.push(filename);
                }
            }
        }
    }

    let manifest = serde_json::json!({
        "mediaType": "manga",
        "files": saved_files,
    });
    fs::write(dir.join("manifest.json"), serde_json::to_string_pretty(&manifest)?)?;

    let item = DownloadItem {
        series_id: series.id,
        chapter_id: chapter.id,
        series_title: series.title,
        chapter_number: chapter.number,
        chapter_title: chapter.title,
        source_id: series.source_id,
        media_type: MediaType::Manga,
        status: if saved_files.is_empty() {
            "failed".to_string()
        } else {
            "completed".to_string()
        },
        progress: saved_files.len() as u32,
        total,
        error: if saved_files.is_empty() {
            Some("No chapter images could be downloaded.".to_string())
        } else {
            None
        },
        saved_path: Some(dir.to_string_lossy().to_string()),
        bytes: bytes_total,
        updated_at: Utc::now().timestamp_millis(),
    };
    upsert_download(app, item.clone())?;
    Ok(item)
}

fn upsert_download(app: &AppHandle, item: DownloadItem) -> Result<()> {
    let mut items = load_downloads(app)?;
    items.retain(|i| !(i.series_id == item.series_id && i.chapter_id == item.chapter_id));
    items.insert(0, item);
    save_downloads(app, &items)
}

pub fn get_downloaded_chapter_content(
    app: &AppHandle,
    series_id: &str,
    chapter_id: &str,
) -> Option<ChapterContent> {
    let dir = chapter_dir(app, series_id, chapter_id).ok()?;
    let html_file = dir.join("chapter.html");
    if html_file.exists() {
        let html = fs::read_to_string(&html_file).ok()?;
        return Some(ChapterContent {
            media_type: MediaType::Novel,
            pages: vec![],
            html_content: Some(html),
            referer: None,
            next_chapter_id: None,
            prev_chapter_id: None,
        });
    }
    let manifest_file = dir.join("manifest.json");
    if manifest_file.exists() {
        let text = fs::read_to_string(&manifest_file).ok()?;
        let val: serde_json::Value = serde_json::from_str(&text).ok()?;
        let files = val["files"].as_array()?;
        let pages: Vec<String> = files
            .iter()
            .filter_map(|f| f.as_str())
            .map(|name| format!("local://{}", dir.join(name).to_string_lossy()))
            .collect();
        if !pages.is_empty() {
            return Some(ChapterContent {
                media_type: MediaType::Manga,
                pages,
                html_content: None,
                referer: None,
                next_chapter_id: None,
                prev_chapter_id: None,
            });
        }
    }
    None
}

pub fn delete_chapter_download(app: &AppHandle, series_id: &str, chapter_id: &str) -> Result<()> {
    let dir = chapter_dir(app, series_id, chapter_id)?;
    if dir.exists() {
        fs::remove_dir_all(dir)?;
    }
    let mut items = load_downloads(app)?;
    items.retain(|i| !(i.series_id == series_id && i.chapter_id == chapter_id));
    save_downloads(app, &items)
}

pub fn purge_all_downloads(app: &AppHandle) -> Result<()> {
    let root = get_data_dir(app)?.join("downloads");
    if root.exists() {
        fs::remove_dir_all(&root)?;
    }
    save_downloads(app, &[])
}

pub fn get_downloads_size(app: &AppHandle) -> Result<u64> {
    let root = get_data_dir(app)?.join("downloads");
    if !root.exists() {
        return Ok(0);
    }
    Ok(dir_size(&root))
}

fn dir_size(path: &Path) -> u64 {
    let mut total = 0u64;
    if let Ok(entries) = fs::read_dir(path) {
        for entry in entries.flatten() {
            let p = entry.path();
            if p.is_dir() {
                total += dir_size(&p);
            } else if let Ok(m) = p.metadata() {
                total += m.len();
            }
        }
    }
    total
}
