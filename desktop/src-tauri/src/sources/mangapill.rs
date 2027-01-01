use crate::models::{BrowseFilters, ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use std::time::Duration;

pub const BASE_URL: &str = "https://mangapill.com";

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

fn parse_cards(html: &str, filters: &BrowseFilters) -> Vec<SourceSeries> {
    let doc = Html::parse_document(html);
    let card_sel = Selector::parse("div.grid > div, div.my-3 > div").unwrap();
    let link_sel = Selector::parse("a[href^='/manga/']").unwrap();
    let img_sel = Selector::parse("img").unwrap();
    let title_sel = Selector::parse("div.font-black, div.leading-tight, div.text-secondary").unwrap();

    let mut seen = std::collections::HashSet::new();
    let mut results = Vec::new();

    for card in doc.select(&card_sel) {
        let Some(link) = card.select(&link_sel).next() else {
            continue;
        };
        let href = link.value().attr("href").unwrap_or_default();
        let ext = href.trim_start_matches('/').to_string();
        if ext.is_empty() || !ext.starts_with("manga/") || !seen.insert(ext.clone()) {
            continue;
        }
        let img = card.select(&img_sel).next();
        let cover_url = img
            .and_then(|i| i.value().attr("data-src").or_else(|| i.value().attr("src")))
            .unwrap_or("")
            .to_string();

        let title = card
            .select(&title_sel)
            .next()
            .map(|el| el.text().collect::<String>().trim().to_string())
            .filter(|s| !s.is_empty())
            .or_else(|| img.and_then(|i| i.value().attr("alt")).map(String::from))
            .unwrap_or_else(|| ext.split('/').last().unwrap_or("Untitled").replace('-', " "));

        let full_text = card.text().collect::<String>().to_lowercase();
        let status = if full_text.contains("finished") || full_text.contains("complete") {
            "completed".to_string()
        } else if full_text.contains("hiatus") {
            "hiatus".to_string()
        } else {
            "ongoing".to_string()
        };

        let comic_type = if full_text.contains("manhwa") {
            Some("Manhwa".to_string())
        } else if full_text.contains("manhua") {
            Some("Manhua".to_string())
        } else {
            Some("Manga".to_string())
        };

        if let Some(ref st) = filters.status.as_ref().filter(|s| !s.is_empty()) {
            let norm = if st.eq_ignore_ascii_case("complete") {
                "completed"
            } else {
                st.as_str()
            };
            if !status.contains(&norm.to_lowercase()) {
                continue;
            }
        }

        results.push(SourceSeries {
            external_id: ext,
            source_id: "mangapill".to_string(),
            title,
            author: "MangaPill".to_string(),
            cover_url,
            synopsis: String::new(),
            status,
            media_type: MediaType::Manga,
            tags: vec![],
            referer: Some(format!("{}/", BASE_URL)),
            is_mtl: false,
            comic_type,
        });
        if results.len() >= 36 {
            break;
        }
    }
    results
}

pub async fn get_popular(page: u32, filters: Option<&BrowseFilters>) -> Result<Vec<SourceSeries>> {
    let default_f = BrowseFilters::default();
    let f = filters.unwrap_or(&default_f);
    let mut url = format!("{}/search?q=&page={}", BASE_URL, page.max(1));
    if let Some(ref ct) = f.comic_type.as_ref().filter(|s| !s.is_empty()) {
        url.push_str("&type=");
        url.push_str(&encode_query(&ct.to_lowercase()));
    }
    if let Some(ref st) = f.status.as_ref().filter(|s| !s.is_empty()) {
        let mapped = match st.to_lowercase().as_str() {
            "ongoing" => "publishing",
            "completed" | "complete" => "finished",
            "hiatus" => "on+hiatus",
            "canceled" | "cancelled" => "discontinued",
            _ => "",
        };
        if !mapped.is_empty() {
            url.push_str("&status=");
            url.push_str(mapped);
        }
    }
    if let Some(ref g) = f.genre.as_ref().filter(|s| !s.is_empty()) {
        url.push_str("&genre=");
        url.push_str(&encode_query(g));
    }
    let resp = client()?.get(&url).header("Referer", format!("{}/", BASE_URL)).send().await?;
    let status = resp.status();
    let html = resp.text().await?;
    if status.as_u16() == 403 || status.as_u16() == 503 || html.contains("Just a moment...") {
        return Err(anyhow!("MangaPill is blocked by Cloudflare ({}). Switch to WeebCentral or MangaKatana.", status));
    }
    Ok(parse_cards(&html, f))
}

pub async fn search(query: &str, page: u32, filters: Option<&BrowseFilters>) -> Result<Vec<SourceSeries>> {
    let default_f = BrowseFilters::default();
    let f = filters.unwrap_or(&default_f);
    if query.trim().is_empty() {
        return get_popular(page, Some(f)).await;
    }
    let mut url = format!(
        "{}/search?q={}&page={}",
        BASE_URL,
        encode_query(query.trim()),
        page.max(1)
    );
    if let Some(ref ct) = f.comic_type.as_ref().filter(|s| !s.is_empty()) {
        url.push_str("&type=");
        url.push_str(&encode_query(&ct.to_lowercase()));
    }
    if let Some(ref g) = f.genre.as_ref().filter(|s| !s.is_empty()) {
        url.push_str("&genre=");
        url.push_str(&encode_query(g));
    }
    let resp = client()?.get(&url).header("Referer", format!("{}/", BASE_URL)).send().await?;
    let status = resp.status();
    let html = resp.text().await?;
    if status.as_u16() == 403 || status.as_u16() == 503 || html.contains("Just a moment...") {
        return Err(anyhow!("MangaPill is blocked by Cloudflare ({}). Switch to WeebCentral or MangaKatana.", status));
    }
    Ok(parse_cards(&html, f))
}

pub async fn get_details(external_id: &str) -> Result<SourceSeries> {
    let url = format!("{}/{}", BASE_URL, external_id.trim_start_matches('/'));
    let html = client()?.get(&url).header("Referer", format!("{}/", BASE_URL)).send().await?.text().await?;
    let doc = Html::parse_document(&html);

    let title = Selector::parse("h1")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .map(|el| el.text().collect::<String>().trim().to_string())
        .unwrap_or_else(|| external_id.to_string());
    let cover_url = Selector::parse("img[data-src], img[src]")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .and_then(|el| el.value().attr("data-src").or_else(|| el.value().attr("src")))
        .unwrap_or("")
        .to_string();
    let synopsis = Selector::parse("p.text-sm")
        .ok()
        .and_then(|s| {
            doc.select(&s)
                .map(|el| el.text().collect::<String>().trim().to_string())
                .find(|t| t.len() > 30)
        })
        .unwrap_or_default();
    let tags = Selector::parse("a[href*='genre=']")
        .ok()
        .map(|s| {
            doc.select(&s)
                .map(|el| el.text().collect::<String>().trim().to_string())
                .filter(|t| !t.is_empty())
                .take(8)
                .collect()
        })
        .unwrap_or_default();

    Ok(SourceSeries {
        external_id: external_id.to_string(),
        source_id: "mangapill".to_string(),
        title,
        author: "MangaPill".to_string(),
        cover_url,
        synopsis,
        status: "ongoing".to_string(),
        media_type: MediaType::Manga,
        tags,
        referer: Some(format!("{}/", BASE_URL)),
        is_mtl: false,
        comic_type: Some("Manga".to_string()),
    })
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    let url = format!("{}/{}", BASE_URL, external_id.trim_start_matches('/'));
    let html = client()?.get(&url).header("Referer", format!("{}/", BASE_URL)).send().await?.text().await?;
    let doc = Html::parse_document(&html);
    let sel = Selector::parse("#chapters a[href^='/chapters/'], a[href^='/chapters/']").unwrap();

    let mut seen = std::collections::HashSet::new();
    let mut chapters = Vec::new();
    for a in doc.select(&sel) {
        let href = a.value().attr("href").unwrap_or_default().trim_start_matches('/').to_string();
        if href.is_empty() || !seen.insert(href.clone()) {
            continue;
        }
        let title = a.text().collect::<String>().trim().to_string();
        let number = title
            .split(|c: char| !c.is_ascii_digit() && c != '.')
            .find(|s| !s.is_empty())
            .map(String::from)
            .unwrap_or_else(|| (chapters.len() + 1).to_string());
        chapters.push(SourceChapter {
            id: href,
            number,
            title,
            published_at: String::new(),
            scanlator: "MangaPill".to_string(),
            external_url: None,
        });
    }
    if chapters.is_empty() {
        return Err(anyhow!("No chapters found on MangaPill for {}", external_id));
    }
    Ok(chapters)
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let url = if chapter_id.starts_with("http") {
        chapter_id.to_string()
    } else {
        format!("{}/{}", BASE_URL, chapter_id.trim_start_matches('/'))
    };
    let html = client()?.get(&url).header("Referer", format!("{}/", BASE_URL)).send().await?.text().await?;
    let doc = Html::parse_document(&html);
    let sel = Selector::parse("chapter-page img, picture img, img.js-page").unwrap();
    let pages: Vec<String> = doc
        .select(&sel)
        .filter_map(|el| el.value().attr("data-src").or_else(|| el.value().attr("src")))
        .filter(|s| s.starts_with("http"))
        .map(String::from)
        .collect();

    if pages.is_empty() {
        return Err(anyhow!("MangaPill returned 0 images for chapter {}", chapter_id));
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
