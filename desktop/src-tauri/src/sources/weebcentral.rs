use crate::models::{ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use std::time::Duration;

pub const BASE_URL: &str = "https://weebcentral.com";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(15))
        .build()?)
}

fn encode_query(s: &str) -> String {
    s.bytes()
        .map(|b| match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                (b as char).to_string()
            }
            b' ' => "+".to_string(),
            _ => format!("%{:02X}", b),
        })
        .collect()
}

fn parse_search_html(html: &str) -> Vec<SourceSeries> {
    let doc = Html::parse_document(html);
    let article_sel = Selector::parse("article.bg-base-300, article").unwrap();
    let link_sel = Selector::parse("a[href*='/series/']").unwrap();
    let img_sel = Selector::parse("img").unwrap();
    let source_sel = Selector::parse("source[srcset]").unwrap();
    let title_sel = Selector::parse(".text-ellipsis, .font-semibold, div.line-clamp-1").unwrap();

    let mut seen = std::collections::HashSet::new();
    let mut results = Vec::new();

    for art in doc.select(&article_sel) {
        let Some(link) = art.select(&link_sel).next() else {
            continue;
        };
        let href = link.value().attr("href").unwrap_or_default();
        let Some(after) = href.split("/series/").nth(1) else {
            continue;
        };
        let parts: Vec<&str> = after.split('/').collect();
        let id = parts.first().copied().unwrap_or_default().trim();
        if id.is_empty() || !seen.insert(id.to_string()) {
            continue;
        }
        let slug = parts.get(1).copied().unwrap_or("");
        let external_id = if slug.is_empty() {
            id.to_string()
        } else {
            format!("{}/{}", id, slug)
        };

        let img_el = art.select(&img_sel).next();
        let cover_url = art
            .select(&source_sel)
            .next()
            .and_then(|s| s.value().attr("srcset"))
            .map(|s| s.split_whitespace().next().unwrap_or("").to_string())
            .filter(|s| !s.is_empty())
            .or_else(|| img_el.and_then(|i| i.value().attr("src")).map(String::from))
            .unwrap_or_default();

        let title = img_el
            .and_then(|i| i.value().attr("alt"))
            .map(|a| a.trim_end_matches(" cover").trim().to_string())
            .filter(|s| !s.is_empty())
            .or_else(|| {
                art.select(&title_sel)
                    .next()
                    .map(|el| el.text().collect::<String>().trim().to_string())
                    .filter(|s| !s.is_empty())
            })
            .unwrap_or_else(|| slug.replace('-', " "));

        results.push(SourceSeries {
            external_id,
            source_id: "weebcentral".to_string(),
            title,
            author: "WeebCentral".to_string(),
            cover_url,
            synopsis: String::new(),
            status: "ongoing".to_string(),
            media_type: MediaType::Manga,
            tags: vec![],
            referer: Some(format!("{}/", BASE_URL)),
        });
        if results.len() >= 24 {
            break;
        }
    }
    results
}

pub async fn get_popular(page: u32) -> Result<Vec<SourceSeries>> {
    let offset = (page.saturating_sub(1)) * 32;
    let url = format!(
        "{}/search/data?sort=Popularity&order=Descending&display_mode=Full+Display&offset={}",
        BASE_URL, offset
    );
    let html = client()?
        .get(&url)
        .header("Referer", format!("{}/", BASE_URL))
        .header("HX-Request", "true")
        .send()
        .await?
        .text()
        .await?;
    Ok(parse_search_html(&html))
}

pub async fn search(query: &str, page: u32) -> Result<Vec<SourceSeries>> {
    if query.trim().is_empty() {
        return get_popular(page).await;
    }
    let offset = (page.saturating_sub(1)) * 32;
    let url = format!(
        "{}/search/data?text={}&display_mode=Full+Display&offset={}",
        BASE_URL,
        encode_query(query.trim()),
        offset
    );
    let html = client()?
        .get(&url)
        .header("Referer", format!("{}/", BASE_URL))
        .header("HX-Request", "true")
        .send()
        .await?
        .text()
        .await?;
    Ok(parse_search_html(&html))
}

