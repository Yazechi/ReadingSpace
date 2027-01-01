use crate::models::{ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use crate::sources::{escape_html, sanitize_novel_html, slice_paragraphs};
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use serde_json::Value;
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};
use std::time::Duration;

pub const BASE_URL: &str = "https://gutendex.com";
const PARTS_PER_BOOK: usize = 10;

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

fn parse_book(b: &Value) -> Option<SourceSeries> {
    let id = b["id"].as_u64()?;
    let title = b["title"].as_str()?.to_string();
    let author = b["authors"]
        .as_array()
        .and_then(|arr| arr.first())
        .and_then(|a| a["name"].as_str())
        .unwrap_or("Project Gutenberg")
        .to_string();
    let cover_url = b["formats"]["image/jpeg"].as_str().unwrap_or("").to_string();
    let tags = b["subjects"]
        .as_array()
        .map(|arr| {
            arr.iter()
                .filter_map(|s| s.as_str().map(String::from))
                .take(4)
                .collect()
        })
        .unwrap_or_default();

    Some(SourceSeries {
        external_id: id.to_string(),
        source_id: "gutendex".to_string(),
        title,
        author,
        cover_url,
        synopsis: String::new(),
        status: "completed".to_string(),
        media_type: MediaType::Novel,
        tags,
        referer: Some("https://www.gutenberg.org/".to_string()),
        is_mtl: false,
        comic_type: None,
    })
}

pub async fn get_popular(page: u32) -> Result<Vec<SourceSeries>> {
    let url = format!("{}/books/?page={}&sort=popular&languages=en", BASE_URL, page.max(1));
    let resp: Value = client()?.get(&url).send().await?.json().await?;
    Ok(resp["results"]
        .as_array()
        .map(|arr| arr.iter().filter_map(parse_book).collect())
        .unwrap_or_default())
}

pub async fn search(query: &str, page: u32) -> Result<Vec<SourceSeries>> {
    if query.trim().is_empty() {
        return get_popular(page).await;
    }
    let q = query.trim().replace(' ', "%20");
    let url = format!("{}/books/?search={}&page={}&languages=en", BASE_URL, q, page.max(1));
    let resp: Value = client()?.get(&url).send().await?.json().await?;
    Ok(resp["results"]
        .as_array()
        .map(|arr| arr.iter().filter_map(parse_book).collect())
        .unwrap_or_default())
}

pub async fn get_details(external_id: &str) -> Result<SourceSeries> {
    let url = format!("{}/books/{}", BASE_URL, external_id);
    let resp: Value = client()?.get(&url).send().await?.json().await?;
    parse_book(&resp).ok_or_else(|| anyhow!("Book not found on Gutendex"))
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    Ok((1..=PARTS_PER_BOOK)
        .map(|part| SourceChapter {
            id: format!("{}|{}", external_id, part),
            number: part.to_string(),
            title: format!("Part {} of {}", part, PARTS_PER_BOOK),
            published_at: "Public Domain".to_string(),
            scanlator: "Project Gutenberg".to_string(),
            external_url: None,
        })
        .collect())
}

