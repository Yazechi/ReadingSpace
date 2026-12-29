pub mod gutendex;
pub mod mangadex;
pub mod mangahook;
pub mod mangakatana;
pub mod novelbuddy;
pub mod royalroad;
pub mod standardebooks;
pub mod syosetu;
pub mod weebcentral;

use crate::models::{BrowseFilters, ChapterContent, MediaType, SourceChapter, SourceInfo, SourceSeries};
use crate::proxy::BROWSER_UA;
use anyhow::{anyhow, Result};
use std::time::Duration;

pub fn list_sources() -> Vec<SourceInfo> {
    vec![
        SourceInfo {
            id: "weebcentral".to_string(),
            name: "WeebCentral".to_string(),
            media_type: MediaType::Manga,
            base_url: "https://weebcentral.com".to_string(),
            status: "online".to_string(),
            status_message: Some("Verified primary manga source".to_string()),
            is_default: true,
            supports_popular: true,
            referer: Some("https://weebcentral.com/".to_string()),
        },
        SourceInfo {
            id: "mangakatana".to_string(),
            name: "MangaKatana".to_string(),
            media_type: MediaType::Manga,
            base_url: "https://mangakatana.com".to_string(),
            status: "online".to_string(),
            status_message: Some("Verified fallback manga source".to_string()),
            is_default: false,
            supports_popular: true,
            referer: Some("https://mangakatana.com/".to_string()),
        },
        SourceInfo {
            id: "mangadex".to_string(),
            name: "MangaDex".to_string(),
            media_type: MediaType::Manga,
            base_url: "https://api.mangadex.org".to_string(),
            status: "unknown".to_string(),
            status_message: None,
            is_default: false,
            supports_popular: true,
            referer: Some("https://mangadex.org/".to_string()),
        },
        SourceInfo {
            id: "mangahook".to_string(),
            name: "MangaHook".to_string(),
            media_type: MediaType::Manga,
            base_url: "https://www.natomanga.com".to_string(),
            status: "unknown".to_string(),
            status_message: None,
            is_default: false,
            supports_popular: true,
            referer: Some("https://www.natomanga.com/".to_string()),
        },
        SourceInfo {
            id: "novelbuddy".to_string(),
            name: "NovelBuddy".to_string(),
            media_type: MediaType::Novel,
            base_url: "https://novelbuddy.me".to_string(),
            status: "online".to_string(),
            status_message: Some("Verified English web/light novels".to_string()),
            is_default: true,
            supports_popular: true,
            referer: Some("https://novelbuddy.me/".to_string()),
        },
        SourceInfo {
            id: "gutendex".to_string(),
            name: "Project Gutenberg".to_string(),
            media_type: MediaType::Novel,
            base_url: "https://gutendex.com".to_string(),
            status: "online".to_string(),
            status_message: Some("70,000+ free English books".to_string()),
            is_default: false,
            supports_popular: true,
            referer: Some("https://www.gutenberg.org/".to_string()),
        },
        SourceInfo {
            id: "syosetu".to_string(),
            name: "Syosetu".to_string(),
            media_type: MediaType::Novel,
            base_url: "https://ncode.syosetu.com".to_string(),
            status: "online".to_string(),
            status_message: Some("Official JP web novel API".to_string()),
            is_default: false,
            supports_popular: true,
            referer: Some("https://ncode.syosetu.com/".to_string()),
        },
        SourceInfo {
            id: "standardebooks".to_string(),
            name: "Standard Ebooks".to_string(),
            media_type: MediaType::Novel,
            base_url: "https://standardebooks.org".to_string(),
            status: "online".to_string(),
            status_message: Some("Public domain classics".to_string()),
            is_default: false,
            supports_popular: true,
            referer: Some("https://standardebooks.org/".to_string()),
        },
        SourceInfo {
            id: "royalroad".to_string(),
            name: "Royal Road".to_string(),
            media_type: MediaType::Novel,
            base_url: "https://www.royalroad.com".to_string(),
            status: "unknown".to_string(),
            status_message: None,
            is_default: false,
            supports_popular: true,
            referer: Some("https://www.royalroad.com/".to_string()),
        },
    ]
}

