use crate::models::{BrowseFilters, ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use crate::sources::sanitize_novel_html;
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use std::time::Duration;

pub const BASE_URL: &str = "https://freewebnovel.com";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(15))
        .build()?)
}

fn check_cf(status: reqwest::StatusCode, html: &str) -> Result<()> {
    if status.as_u16() == 403 || status.as_u16() == 503 || html.contains("Just a moment...") {
        return Err(anyhow!(
            "FreeWebNovel is protected by Cloudflare ({}). Switch to NovelBuddy or Project Gutenberg.",
            status
        ));
    }
    Ok(())
}

fn parse_list(html: &str, filters: &BrowseFilters) -> Vec<SourceSeries> {
    let doc = Html::parse_document(html);
    let row_sel = Selector::parse(".li-row, .list-novel .row").unwrap();
    let link_sel = Selector::parse("h3.tit a, .novel-title a, a[href^='/novel/']").unwrap();
    let img_sel = Selector::parse("img").unwrap();

    let mut seen = std::collections::HashSet::new();
    let mut results = Vec::new();
    for row in doc.select(&row_sel) {
        let Some(link) = row.select(&link_sel).next() else {
            continue;
        };
        let href = link.value().attr("href").unwrap_or_default();
        let ext = href
            .trim_start_matches(BASE_URL)
            .trim_start_matches('/')
            .trim_end_matches(".html")
            .to_string();
        if ext.is_empty() || !seen.insert(ext.clone()) {
            continue;
        }
        let title = link
            .value()
            .attr("title")
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(String::from)
            .unwrap_or_else(|| link.text().collect::<String>().trim().to_string());
        if title.is_empty() {
            continue;
        }
        let raw_cover = row
            .select(&img_sel)
            .next()
            .and_then(|img| img.value().attr("data-src").or_else(|| img.value().attr("src")))
            .unwrap_or("");
        let cover_url = if raw_cover.starts_with("http") {
            raw_cover.to_string()
        } else if raw_cover.starts_with('/') {
            format!("{}{}", BASE_URL, raw_cover)
        } else {
            String::new()
        };

        let full_text = row.text().collect::<String>().to_lowercase();
        let status = if full_text.contains("completed") || full_text.contains("full") {
            "completed".to_string()
        } else {
            "ongoing".to_string()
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
            source_id: "freewebnovel".to_string(),
            title,
            author: "FreeWebNovel".to_string(),
            cover_url,
            synopsis: String::new(),
            status,
            media_type: MediaType::Novel,
            tags: vec![],
            referer: Some(format!("{}/", BASE_URL)),
            is_mtl: false,
            comic_type: None,
        });
        if results.len() >= 24 {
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
        format!("{}/genre/{}/{}", BASE_URL, slug, page.max(1))
    } else if matches!(f.sort.as_deref(), Some("latest")) {
        format!("{}/sort/latest-release/{}", BASE_URL, page.max(1))
    } else {
        format!("{}/sort/most-popular/{}", BASE_URL, page.max(1))
    };
    let resp = client()?.get(&url).header("Referer", format!("{}/", BASE_URL)).send().await?;
    let status = resp.status();
    let html = resp.text().await?;
    check_cf(status, &html)?;
    Ok(parse_list(&html, f))
}

pub async fn search(query: &str, page: u32, filters: Option<&BrowseFilters>) -> Result<Vec<SourceSeries>> {
    let default_f = BrowseFilters::default();
    let f = filters.unwrap_or(&default_f);
    if query.trim().is_empty() {
        return get_popular(page, Some(f)).await;
    }
    let resp = client()?
        .post(format!("{}/search", BASE_URL))
        .header("Referer", format!("{}/", BASE_URL))
        .form(&[("searchkey", query.trim())])
        .send()
        .await?;
    let status = resp.status();
    let html = resp.text().await?;
    check_cf(status, &html)?;
    Ok(parse_list(&html, f))
}

pub async fn get_details(external_id: &str) -> Result<SourceSeries> {
    let slug = external_id.trim_matches('/').trim_end_matches(".html");
    let url = format!("{}/{}.html", BASE_URL, slug);
    let resp = client()?.get(&url).header("Referer", format!("{}/", BASE_URL)).send().await?;
    let status = resp.status();
    let html = resp.text().await?;
    check_cf(status, &html)?;
    let doc = Html::parse_document(&html);

    let title = Selector::parse("h1.tit, h1")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .map(|el| el.text().collect::<String>().trim().to_string())
        .unwrap_or_else(|| slug.to_string());
    let synopsis = Selector::parse(".inner p, .txt .inner")
        .ok()
        .map(|s| {
            doc.select(&s)
                .map(|el| el.text().collect::<String>().trim().to_string())
                .filter(|t| !t.is_empty())
                .collect::<Vec<_>>()
                .join("\n\n")
        })
        .unwrap_or_default();
    let cover_url = Selector::parse(".pic img")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .and_then(|img| img.value().attr("src"))
        .map(|src| {
            if src.starts_with("http") {
                src.to_string()
            } else {
                format!("{}{}", BASE_URL, src)
            }
        })
        .unwrap_or_default();
    let author = Selector::parse("a[href*='/author/']")
        .ok()
        .and_then(|s| doc.select(&s).next())
        .map(|el| el.text().collect::<String>().trim().to_string())
        .unwrap_or_else(|| "FreeWebNovel".to_string());
    let tags = Selector::parse("a[href*='/genre/']")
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
        external_id: slug.to_string(),
        source_id: "freewebnovel".to_string(),
        title,
        author,
        cover_url,
        synopsis,
        status: "ongoing".to_string(),
        media_type: MediaType::Novel,
        tags,
        referer: Some(format!("{}/", BASE_URL)),
        is_mtl: false,
        comic_type: None,
    })
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    let slug = external_id.trim_matches('/').trim_end_matches(".html");
    let url = format!("{}/{}.html", BASE_URL, slug);
    let resp = client()?.get(&url).header("Referer", format!("{}/", BASE_URL)).send().await?;
    let status = resp.status();
    let html = resp.text().await?;
    check_cf(status, &html)?;
    let doc = Html::parse_document(&html);

    let sel = Selector::parse("#idData li a, ul.ul-list5 li a").unwrap();
    let mut chapters = Vec::new();
    let mut seen = std::collections::HashSet::new();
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
            scanlator: "FreeWebNovel".to_string(),
            external_url: None,
        });
    }
    if chapters.is_empty() {
        return Err(anyhow!("No chapters found on FreeWebNovel for {}", slug));
    }
    Ok(chapters)
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let url = if chapter_id.starts_with("http") {
        chapter_id.to_string()
    } else {
        format!("{}/{}", BASE_URL, chapter_id.trim_start_matches('/'))
    };
    let resp = client()?.get(&url).header("Referer", format!("{}/", BASE_URL)).send().await?;
    let status = resp.status();
    let html = resp.text().await?;
    check_cf(status, &html)?;
    let doc = Html::parse_document(&html);

    let sel = Selector::parse("#article, .txt").unwrap();
    let raw = doc
        .select(&sel)
        .next()
        .map(|el| el.inner_html())
        .ok_or_else(|| anyhow!("Unable to extract chapter text from FreeWebNovel"))?;

    let cleaned = sanitize_novel_html(&raw);
    if cleaned.is_empty() {
        return Err(anyhow!("Chapter content was empty after cleaning."));
    }

    Ok(ChapterContent {
        media_type: MediaType::Novel,
        pages: vec![],
        html_content: Some(cleaned),
        referer: Some(format!("{}/", BASE_URL)),
        next_chapter_id: None,
        prev_chapter_id: None,
    })
}