fn split_to_paragraphs(raw: &str, is_html: bool) -> Vec<String> {
    if is_html {
        let cleaned = sanitize_novel_html(raw);
        let parts: Vec<String> = cleaned
            .split('\n')
            .map(str::trim)
            .filter(|l| !l.is_empty())
            .map(String::from)
            .collect();
        if !parts.is_empty() {
            return parts;
        }
    }
    // Plain text fallback — strip Gutenberg header/footer boilerplate
    let body = raw
        .split_once("*** START OF")
        .map(|(_, rest)| rest.split_once("***").map(|(_, b)| b).unwrap_or(rest))
        .unwrap_or(raw);
    let body = body.split("*** END OF").next().unwrap_or(body);
    let normalized = body.replace("\r\n", "\n");
    normalized
        .split("\n\n")
        .map(|p| p.replace('\n', " ").trim().to_string())
        .filter(|p| !p.is_empty())
        .map(|p| {
            // Split oversized single paragraphs so rendering stays silky smooth
            if p.len() > 1400 {
                p.chars()
                    .collect::<Vec<_>>()
                    .chunks(1200)
                    .map(|c| format!("<p>{}</p>", escape_html(&c.iter().collect::<String>())))
                    .collect::<Vec<_>>()
                    .join("\n")
            } else {
                format!("<p>{}</p>", escape_html(&p))
            }
        })
        .collect()
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let (book_id, part) = if let Some((id, p)) = chapter_id.split_once('|') {
        (id.to_string(), p.parse::<usize>().unwrap_or(1).clamp(1, PARTS_PER_BOOK))
    } else {
        (chapter_id.to_string(), 1)
    };

    if let Ok(guard) = cache().lock() {
        if let Some(paras) = guard.get(&book_id) {
            return Ok(ChapterContent {
                media_type: MediaType::Novel,
                pages: vec![],
                html_content: Some(slice_paragraphs(paras, PARTS_PER_BOOK, part)),
                referer: Some("https://www.gutenberg.org/".to_string()),
                next_chapter_id: if part < PARTS_PER_BOOK {
                    Some(format!("{}|{}", book_id, part + 1))
                } else {
                    None
                },
                prev_chapter_id: if part > 1 {
                    Some(format!("{}|{}", book_id, part - 1))
                } else {
                    None
                },
            });
        }
    }

    let meta: Value = client()?
        .get(format!("{}/books/{}", BASE_URL, book_id))
        .send()
        .await?
        .json()
        .await?;

    let formats = &meta["formats"];
    let html_url = formats["text/html"]
        .as_str()
        .or_else(|| formats["text/html; charset=utf-8"].as_str());
    let plain_url = formats["text/plain; charset=utf-8"]
        .as_str()
        .or_else(|| formats["text/plain; charset=us-ascii"].as_str())
        .or_else(|| formats["text/plain"].as_str());

    let (target_url, is_html) = if let Some(u) = html_url {
        (u, true)
    } else if let Some(u) = plain_url {
        (u, false)
    } else {
        return Err(anyhow!("No readable HTML or plain-text version available for this Gutenberg book."));
    };

    let resp = client()?.get(target_url).send().await?;
    let raw = resp.text().await?;
    if raw.is_empty() {
        return Err(anyhow!("Gutenberg returned an empty book file."));
    }
    let paras = tokio::task::spawn_blocking(move || {
        // Avoid massive DOM allocations on gigantic (>4MB) HTML books by extracting text paragraphs safely
        if is_html && raw.len() > 2_000_000 {
            let doc = Html::parse_document(&raw);
            if let Ok(sel) = Selector::parse("p") {
                let list: Vec<String> = doc
                    .select(&sel)
                    .map(|el| el.text().collect::<String>().trim().to_string())
                    .filter(|t| !t.is_empty())
                    .map(|t| format!("<p>{}</p>", escape_html(&t)))
                    .collect();
                if !list.is_empty() {
                    return list;
                }
            }
        }
        split_to_paragraphs(&raw, is_html)
    })
    .await
    .map_err(|e| anyhow!("Failed to process book: {}", e))?;

    let html_slice = slice_paragraphs(&paras, PARTS_PER_BOOK, part);

    if let Ok(mut guard) = cache().lock() {
        if guard.len() >= 4 {
            guard.clear();
        }
        guard.insert(book_id.clone(), paras);
    }

    Ok(ChapterContent {
        media_type: MediaType::Novel,
        pages: vec![],
        html_content: Some(html_slice),
        referer: Some("https://www.gutenberg.org/".to_string()),
        next_chapter_id: if part < PARTS_PER_BOOK {
            Some(format!("{}|{}", book_id, part + 1))
        } else {
            None
        },
        prev_chapter_id: if part > 1 {
            Some(format!("{}|{}", book_id, part - 1))
        } else {
            None
        },
    })
}