pub async fn check_source_health(source_id: &str) -> SourceInfo {
    let mut info = list_sources()
        .into_iter()
        .find(|s| s.id == source_id)
        .unwrap_or(SourceInfo {
            id: source_id.to_string(),
            name: source_id.to_string(),
            media_type: MediaType::Manga,
            base_url: String::new(),
            status: "error".to_string(),
            status_message: Some("Unknown source".to_string()),
            is_default: false,
            supports_popular: false,
            referer: None,
        });

    let probe_url = match source_id {
        "weebcentral" => "https://weebcentral.com/",
        "mangakatana" => "https://mangakatana.com/",
        "mangadex" => "https://api.mangadex.org/manga?limit=1",
        "mangahook" => "https://www.natomanga.com/",
        "novelbuddy" => "https://novelbuddy.me/search?q=",
        "gutendex" => "https://gutendex.com/books/?page=1",
        "syosetu" => "https://api.syosetu.com/novelapi/api/?out=json&lim=1",
        "standardebooks" => "https://standardebooks.org/ebooks",
        "royalroad" => "https://www.royalroad.com/",
        _ => return info,
    };

    let client = match reqwest::Client::builder()
        .user_agent(BROWSER_UA)
        .timeout(Duration::from_secs(8))
        .build()
    {
        Ok(c) => c,
        Err(e) => {
            info.status = "error".to_string();
            info.status_message = Some(e.to_string());
            return info;
        }
    };

    match client.get(probe_url).send().await {
        Ok(res) => {
            let code = res.status().as_u16();
            let cf_ray = res.headers().contains_key("cf-ray");
            if res.status().is_success() {
                info.status = "online".to_string();
                info.status_message = Some(format!("HTTP {}", code));
            } else if (code == 403 || code == 503) && cf_ray {
                info.status = "cloudflare".to_string();
                info.status_message = Some(format!("Cloudflare challenge (HTTP {})", code));
            } else {
                info.status = "error".to_string();
                info.status_message = Some(format!("HTTP {}", code));
            }
        }
        Err(e) => {
            use std::error::Error as StdError;
            let mut chain = e.to_string();
            let mut cur = e.source();
            while let Some(src) = cur {
                chain.push_str(" | ");
                chain.push_str(&src.to_string());
                cur = src.source();
            }
            let msg = chain.to_lowercase();
            if msg.contains("certificate")
                || msg.contains("invalid peer")
                || msg.contains("notvalidforname")
                || msg.contains("unknownissuer")
                || msg.contains("tls")
                || msg.contains("handshake")
            {
                info.status = "blocked".to_string();
                info.status_message = Some("ISP SSL/DNS block detected".to_string());
            } else {
                info.status = "error".to_string();
                info.status_message = Some(chain);
            }
        }
    }
    info
}

pub async fn get_popular(
    source_id: &str,
    page: u32,
    filters: Option<&BrowseFilters>,
) -> Result<Vec<SourceSeries>> {
    match source_id {
        "weebcentral" => weebcentral::get_popular(page, filters).await,
        "mangakatana" => mangakatana::get_popular(page, filters).await,
        "mangadex" => mangadex::get_popular(page, filters).await,
        "mangahook" => mangahook::get_popular(page).await,
        "novelbuddy" => novelbuddy::get_popular(page, filters).await,
        "gutendex" => gutendex::get_popular(page).await,
        "syosetu" => syosetu::get_popular(page).await,
        "standardebooks" => standardebooks::get_popular(page).await,
        "royalroad" => royalroad::get_popular(page).await,
        _ => Err(anyhow!("Unknown source: {}", source_id)),
    }
}

pub async fn search_source(
    source_id: &str,
    query: &str,
    page: u32,
    filters: Option<&BrowseFilters>,
) -> Result<Vec<SourceSeries>> {
    match source_id {
        "weebcentral" => weebcentral::search(query, page, filters).await,
        "mangakatana" => mangakatana::search(query, page, filters).await,
        "mangadex" => mangadex::search(query, page, filters).await,
        "mangahook" => mangahook::search(query, page).await,
        "novelbuddy" => novelbuddy::search(query, page, filters).await,
        "gutendex" => gutendex::search(query, page).await,
        "syosetu" => syosetu::search(query, page).await,
        "standardebooks" => standardebooks::search(query, page).await,
        "royalroad" => royalroad::search(query, page).await,
        _ => Err(anyhow!("Unknown source: {}", source_id)),
    }
}

pub async fn get_details(source_id: &str, external_id: &str) -> Result<SourceSeries> {
    match source_id {
        "weebcentral" => weebcentral::get_details(external_id).await,
        "mangakatana" => mangakatana::get_details(external_id).await,
        "mangadex" => mangadex::get_details(external_id).await,
        "novelbuddy" => novelbuddy::get_details(external_id).await,
        "gutendex" => gutendex::get_details(external_id).await,
        "syosetu" => syosetu::get_details(external_id).await,
        _ => Err(anyhow!("Details not available for source: {}", source_id)),
    }
}

pub async fn get_chapters(source_id: &str, external_id: &str) -> Result<Vec<SourceChapter>> {
    match source_id {
        "weebcentral" => weebcentral::get_chapters(external_id).await,
        "mangakatana" => mangakatana::get_chapters(external_id).await,
        "mangadex" => mangadex::get_chapters(external_id).await,
        "mangahook" => mangahook::get_chapters(external_id).await,
        "novelbuddy" => novelbuddy::get_chapters(external_id).await,
        "gutendex" => gutendex::get_chapters(external_id).await,
        "syosetu" => syosetu::get_chapters(external_id).await,
        "standardebooks" => standardebooks::get_chapters(external_id).await,
        "royalroad" => royalroad::get_chapters(external_id).await,
        _ => Err(anyhow!("Unknown source: {}", source_id)),
    }
}

pub async fn get_chapter_content(
    source_id: &str,
    chapter_id: &str,
    data_saver: bool,
) -> Result<ChapterContent> {
    match source_id {
        "weebcentral" => weebcentral::get_chapter_content(chapter_id).await,
        "mangakatana" => mangakatana::get_chapter_content(chapter_id).await,
        "mangadex" => mangadex::get_chapter_content(chapter_id, data_saver).await,
        "mangahook" => mangahook::get_chapter_content(chapter_id).await,
        "novelbuddy" => novelbuddy::get_chapter_content(chapter_id).await,
        "gutendex" => gutendex::get_chapter_content(chapter_id).await,
        "syosetu" => syosetu::get_chapter_content(chapter_id).await,
        "standardebooks" => standardebooks::get_chapter_content(chapter_id).await,
        "royalroad" => royalroad::get_chapter_content(chapter_id).await,
        _ => Err(anyhow!("Unknown source: {}", source_id)),
    }
}
