use crate::models::{ChapterContent, MediaType, SourceChapter, SourceSeries};
use crate::proxy::BROWSER_UA;
use anyhow::{anyhow, Result};
use serde_json::Value;
use std::time::Duration;

pub const BASE_URL: &str = "https://novelbuddy.me";
const API_URL: &str = "https://api.novelbuddy.me";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(15))
        .build()?)
}

fn extract_next_data(html: &str) -> Option<Value> {
    let marker = r#"<script id="__NEXT_DATA__""#;
    let start = html.find(marker)?;
    let gt = html[start..].find('>')? + start + 1;
    let end = html[gt..].find("</script>")? + gt;
    serde_json::from_str(&html[gt..end]).ok()
}

fn item_to_series(item: &Value) -> Option<SourceSeries> {
    let url = item["url"].as_str()?;
    let external_id = url.trim_start_matches('/').to_string();
    let title = item["name"].as_str()?.to_string();
    let cover_url = item["cover"].as_str().unwrap_or("").to_string();
    let synopsis = item["summary"].as_str().unwrap_or("").to_string();
    let status = item["status"].as_str().unwrap_or("ongoing").to_string();
    let tags = item["genres"]
        .as_array()
        .map(|arr| {
            arr.iter()
                .filter_map(|g| {
                    g.as_str()
                        .or_else(|| g["name"].as_str())
                        .map(String::from)
                })
                .take(5)
                .collect()
        })
        .unwrap_or_default();

    Some(SourceSeries {
        external_id,
        source_id: "novelbuddy".to_string(),
        title,
        author: "NovelBuddy".to_string(),
        cover_url,
        synopsis,
        status,
        media_type: MediaType::Novel,
        tags,
        referer: Some(format!("{}/", BASE_URL)),
    })
}

pub async fn get_popular(_page: u32) -> Result<Vec<SourceSeries>> {
    let url = format!("{}/search?q=", BASE_URL);
    let html = client()?.get(&url).send().await?.text().await?;
    let data = extract_next_data(&html).ok_or_else(|| anyhow!("NovelBuddy __NEXT_DATA__ missing"))?;
    let items = data["props"]["pageProps"]["ssrItems"]
        .as_array()
        .ok_or_else(|| anyhow!("No novels in NovelBuddy response"))?;
    Ok(items.iter().filter_map(item_to_series).collect())
}

pub async fn search(query: &str, page: u32) -> Result<Vec<SourceSeries>> {
    if query.trim().is_empty() {
        return get_popular(page).await;
    }
    let q = query.trim().replace(' ', "+");
    let url = format!("{}/search?q={}&page={}", BASE_URL, q, page.max(1));
    let html = client()?.get(&url).send().await?.text().await?;
    let data = extract_next_data(&html).ok_or_else(|| anyhow!("NovelBuddy __NEXT_DATA__ missing"))?;
    let items = data["props"]["pageProps"]["ssrItems"]
        .as_array()
        .cloned()
        .unwrap_or_default();
    Ok(items.iter().filter_map(item_to_series).collect())
}

pub async fn get_details(external_id: &str) -> Result<SourceSeries> {
    let url = format!("{}/{}", BASE_URL, external_id.trim_start_matches('/'));
    let html = client()?.get(&url).send().await?.text().await?;
    let data = extract_next_data(&html).ok_or_else(|| anyhow!("NovelBuddy details missing"))?;
    let item = &data["props"]["pageProps"]["initialManga"];
    item_to_series(item).ok_or_else(|| anyhow!("Could not parse NovelBuddy novel details"))
}

pub async fn get_chapters(external_id: &str) -> Result<Vec<SourceChapter>> {
    // external_id looks like "titles/eDkM6O8Q-shadows-oath"
    let slug_part = external_id
        .trim_start_matches('/')
        .trim_start_matches("titles/")
        .split('/')
        .next()
        .unwrap_or(external_id);
    let hsid = slug_part.split('-').next().unwrap_or(slug_part);

    let url = format!("{}/titles/{}/chapters?limit=200", API_URL, hsid);
    let resp: Value = client()?
        .get(&url)
        .header("Referer", format!("{}/", BASE_URL))
        .send()
        .await?
        .json()
        .await?;

    let chapters = resp["data"]["chapters"]
        .as_array()
        .map(|arr| {
            arr.iter()
                .map(|c| {
                    let ch_url = c["url"].as_str().unwrap_or("").trim_start_matches('/');
                    let name = c["name"].as_str().unwrap_or("Chapter").to_string();
                    let number = c["number"]
                        .as_f64()
                        .map(|n| {
                            if n.fract() == 0.0 {
                                format!("{}", n as i64)
                            } else {
                                format!("{}", n)
                            }
                        })
                        .unwrap_or_else(|| "0".to_string());
                    let published_at = c["updated_at"].as_str().unwrap_or("").to_string();
                    SourceChapter {
                        id: ch_url.to_string(),
                        number,
                        title: name,
                        published_at,
                        scanlator: "NovelBuddy".to_string(),
                        external_url: None,
                    }
                })
                .collect()
        })
        .unwrap_or_default();

    Ok(chapters)
}

pub async fn get_chapter_content(chapter_id: &str) -> Result<ChapterContent> {
    let url = if chapter_id.starts_with("http") {
        chapter_id.to_string()
    } else {
        format!("{}/{}", BASE_URL, chapter_id.trim_start_matches('/'))
    };
    let html = client()?.get(&url).send().await?.text().await?;
    let data = extract_next_data(&html).ok_or_else(|| anyhow!("NovelBuddy chapter data missing"))?;
    let pp = &data["props"]["pageProps"];
    let raw_content = pp["initialChapter"]["content"]
        .as_str()
        .ok_or_else(|| anyhow!("Chapter text unavailable"))?;

    let next_id = pp["nextChapter"]["url"]
        .as_str()
        .map(|s| s.trim_start_matches('/').to_string());
    let prev_id = pp["previousChapter"]["url"]
        .as_str()
        .map(|s| s.trim_start_matches('/').to_string());

    // Convert plain text paragraphs nicely if no <p> tags
    let html_content = if raw_content.contains("<p") {
        raw_content.to_string()
    } else {
        raw_content
            .split('\n')
            .map(str::trim)
            .filter(|line| !line.is_empty())
            .map(|line| format!("<p>{}</p>", line))
            .collect::<Vec<_>>()
            .join("\n")
    };

    Ok(ChapterContent {
        media_type: MediaType::Novel,
        pages: vec![],
        html_content: Some(html_content),
        referer: Some(format!("{}/", BASE_URL)),
        next_chapter_id: next_id,
        prev_chapter_id: prev_id,
    })
}
