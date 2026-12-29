use crate::models::{BrowseFilters, ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use std::time::Duration;

pub const BASE_URL: &str = "https://mangakatana.com";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(15))
        .build()?)
}

fn parse_items(html: &str, status_hint: Option<&str>) -> Vec<SourceSeries> {
    let doc = Html::parse_document(html);
    let item_sel = Selector::parse("#book_list .item").unwrap();
    let title_sel = Selector::parse(".title a").unwrap();
    let img_sel = Selector::parse(".wrap_img img").unwrap();
    let status_sel = Selector::parse(".status").unwrap();
    let genre_sel = Selector::parse(".genres a").unwrap();

    let mut results = Vec::new();
    for item in doc.select(&item_sel) {
        let Some(link) = item.select(&title_sel).next() else {
            continue;
        };
        let href = link.value().attr("href").unwrap_or_default();
        let external_id = href
            .trim_start_matches(BASE_URL)
            .trim_start_matches('/')
            .to_string();
        if external_id.is_empty() {
            continue;
        }
        let title = link.text().collect::<String>().trim().to_string();
        let cover_url = item
            .select(&img_sel)
            .next()
            .and_then(|img| img.value().attr("src").or_else(|| img.value().attr("data-src")))
            .unwrap_or("")
            .to_string();
        let status = item
            .select(&status_sel)
            .next()
            .map(|el| el.text().collect::<String>().trim().to_lowercase())
            .unwrap_or_else(|| "ongoing".to_string());

        if let Some(target) = status_hint.filter(|s| !s.is_empty()) {
            let norm = target.to_lowercase();
            let check = if norm == "complete" { "completed" } else { &norm };
            if !status.contains(check) {
                continue;
            }
        }

        let tags: Vec<String> = item
            .select(&genre_sel)
            .map(|el| el.text().collect::<String>().trim().to_string())
            .take(6)
            .collect();

        results.push(SourceSeries {
            external_id,
            source_id: "mangakatana".to_string(),
            title,
            author: "MangaKatana".to_string(),
            cover_url,
            synopsis: String::new(),
            status,
            media_type: MediaType::Manga,
            tags,
            referer: Some(format!("{}/", BASE_URL)),
            is_mtl: false,
            comic_type: Some("Manga".to_string()),
        });
        if results.len() >= 28 {
            break;
        }
    }
    results
}

pub async fn get_popular(page: u32, filters: Option<&BrowseFilters>) -> Result<Vec<SourceSeries>> {
    let default_f = BrowseFilters::default();
    let f = filters.unwrap_or(&default_f);
    let url = if let Some(ref g) = f.genre.as_ref().filter(|s| !s.is_empty()) {
        let slug = g.trim().to_lowercase().replace(' ', "-");
        if page > 1 {
            format!("{}/genre/{}/page/{}", BASE_URL, slug, page)
        } else {
            format!("{}/genre/{}", BASE_URL, slug)
        }
    } else if page > 1 {
        format!("{}/page/{}", BASE_URL, page)
    } else {
        BASE_URL.to_string()
    };
    let html = client()?.get(&url).send().await?.text().await?;
    Ok(parse_items(&html, f.status.as_deref()))
}

pub async fn search(query: &str, page: u32, filters: Option<&BrowseFilters>) -> Result<Vec<SourceSeries>> {
    let default_f = BrowseFilters::default();
    let f = filters.unwrap_or(&default_f);
    if query.trim().is_empty() {
        return get_popular(page, Some(f)).await;
    }
    let q = query.trim().replace(' ', "+");
    let url = format!("{}/?search={}&search_by=book_name", BASE_URL, q);
    let resp = client()?.get(&url).send().await?;
    let final_url = resp.url().to_string();
    let html = resp.text().await?;

    if final_url.contains("/manga/") && !html.contains("id=\"book_list\"") {
        let external_id = final_url
            .trim_start_matches(BASE_URL)
            .trim_start_matches('/')
            .to_string();
        if let Ok(details) = get_details_from_html(&external_id, &html) {
            return Ok(vec![details]);
        }
    }
    let mut items = parse_items(&html, f.status.as_deref());
    if let Some(ref g) = f.genre.as_ref().filter(|s| !s.is_empty()) {
        let target = g.to_lowercase();
        items.retain(|it| it.tags.iter().any(|t| t.to_lowercase().contains(&target)));
    }
    Ok(items)
}

