use crate::models::{ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use crate::sources::{sanitize_novel_html, slice_paragraphs};
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};
use std::time::Duration;

pub const BASE_URL: &str = "https://standardebooks.org";
const PARTS_PER_BOOK: usize = 8;

static BOOK_CACHE: OnceLock<Mutex<HashMap<String, Vec<String>>>> = OnceLock::new();

fn cache() -> &'static Mutex<HashMap<String, Vec<String>>> {
    BOOK_CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(20))
        .build()?)
}

fn parse_list(html: &str) -> Vec<SourceSeries> {
    let doc = Html::parse_document(html);
    let li_sel = Selector::parse("ol.ebooks-list li, ul.ebooks-list li").unwrap();
    let link_sel = Selector::parse("p a[href^='/ebooks/']").unwrap();
    let img_sel = Selector::parse("img").unwrap();
    let author_sel = Selector::parse("p.author a").unwrap();

    let mut results = Vec::new();
    for li in doc.select(&li_sel).take(24) {
        let Some(link) = li.select(&link_sel).next() else {
            continue;
        };
        let href = link.value().attr("href").unwrap_or_default();
        let external_id = href.trim_start_matches('/').to_string();
        let title = link.text().collect::<String>().trim().to_string();
        let author = li
            .select(&author_sel)
            .next()
            .map(|el| el.text().collect::<String>().trim().to_string())
            .unwrap_or_else(|| "Standard Ebooks".to_string());
        let cover_src = li
            .select(&img_sel)
            .next()
            .and_then(|img| img.value().attr("src"))
            .unwrap_or("");
        let cover_url = if cover_src.starts_with("http") {
            cover_src.to_string()
        } else if !cover_src.is_empty() {
            format!("{}{}", BASE_URL, cover_src)
        } else {
            String::new()
        };

        results.push(SourceSeries {
            external_id,
            source_id: "standardebooks".to_string(),
            title,
            author,
            cover_url,
            synopsis: String::new(),
            status: "completed".to_string(),
            media_type: MediaType::Novel,
            tags: vec!["Classic".to_string(), "Public Domain".to_string()],
            referer: Some(format!("{}/", BASE_URL)),
            is_mtl: false,
            comic_type: None,
        });
    }
    results
}

pub async fn get_popular(page: u32) -> Result<Vec<SourceSeries>> {
    let url = format!("{}/ebooks?page={}", BASE_URL, page.max(1));
    let html = client()?.get(&url).send().await?.text().await?;
    Ok(parse_list(&html))
}

pub async fn search(query: &str, page: u32) -> Result<Vec<SourceSeries>> {
    if query.trim().is_empty() {
        return get_popular(page).await;
    }
    let url = format!(
        "{}/ebooks?query={}&page={}",
        BASE_URL,
        query.trim().replace(' ', "+"),
        page.max(1)
    );
    let html = client()?.get(&url).send().await?.text().await?;
    Ok(parse_list(&html))
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    let base = external_id.trim_matches('/');
    Ok((1..=PARTS_PER_BOOK)
        .map(|part| SourceChapter {
            id: format!("{}/text/single-page|{}", base, part),
            number: part.to_string(),
            title: format!("Part {} of {}", part, PARTS_PER_BOOK),
            published_at: "Public Domain".to_string(),
            scanlator: "Standard Ebooks".to_string(),
            external_url: None,
        })
        .collect())
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let (path, part) = if let Some((p, idx)) = chapter_id.split_once('|') {
        (p.trim_start_matches('/').to_string(), idx.parse::<usize>().unwrap_or(1).clamp(1, PARTS_PER_BOOK))
    } else {
        (chapter_id.trim_start_matches('/').to_string(), 1)
    };

    if let Ok(guard) = cache().lock() {
        if let Some(paras) = guard.get(&path) {
            return Ok(ChapterContent {
                media_type: MediaType::Novel,
                pages: vec![],
                html_content: Some(slice_paragraphs(paras, PARTS_PER_BOOK, part)),
                referer: Some(format!("{}/", BASE_URL)),
                next_chapter_id: if part < PARTS_PER_BOOK {
                    Some(format!("{}|{}", path, part + 1))
                } else {
                    None
                },
                prev_chapter_id: if part > 1 {
                    Some(format!("{}|{}", path, part - 1))
                } else {
                    None
                },
            });
        }
    }

    let url = format!("{}/{}", BASE_URL, path);
    let html = client()?.get(&url).send().await?.text().await?;
    let paras = tokio::task::spawn_blocking(move || {
        let doc = Html::parse_document(&html);
        let body = Selector::parse("body")
            .ok()
            .and_then(|s| doc.select(&s).next())
            .map(|el| el.inner_html())
            .unwrap_or(html);
        let cleaned = sanitize_novel_html(&body);
        cleaned
            .split('\n')
            .map(str::trim)
            .filter(|l| !l.is_empty())
            .map(String::from)
            .collect::<Vec<_>>()
    })
    .await
    .map_err(|e| anyhow!("Failed to parse Standard Ebooks text: {}", e))?;

    if paras.is_empty() {
        return Err(anyhow!("Could not load Standard Ebooks text"));
    }

    let html_slice = slice_paragraphs(&paras, PARTS_PER_BOOK, part);
    if let Ok(mut guard) = cache().lock() {
        if guard.len() >= 4 {
            guard.clear();
        }
        guard.insert(path.clone(), paras);
    }

    Ok(ChapterContent {
        media_type: MediaType::Novel,
        pages: vec![],
        html_content: Some(html_slice),
        referer: Some(format!("{}/", BASE_URL)),
        next_chapter_id: if part < PARTS_PER_BOOK {
            Some(format!("{}|{}", path, part + 1))
        } else {
            None
        },
        prev_chapter_id: if part > 1 {
            Some(format!("{}|{}", path, part - 1))
        } else {
            None
        },
    })
}
