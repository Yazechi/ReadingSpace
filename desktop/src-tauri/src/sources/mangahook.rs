use crate::models::{ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use std::error::Error as StdError;
use std::time::Duration;

const BASE_URL: &str = "https://www.natomanga.com";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(12))
        .build()?)
}

fn error_chain(e: &dyn StdError) -> String {
    let mut parts = vec![e.to_string()];
    let mut cur = e.source();
    while let Some(src) = cur {
        parts.push(src.to_string());
        cur = src.source();
    }
    parts.join(" | ")
}

fn format_err(e: reqwest::Error) -> anyhow::Error {
    let full = error_chain(&e).to_lowercase();
    if full.contains("certificate")
        || full.contains("invalid peer")
        || full.contains("notvalidforname")
        || full.contains("unknownissuer")
        || full.contains("tls")
        || full.contains("handshake")
    {
        anyhow!("MangaHook/Natomanga is blocked on this network (ISP SSL/DNS intercept). Switch to WeebCentral or MangaKatana.")
    } else if full.contains("timed out") || full.contains("timeout") {
        anyhow!("MangaHook/Natomanga timed out on this network. Switch to WeebCentral or MangaKatana.")
    } else {
        anyhow!("MangaHook network error: {}", error_chain(&e))
    }
}

pub async fn get_popular(_page: u32) -> Result<Vec<SourceSeries>> {
    search("", 1).await
}

pub async fn search(query: &str, _page: u32) -> Result<Vec<SourceSeries>> {
    let q = query.trim().replace(' ', "_");
    let url = if q.is_empty() {
        format!("{}/genre/all", BASE_URL)
    } else {
        format!("{}/search/story/{}", BASE_URL, q)
    };
    let html = client()?.get(&url).send().await.map_err(format_err)?.text().await.map_err(format_err)?;
    let doc = Html::parse_document(&html);

    let item_sel = Selector::parse(".story_item, .list-truyen-item-wrap").unwrap();
    let title_sel = Selector::parse(".story_name a, h3 a").unwrap();
    let img_sel = Selector::parse("img").unwrap();

    let mut results = Vec::new();
    for item in doc.select(&item_sel).take(20) {
        let Some(link) = item.select(&title_sel).next() else {
            continue;
        };
        let href = link.value().attr("href").unwrap_or_default();
        let external_id = href.trim_start_matches(BASE_URL).trim_start_matches('/').to_string();
        let title = link.text().collect::<String>().trim().to_string();
        let cover_url = item
            .select(&img_sel)
            .next()
            .and_then(|img| img.value().attr("src"))
            .unwrap_or("")
            .to_string();

        results.push(SourceSeries {
            external_id,
            source_id: "mangahook".to_string(),
            title,
            author: "MangaHook".to_string(),
            cover_url,
            synopsis: String::new(),
            status: "ongoing".to_string(),
            media_type: MediaType::Manga,
            tags: vec![],
            referer: Some(format!("{}/", BASE_URL)),
            is_mtl: false,
            comic_type: None,
        });
    }
    Ok(results)
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    let url = if external_id.starts_with("http") {
        external_id.to_string()
    } else {
        format!("{}/{}", BASE_URL, external_id.trim_start_matches('/'))
    };
    let html = client()?.get(&url).send().await.map_err(format_err)?.text().await.map_err(format_err)?;
    let doc = Html::parse_document(&html);
    let row_sel = Selector::parse(".chapter-list .row a, .row-content-chapter a").unwrap();

    let mut chapters = Vec::new();
    for (idx, a) in doc.select(&row_sel).enumerate() {
        let href = a.value().attr("href").unwrap_or_default().to_string();
        let title = a.text().collect::<String>().trim().to_string();
        chapters.push(SourceChapter {
            id: href,
            number: format!("{}", idx + 1),
            title,
            published_at: String::new(),
            scanlator: "MangaHook".to_string(),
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
    let html = client()?.get(&url).send().await.map_err(format_err)?.text().await.map_err(format_err)?;
    let doc = Html::parse_document(&html);
    let img_sel = Selector::parse(".vung-doc img, .container-chapter-reader img").unwrap();
    let pages = doc
        .select(&img_sel)
        .filter_map(|img| {
            img.value()
                .attr("data-src")
                .or_else(|| img.value().attr("src"))
                .map(String::from)
        })
        .collect();

    Ok(ChapterContent {
        media_type: MediaType::Manga,
        pages,
        html_content: None,
        referer: Some(format!("{}/", BASE_URL)),
        next_chapter_id: None,
        prev_chapter_id: None,
    })
}
