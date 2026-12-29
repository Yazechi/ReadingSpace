use crate::models::{BrowseFilters, ChapterContent, MediaType, SourceChapter, SourceSeries};
use anyhow::{anyhow, Result};
use serde_json::Value;
use std::error::Error as StdError;
use std::time::Duration;

const BASE_URL: &str = "https://api.mangadex.org";
const USER_AGENT: &str = "ReadingSpace/1.0 (local-first desktop reader)";

fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .user_agent(USER_AGENT)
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
        anyhow!("MangaDex is blocked on this network (ISP SSL/DNS intercept). Switch to WeebCentral or MangaKatana.")
    } else if full.contains("timed out") || full.contains("timeout") {
        anyhow!("MangaDex timed out on this network. Switch to WeebCentral or MangaKatana.")
    } else {
        anyhow!("MangaDex network error: {}", error_chain(&e))
    }
}

fn parse_item(item: &Value) -> SourceSeries {
    let id = item["id"].as_str().unwrap_or_default().to_string();
    let attrs = &item["attributes"];
    let title = attrs["title"]["en"]
        .as_str()
        .or_else(|| {
            attrs["title"]
                .as_object()
                .and_then(|m| m.values().next().and_then(|v| v.as_str()))
        })
        .unwrap_or("Untitled")
        .to_string();
    let synopsis = attrs["description"]["en"].as_str().unwrap_or("").to_string();
    let status = attrs["status"].as_str().unwrap_or("ongoing").to_string();
    let orig_lang = attrs["originalLanguage"].as_str().unwrap_or("");
    let comic_type = match orig_lang {
        "ko" => Some("Manhwa".to_string()),
        "zh" | "zh-hk" => Some("Manhua".to_string()),
        "ja" => Some("Manga".to_string()),
        _ => None,
    };

    let mut cover_file = String::new();
    let mut author = String::from("Unknown");
    if let Some(rels) = item["relationships"].as_array() {
        for rel in rels {
            match rel["type"].as_str() {
                Some("cover_art") => {
                    if let Some(f) = rel["attributes"]["fileName"].as_str() {
                        cover_file = f.to_string();
                    }
                }
                Some("author") => {
                    if let Some(name) = rel["attributes"]["name"].as_str() {
                        author = name.to_string();
                    }
                }
                _ => {}
            }
        }
    }

    let cover_url = if cover_file.is_empty() {
        String::new()
    } else {
        format!("https://uploads.mangadex.org/covers/{}/{}.256.jpg", id, cover_file)
    };

    let tags = attrs["tags"]
        .as_array()
        .map(|arr| {
            arr.iter()
                .filter_map(|t| t["attributes"]["name"]["en"].as_str().map(String::from))
                .take(5)
                .collect()
        })
        .unwrap_or_default();

    SourceSeries {
        external_id: id,
        source_id: "mangadex".to_string(),
        title,
        author,
        cover_url,
        synopsis,
        status,
        media_type: MediaType::Manga,
        tags,
        referer: Some("https://mangadex.org/".to_string()),
        is_mtl: false,
        comic_type,
    }
}

fn append_filters(url: &mut String, filters: &BrowseFilters) {
    if let Some(ref ct) = filters.comic_type.as_ref().filter(|s| !s.is_empty()) {
        match ct.to_lowercase().as_str() {
            "manga" => url.push_str("&originalLanguage[]=ja"),
            "manhwa" => url.push_str("&originalLanguage[]=ko"),
            "manhua" => url.push_str("&originalLanguage[]=zh&originalLanguage[]=zh-hk"),
            _ => {}
        }
    }
    if let Some(ref st) = filters.status.as_ref().filter(|s| !s.is_empty()) {
        let lower = st.to_lowercase();
        let mapped = match lower.as_str() {
            "complete" | "completed" => "completed",
            "canceled" | "cancelled" => "cancelled",
            other => other,
        };
        url.push_str("&status[]=");
        url.push_str(mapped);
    }
}

