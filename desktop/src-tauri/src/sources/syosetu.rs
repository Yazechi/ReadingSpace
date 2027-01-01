use crate::models::{ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use crate::sources::sanitize_novel_html;
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use serde_json::Value;
use std::time::Duration;

pub const BASE_URL: &str = "https://ncode.syosetu.com";
const API_URL: &str = "https://api.syosetu.com/novelapi/api/";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(15))
        .build()?)
}

fn parse_item(item: &Value) -> Option<SourceSeries> {
    let ncode = item["ncode"].as_str()?.to_lowercase();
    let title = item["title"].as_str()?.to_string();
    let author = item["writer"].as_str().unwrap_or("Syosetu").to_string();
    let synopsis = item["story"].as_str().unwrap_or("").to_string();
    let end = item["end"].as_u64().unwrap_or(1);
    let status = if end == 0 { "completed" } else { "ongoing" }.to_string();

    Some(SourceSeries {
        external_id: ncode,
        source_id: "syosetu".to_string(),
        title,
        author,
        cover_url: String::new(),
        synopsis,
        status,
        media_type: MediaType::Novel,
        tags: vec!["JP".to_string(), "Web Novel".to_string()],
        referer: Some(format!("{}/", BASE_URL)),
        is_mtl: false,
        comic_type: None,
    })
}

pub async fn get_popular(page: u32) -> Result<Vec<SourceSeries>> {
    let st = (page.saturating_sub(1)) * 20 + 1;
    let url = format!("{}?out=json&lim=20&st={}&order=hyoka", API_URL, st);
    let resp: Value = client()?.get(&url).send().await?.json().await?;
    Ok(resp
        .as_array()
        .map(|arr| arr.iter().skip(1).filter_map(parse_item).collect())
        .unwrap_or_default())
}

pub async fn search(query: &str, page: u32) -> Result<Vec<SourceSeries>> {
    if query.trim().is_empty() {
        return get_popular(page).await;
    }
    let st = (page.saturating_sub(1)) * 20 + 1;
    let q = query.trim().replace(' ', "%20");
    let url = format!("{}?out=json&lim=20&st={}&word={}", API_URL, st, q);
    let resp: Value = client()?.get(&url).send().await?.json().await?;
    Ok(resp
        .as_array()
        .map(|arr| arr.iter().skip(1).filter_map(parse_item).collect())
        .unwrap_or_default())
}

pub async fn get_details(external_id: &str) -> Result<SourceSeries> {
    let url = format!("{}?out=json&ncode={}", API_URL, external_id.to_lowercase());
    let resp: Value = client()?.get(&url).send().await?.json().await?;
    resp.as_array()
        .and_then(|arr| arr.get(1))
        .and_then(parse_item)
        .ok_or_else(|| anyhow!("Syosetu novel not found"))
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    let ncode = external_id.to_lowercase();
    let url = format!("{}/{}/", BASE_URL, ncode);
    let html = client()?.get(&url).send().await?.text().await?;
    let doc = Html::parse_document(&html);

    let sel = Selector::parse("a.p-eplist__subtitle, .subtitle a").unwrap();
    let mut chapters = Vec::new();
    for (idx, a) in doc.select(&sel).enumerate() {
        let href = a.value().attr("href").unwrap_or_default().trim_matches('/').to_string();
        let title = a.text().collect::<String>().trim().to_string();
        let number = (idx + 1).to_string();
        chapters.push(SourceChapter {
            id: href,
            number,
            title,
            published_at: String::new(),
            scanlator: "Syosetu".to_string(),
            external_url: None,
        });
    }
    if chapters.is_empty() {
        chapters.push(SourceChapter {
            id: ncode,
            number: "1".to_string(),
            title: "Chapter 1".to_string(),
            published_at: String::new(),
            scanlator: "Syosetu".to_string(),
            external_url: None,
        });
    }
    Ok(chapters)
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let url = format!("{}/{}/", BASE_URL, chapter_id.trim_matches('/'));
    let html = client()?.get(&url).send().await?.text().await?;
    let doc = Html::parse_document(&html);
    let sel = Selector::parse(".js-novel-text.p-novel__text, #novel_honbun, .p-novel__body").unwrap();
    let body = doc
        .select(&sel)
        .map(|el| el.inner_html())
        .collect::<Vec<_>>()
        .join("\n");
    let body = sanitize_novel_html(&body);
    if body.is_empty() {
        return Err(anyhow!("Could not parse Syosetu chapter text"));
    }
    Ok(ChapterContent {
        media_type: MediaType::Novel,
        pages: vec![],
        html_content: Some(body),
        referer: Some(format!("{}/", BASE_URL)),
        next_chapter_id: None,
        prev_chapter_id: None,
    })
}
