use crate::models::{ChapterContent, MediaType, SourceChapter, SourceSeries};
use anyhow::Result;
use scraper::{Html, Selector};

const BASE_URL: &str = "https://ww6.mangakakalot.tv";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent("ReadingSpace/2.0")
        .build()?)
}

pub async fn search(query: &str) -> Result<Vec<SourceSeries>> {
    let q = query.trim().replace(' ', "_");
    let url = format!("{}/search/{}", BASE_URL, q);
    let html = client()?.get(&url).send().await?.text().await?;
    let doc = Html::parse_document(&html);

    let item_sel = Selector::parse(".story_item").unwrap();
    let title_sel = Selector::parse(".story_name a").unwrap();
    let img_sel = Selector::parse("img").unwrap();

    let mut results = Vec::new();
    for item in doc.select(&item_sel).take(20) {
        let link = match item.select(&title_sel).next() {
            Some(el) => el,
            None => continue,
        };
        let href = link.value().attr("href").unwrap_or_default();
        let external_id = href.trim_start_matches('/').to_string();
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
            author: "Unknown".to_string(),
            cover_url,
            synopsis: String::new(),
            status: "ongoing".to_string(),
            media_type: MediaType::Manga,
            tags: vec![],
        });
    }
    Ok(results)
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    let url = format!("{}/{}", BASE_URL, external_id.trim_start_matches('/'));
    let html = client()?.get(&url).send().await?.text().await?;
    let doc = Html::parse_document(&html);

    let row_sel = Selector::parse(".chapter-list .row a").unwrap();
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
    let html = client()?.get(&url).send().await?.text().await?;
    let doc = Html::parse_document(&html);

    let img_sel = Selector::parse(".vung-doc img").unwrap();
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
    })
}