pub async fn get_popular(page: u32, filters: Option<&BrowseFilters>) -> Result<Vec<SourceSeries>> {
    let default_f = BrowseFilters::default();
    let f = filters.unwrap_or(&default_f);
    let offset = (page.saturating_sub(1)) * 20;
    let mut url = format!(
        "{}/manga?limit=20&offset={}&availableTranslatedLanguage[]=en&order[followedCount]=desc&includes[]=cover_art&includes[]=author",
        BASE_URL, offset
    );
    append_filters(&mut url, f);
    let resp: Value = client()?.get(&url).send().await.map_err(format_err)?.json().await.map_err(format_err)?;
    Ok(resp["data"].as_array().map(|a| a.iter().map(parse_item).collect()).unwrap_or_default())
}

pub async fn search(query: &str, page: u32, filters: Option<&BrowseFilters>) -> Result<Vec<SourceSeries>> {
    let default_f = BrowseFilters::default();
    let f = filters.unwrap_or(&default_f);
    if query.trim().is_empty() {
        return get_popular(page, Some(f)).await;
    }
    let offset = (page.saturating_sub(1)) * 20;
    let mut url = format!(
        "{}/manga?title={}&limit=20&offset={}&order[followedCount]=desc&includes[]=cover_art&includes[]=author",
        BASE_URL,
        urlencoding_simple(query),
        offset
    );
    append_filters(&mut url, f);
    let resp: Value = client()?.get(&url).send().await.map_err(format_err)?.json().await.map_err(format_err)?;
    Ok(resp["data"].as_array().map(|a| a.iter().map(parse_item).collect()).unwrap_or_default())
}

pub async fn get_details(manga_id: &str) -> Result<SourceSeries> {
    let url = format!("{}/manga/{}?includes[]=cover_art&includes[]=author", BASE_URL, manga_id);
    let resp: Value = client()?.get(&url).send().await.map_err(format_err)?.json().await.map_err(format_err)?;
    Ok(parse_item(&resp["data"]))
}

pub async fn get_chapters(manga_id: &str) -> Result<Vec<SourceChapter>> {
    let url = format!(
        "{}/manga/{}/feed?translatedLanguage[]=en&order[chapter]=desc&limit=200&includes[]=scanlation_group",
        BASE_URL, manga_id
    );
    let resp: Value = client()?.get(&url).send().await.map_err(format_err)?.json().await.map_err(format_err)?;
    let mut chapters = Vec::new();

    if let Some(data) = resp["data"].as_array() {
        for item in data {
            let id = item["id"].as_str().unwrap_or_default().to_string();
            let attrs = &item["attributes"];
            let pages_count = attrs["pages"].as_u64().unwrap_or(0);
            let external_url = attrs["externalUrl"].as_str().map(String::from);
            if pages_count == 0 && external_url.is_some() {
                continue;
            }
            let number = attrs["chapter"].as_str().unwrap_or("0").to_string();
            let title = attrs["title"].as_str().unwrap_or("").to_string();
            let published_at = attrs["publishAt"].as_str().unwrap_or("").to_string();
            let scanlator = item["relationships"]
                .as_array()
                .and_then(|rels| {
                    rels.iter()
                        .find(|r| r["type"].as_str() == Some("scanlation_group"))
                        .and_then(|r| r["attributes"]["name"].as_str())
                })
                .unwrap_or("MangaDex")
                .to_string();

            chapters.push(SourceChapter {
                id,
                number,
                title,
                published_at,
                scanlator,
                external_url,
            });
        }
    }
    Ok(chapters)
}

pub async fn get_chapter_content(chapter_id: &str, data_saver: bool) -> Result<ChapterContent> {
    let url = format!("{}/at-home/server/{}", BASE_URL, chapter_id);
    let resp: Value = client()?.get(&url).send().await.map_err(format_err)?.json().await.map_err(format_err)?;

    let base_url = resp["baseUrl"].as_str().unwrap_or_default();
    let hash = resp["chapter"]["hash"].as_str().unwrap_or_default();
    let (folder, key) = if data_saver {
        ("data-saver", "dataSaver")
    } else {
        ("data", "data")
    };

    let pages = resp["chapter"][key]
        .as_array()
        .map(|arr| {
            arr.iter()
                .filter_map(|v| v.as_str())
                .map(|file| format!("{}/{}/{}/{}", base_url, folder, hash, file))
                .collect()
        })
        .unwrap_or_default();

    Ok(ChapterContent {
        media_type: MediaType::Manga,
        pages,
        html_content: None,
        referer: Some("https://mangadex.org/".to_string()),
        next_chapter_id: None,
        prev_chapter_id: None,
    })
}

fn urlencoding_simple(s: &str) -> String {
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
