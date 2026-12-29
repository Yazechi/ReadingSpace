use crate::models::{ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use std::time::Duration;

pub const BASE_URL: &str = "https://standardebooks.org";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(15))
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
    Ok(vec![SourceChapter {
        id: format!("{}/text/single-page", external_id.trim_matches('/')),
        number: "1".to_string(),
        title: "Full Ebook".to_string(),
        published_at: String::new(),
        scanlator: "Standard Ebooks".to_string(),
        external_url: None,
    }])
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let url = format!("{}/{}", BASE_URL, chapter_id.trim_start_matches('/'));
    let html = client()?.get(&url).send().await?.text().await?;
    let doc = Html::parse_document(&html);
    let body = Selector::parse("body")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .map(|el| el.inner_html())
        .ok_or_else(|| anyhow!("Could not load Standard Ebooks text"))?;

    Ok(ChapterContent {
        media_type: MediaType::Novel,
        pages: vec![],
        html_content: Some(body),
        referer: Some(format!("{}/", BASE_URL)),
        next_chapter_id: None,
        prev_chapter_id: None,
    })
}
