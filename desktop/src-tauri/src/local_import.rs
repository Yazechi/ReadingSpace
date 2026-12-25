use crate::models::{ChapterContent, MediaType, Series, SourceChapter};
use crate::storage::{get_data_dir, load_library, sanitize_segment, save_library};
use anyhow::{anyhow, Result};
use chrono::Utc;
use std::fs;
use std::io::Read;
use std::path::Path;
use tauri::AppHandle;

pub fn import_local_file(app: &AppHandle, path: &str) -> Result<Series> {
    let src = Path::new(path);
    if !src.exists() {
        return Err(anyhow!("File does not exist: {}", path));
    }
    let ext = src
        .extension()
        .and_then(|e| e.to_str())
        .unwrap_or("")
        .to_lowercase();
    let title = src
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("Local Item")
        .to_string();

    let id_slug = sanitize_segment(&format!("{}_{}", title, Utc::now().timestamp()));
    let dest = get_data_dir(app)?.join("local").join(&id_slug);
    fs::create_dir_all(&dest)?;

    let (media_type, total_chapters, cover_url) = match ext.as_str() {
        "cbz" | "zip" => {
            let file = fs::File::open(src)?;
            let mut archive = zip::ZipArchive::new(file)?;
            let mut images = Vec::new();
            for i in 0..archive.len() {
                let mut entry = archive.by_index(i)?;
                let name = entry.name().to_string();
                let lower = name.to_lowercase();
                if lower.ends_with(".jpg")
                    || lower.ends_with(".jpeg")
                    || lower.ends_with(".png")
                    || lower.ends_with(".webp")
                {
                    let fname = format!("{:04}_{}", i, sanitize_segment(Path::new(&name).file_name().and_then(|s| s.to_str()).unwrap_or("page.jpg")));
                    let mut out = fs::File::create(dest.join(&fname))?;
                    std::io::copy(&mut entry, &mut out)?;
                    images.push(fname);
                }
            }
            images.sort();
            if images.is_empty() {
                return Err(anyhow!("No images found inside CBZ/ZIP archive."));
            }
            fs::write(
                dest.join("manifest.json"),
                serde_json::to_string_pretty(&serde_json::json!({ "type": "cbz", "files": images }))?,
            )?;
            let cover = format!("local://{}", dest.join(&images[0]).to_string_lossy());
            (MediaType::Manga, 1u32, cover)
        }
        "epub" => {
            let file = fs::File::open(src)?;
            let mut archive = zip::ZipArchive::new(file)?;
            let mut chapters = Vec::new();
            for i in 0..archive.len() {
                let mut entry = archive.by_index(i)?;
                let name = entry.name().to_string();
                let lower = name.to_lowercase();
                if lower.ends_with(".xhtml") || lower.ends_with(".html") || lower.ends_with(".htm") {
                    let mut html = String::new();
                    if entry.read_to_string(&mut html).is_ok() && html.len() > 200 {
                        let fname = format!("ch_{:04}.html", chapters.len() + 1);
                        fs::write(dest.join(&fname), &html)?;
                        chapters.push(fname);
                    }
                }
            }
            if chapters.is_empty() {
                return Err(anyhow!("No readable chapters found inside EPUB."));
            }
            fs::write(
                dest.join("manifest.json"),
                serde_json::to_string_pretty(&serde_json::json!({ "type": "epub", "chapters": chapters }))?,
            )?;
            (MediaType::Novel, chapters.len() as u32, String::new())
        }
        _ => return Err(anyhow!("Unsupported file type .{} (use .cbz, .zip, or .epub)", ext)),
    };

    let now = Utc::now().timestamp_millis();
    let series = Series {
        id: format!("local:{}", id_slug),
        source_id: "local".to_string(),
        external_id: id_slug,
        title,
        author: "Local File".to_string(),
        cover_url,
        synopsis: format!("Imported from {}", path),
        status: "completed".to_string(),
        media_type,
        tags: vec!["Local".to_string()],
        collections: vec!["Reading".to_string()],
        favorite: false,
        unread_count: total_chapters,
        total_chapters,
        added_at: now,
        updated_at: now,
        reader_override: None,
        referer: None,
    };

    let mut lib = load_library(app)?;
    lib.series.insert(0, series.clone());
    lib.updated_at = now;
    save_library(app, &lib)?;

    Ok(series)
}

pub fn get_local_chapters(app: &AppHandle, external_id: &str) -> Result<Vec<SourceChapter>> {
    let dest = get_data_dir(app)?.join("local").join(external_id);
    let text = fs::read_to_string(dest.join("manifest.json"))?;
    let val: serde_json::Value = serde_json::from_str(&text)?;
    if val["type"].as_str() == Some("cbz") {
        return Ok(vec![SourceChapter {
            id: format!("{}:1", external_id),
            number: "1".to_string(),
            title: "Full Archive".to_string(),
            published_at: String::new(),
            scanlator: "Local CBZ".to_string(),
            external_url: None,
        }]);
    }
    let chs = val["chapters"]
        .as_array()
        .map(|arr| {
            arr.iter()
                .enumerate()
                .filter_map(|(idx, f)| {
                    f.as_str().map(|name| SourceChapter {
                        id: format!("{}:{}", external_id, name),
                        number: format!("{}", idx + 1),
                        title: format!("Section {}", idx + 1),
                        published_at: String::new(),
                        scanlator: "Local EPUB".to_string(),
                        external_url: None,
                    })
                })
                .collect()
        })
        .unwrap_or_default();
    Ok(chs)
}

pub fn get_local_content(app: &AppHandle, chapter_id: &str) -> Result<ChapterContent> {
    let (external_id, part) = chapter_id
        .split_once(':')
        .ok_or_else(|| anyhow!("Invalid local chapter id"))?;
    let dest = get_data_dir(app)?.join("local").join(external_id);
    let text = fs::read_to_string(dest.join("manifest.json"))?;
    let val: serde_json::Value = serde_json::from_str(&text)?;
    if val["type"].as_str() == Some("cbz") {
        let pages = val["files"]
            .as_array()
            .map(|arr| {
                arr.iter()
                    .filter_map(|f| f.as_str())
                    .map(|name| format!("local://{}", dest.join(name).to_string_lossy()))
                    .collect()
            })
            .unwrap_or_default();
        return Ok(ChapterContent {
            media_type: MediaType::Manga,
            pages,
            html_content: None,
            referer: None,
            next_chapter_id: None,
            prev_chapter_id: None,
        });
    }
    let html = fs::read_to_string(dest.join(part))?;
    let body = if let (Some(s), Some(e)) = (html.find("<body"), html.rfind("</body>")) {
        if let Some(gt) = html[s..].find('>') {
            html[s + gt + 1..e].to_string()
        } else {
            html
        }
    } else {
        html
    };
    Ok(ChapterContent {
        media_type: MediaType::Novel,
        pages: vec![],
        html_content: Some(body),
        referer: None,
        next_chapter_id: None,
        prev_chapter_id: None,
    })
}
