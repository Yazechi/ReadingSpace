use crate::models::{ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use serde_json::Value;
use std::time::Duration;

pub const BASE_URL: &str = "https://gutendex.com";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(15))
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
    let url = format!("{}/books/?page={}&sort=popular", BASE_URL, page.max(1));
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
    let url = format!("{}/books/?search={}&page={}", BASE_URL, q, page.max(1));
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
    Ok(vec![SourceChapter {
        id: external_id.to_string(),
        number: "1".to_string(),
        title: "Full Book".to_string(),
        published_at: String::new(),
        scanlator: "Project Gutenberg".to_string(),
        external_url: None,
    }])
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let meta: Value = client()?
        .get(format!("{}/books/{}", BASE_URL, chapter_id))
        .send()
        .await?
        .json()
        .await?;

    let html_url = meta["formats"]["text/html"]
        .as_str()
        .or_else(|| meta["formats"]["text/html; charset=utf-8"].as_str())
        .ok_or_else(|| anyhow!("No HTML version available for this Gutenberg book"))?;

    let raw_html = client()?.get(html_url).send().await?.text().await?;
    let doc = Html::parse_document(&raw_html);
    let body_html = Selector::parse("body")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .map(|el| el.inner_html())
        .unwrap_or(raw_html);

    Ok(ChapterContent {
        media_type: MediaType::Novel,
        pages: vec![],
        html_content: Some(body_html),
        referer: Some("https://www.gutenberg.org/".to_string()),
        next_chapter_id: None,
        prev_chapter_id: None,
    })
}