fn get_details_from_html(external_id: &str, html: &str) -> Result<SourceSeries> {
    let doc = Html::parse_document(html);
    let title = Selector::parse("h1.heading")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .map(|el| el.text().collect::<String>().trim().to_string())
        .unwrap_or_else(|| external_id.to_string());
    let cover_url = Selector::parse(".media .cover img")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .and_then(|el| el.value().attr("src"))
        .unwrap_or("")
        .to_string();
    let synopsis = Selector::parse(".summary p")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .map(|el| el.text().collect::<String>().trim().to_string())
        .unwrap_or_default();
    let author = Selector::parse(".authors a")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .map(|el| el.text().collect::<String>().trim().to_string())
        .unwrap_or_else(|| "MangaKatana".to_string());
    Ok(SourceSeries {
        external_id: external_id.to_string(),
        source_id: "mangakatana".to_string(),
        title,
        author,
        cover_url,
        synopsis,
        status: "ongoing".to_string(),
        media_type: MediaType::Manga,
        tags: vec![],
        referer: Some(format!("{}/", BASE_URL)),
        is_mtl: false,
        comic_type: Some("Manga".to_string()),
    })
}

pub async fn get_details(external_id: &str) -> Result<SourceSeries> {
    let url = format!("{}/{}", BASE_URL, external_id.trim_start_matches('/'));
    let html = client()?.get(&url).send().await?.text().await?;
    get_details_from_html(external_id, &html)
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    let url = format!("{}/{}", BASE_URL, external_id.trim_start_matches('/'));
    let html = client()?.get(&url).send().await?.text().await?;
    let doc = Html::parse_document(&html);
    let sel = Selector::parse(".chapters .chapter a[href]").unwrap();

    let mut chapters = Vec::new();
    for (idx, a) in doc.select(&sel).enumerate() {
        let href = a.value().attr("href").unwrap_or_default();
        let title = a.text().collect::<String>().trim().to_string();
        let id = href
            .trim_start_matches(BASE_URL)
            .trim_start_matches('/')
            .to_string();
        let number = title
            .split(|c: char| !c.is_ascii_digit() && c != '.')
            .find(|s| !s.is_empty())
            .map(String::from)
            .unwrap_or_else(|| (idx + 1).to_string());
        chapters.push(SourceChapter {
            id,
            number,
            title,
            published_at: String::new(),
            scanlator: "MangaKatana".to_string(),
            external_url: None,
        });
    }
    Ok(chapters)
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let url = if chapter_id.starts_with("http") {
        chapter_id.to_string()
    } else {
        format!("{}/{}", BASE_URL, chapter_id.trim_start_matches('/'))
    };
    let html = client()?
        .get(&url)
        .header("Referer", format!("{}/", BASE_URL))
        .send()
        .await?
        .text()
        .await?;

    let mut pages = Vec::new();
    if let Some(start) = html.find("var thzq=[") {
        let rest = &html[start + 10..];
        if let Some(end) = rest.find(']') {
            for part in rest[..end].split(',') {
                let cleaned = part.trim().trim_matches('\'').trim_matches('"').trim();
                if cleaned.starts_with("http") {
                    pages.push(cleaned.to_string());
                }
            }
        }
    }

    if pages.is_empty() {
        let doc = Html::parse_document(&html);
        if let Ok(sel) = Selector::parse("#imgs img[data-src], #imgs img[src]") {
            pages = doc
                .select(&sel)
                .filter_map(|el| el.value().attr("data-src").or_else(|| el.value().attr("src")))
                .filter(|s| s.starts_with("http"))
                .map(String::from)
                .collect();
        }
    }

    if pages.is_empty() {
        return Err(anyhow!("No images found on MangaKatana chapter page."));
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