pub async fn get_details(external_id: &str) -> Result<SourceSeries> {
    let url = format!("{}/series/{}", BASE_URL, external_id.trim_start_matches('/'));
    let html = client()?.get(&url).send().await?.text().await?;
    let doc = Html::parse_document(&html);

    let title = Selector::parse("h1")
        .ok()
        .and_then(|sel| doc.select(&sel).next())
        .map(|el| el.text().collect::<String>().trim().to_string())
        .unwrap_or_else(|| external_id.to_string());

    let synopsis = Selector::parse("section p")
        .ok()
        .and_then(|sel| {
            doc.select(&sel)
                .map(|el| el.text().collect::<String>().trim().to_string())
                .find(|t| t.len() > 40)
        })
        .unwrap_or_default();

    let cover_url = Selector::parse("picture img[src], img[src*='cover']")
        .ok()
        .and_then(|sel| doc.select(&sel).next())
        .and_then(|el| el.value().attr("src"))
        .unwrap_or("")
        .to_string();

    Ok(SourceSeries {
        external_id: external_id.to_string(),
        source_id: "weebcentral".to_string(),
        title,
        author: "WeebCentral".to_string(),
        cover_url,
        synopsis,
        status: "ongoing".to_string(),
        media_type: MediaType::Manga,
        tags: vec![],
        referer: Some(format!("{}/", BASE_URL)),
    })
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    let series_id = external_id.split('/').next().unwrap_or(external_id);
    let url = format!("{}/series/{}/full-chapter-list", BASE_URL, series_id);
    let referer = format!("{}/series/{}", BASE_URL, external_id.trim_start_matches('/'));

    let html = client()?
        .get(&url)
        .header("Referer", &referer)
        .header("HX-Request", "true")
        .send()
        .await?
        .text()
        .await?;

    let doc = Html::parse_document(&html);
    let link_sel = Selector::parse("a[href*='/chapters/']").unwrap();
    let time_sel = Selector::parse("time").unwrap();
    let span_sel = Selector::parse("span.grow span, span.flex span").unwrap();

    let mut chapters = Vec::new();
    let mut seen = std::collections::HashSet::new();

    for a in doc.select(&link_sel) {
        let href = a.value().attr("href").unwrap_or_default();
        let Some(after) = href.split("/chapters/").nth(1) else {
            continue;
        };
        let cid = after.split('/').next().unwrap_or("").split('?').next().unwrap_or("");
        if cid.is_empty() || !seen.insert(cid.to_string()) {
            continue;
        }
        let raw_text = a
            .select(&span_sel)
            .next()
            .map(|el| el.text().collect::<String>().trim().to_string())
            .filter(|s| !s.is_empty())
            .unwrap_or_else(|| a.text().collect::<String>().lines().next().unwrap_or("").trim().to_string());

        let number = extract_chapter_number(&raw_text, chapters.len() + 1);
        let published_at = a
            .select(&time_sel)
            .next()
            .and_then(|t| t.value().attr("datetime"))
            .unwrap_or("")
            .to_string();

        chapters.push(SourceChapter {
            id: cid.to_string(),
            number,
            title: raw_text,
            published_at,
            scanlator: "WeebCentral".to_string(),
            external_url: None,
        });
    }
    if chapters.is_empty() {
        return Err(anyhow!("No chapters returned by WeebCentral for {}", external_id));
    }
    Ok(chapters)
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let cid = chapter_id
        .trim_start_matches('/')
        .trim_start_matches("chapters/")
        .split('/')
        .next()
        .unwrap_or(chapter_id);
    let url = format!(
        "{}/chapters/{}/images?is_prev=False&current_page=1&reading_style=long_strip",
        BASE_URL, cid
    );
    let referer = format!("{}/chapters/{}", BASE_URL, cid);

    let html = client()?
        .get(&url)
        .header("Referer", &referer)
        .header("HX-Request", "true")
        .send()
        .await?
        .text()
        .await?;

    let doc = Html::parse_document(&html);
    let img_sel = Selector::parse("img[src]").unwrap();
    let pages: Vec<String> = doc
        .select(&img_sel)
        .filter_map(|img| img.value().attr("src"))
        .filter(|src| src.starts_with("http"))
        .map(String::from)
        .collect();

    if pages.is_empty() {
        return Err(anyhow!("WeebCentral returned 0 images for chapter {}", cid));
    }

    Ok(ChapterContent {
        media_type: MediaType::Manga,
        pages,
        html_content: None,
        referer: Some(format!("{}/", BASE_URL)),
        next_chapter_id: None,
        prev_chapter_id: None,
    })
}

fn extract_chapter_number(title: &str, fallback: usize) -> String {
    let tokens: Vec<&str> = title.split_whitespace().collect();
    for t in tokens.iter().rev() {
        let cleaned = t.trim_matches(|c: char| !c.is_ascii_digit() && c != '.');
        if !cleaned.is_empty() && cleaned.chars().any(|c| c.is_ascii_digit()) {
            return cleaned.to_string();
        }
    }
    fallback.to_string()
}
