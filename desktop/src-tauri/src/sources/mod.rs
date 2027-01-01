pub mod freewebnovel;
pub mod gutendex;
pub mod mangadex;
pub mod mangahook;
pub mod mangakatana;
pub mod mangapill;
pub mod novelbuddy;
pub mod royalroad;
pub mod standardebooks;
pub mod syosetu;
pub mod weebcentral;

use crate::models::{BrowseFilters, ChapterContent, MediaType, SourceChapter, SourceInfo, SourceSeries};
use crate::proxy::BROWSER_UA;
use anyhow::{anyhow, Result};
use scraper::{Html, Selector};
use std::time::Duration;

const MAX_CHAPTER_HTML_BYTES: usize = 250_000;

pub fn escape_html(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    for ch in text.chars() {
        match ch {
            '&' => out.push_str("&amp;"),
            '<' => out.push_str("&lt;"),
            '>' => out.push_str("&gt;"),
            '"' => out.push_str("&quot;"),
            '\'' => out.push_str("&#39;"),
            c => out.push(c),
        }
    }
    out
}

/// Remove dangerous/heavy tags and extract clean readable paragraphs while preserving `<ruby>` furigana.
pub fn sanitize_novel_html(raw: &str) -> String {
    // Drop heavy/executable blocks before parsing to keep scraper fast and safe
    let mut s = raw.to_string();
    for tag in ["script", "style", "svg", "noscript", "iframe", "object", "embed", "form", "nav", "header", "footer"] {
        let open_needle = format!("<{}", tag);
        let close_needle = format!("</{}>", tag);
        loop {
            let lower = s.to_lowercase();
            let Some(start) = lower.find(&open_needle) else {
                break;
            };
            // Ensure tag boundary (space, >, /, newline)
            let after_idx = start + open_needle.len();
            if let Some(ch) = lower[after_idx..].chars().next() {
                if ch.is_ascii_alphanumeric() {
                    // Not this tag; avoid infinite loop by replacing leading `<`
                    s.replace_range(start..start + 1, "&lt;");
                    continue;
                }
            }
            if let Some(rel_end) = lower[start..].find(&close_needle) {
                let end = start + rel_end + close_needle.len();
                s.replace_range(start..end, "");
            } else if let Some(rel_gt) = lower[start..].find('>') {
                s.replace_range(start..start + rel_gt + 1, "");
            } else {
                s.truncate(start);
                break;
            }
        }
    }

    let doc = Html::parse_fragment(&s);
    let block_sel = Selector::parse("p, h1, h2, h3, h4, blockquote, li").unwrap();
    let mut blocks = Vec::new();
    let mut total_len = 0usize;

    for el in doc.select(&block_sel) {
        let tag_name = el.value().name();
        let text_check = el.text().collect::<String>();
        let trimmed = text_check.trim();
        if trimmed.is_empty() {
            continue;
        }
        // Preserve ruby furigana/emphasis when small; otherwise emit clean escaped text
        let inner = el.inner_html();
        let safe_inner = if inner.contains("<ruby") || inner.contains("<em") || inner.contains("<strong") || inner.contains("<i") || inner.contains("<b") {
            strip_inline_attrs(&inner)
        } else {
            escape_html(trimmed)
        };
        let chunk = match tag_name {
            "h1" | "h2" => format!("<h2>{}</h2>", safe_inner),
            "h3" | "h4" => format!("<h3>{}</h3>", safe_inner),
            "blockquote" => format!("<blockquote>{}</blockquote>", safe_inner),
            _ => format!("<p>{}</p>", safe_inner),
        };
        total_len += chunk.len();
        blocks.push(chunk);
        if total_len >= MAX_CHAPTER_HTML_BYTES {
            blocks.push("<p><em>(Content truncated for stability — open the next section to continue.)</em></p>".to_string());
            break;
        }
    }

    if blocks.is_empty() {
        let plain: String = doc.root_element().text().collect();
        let out = plain
            .split('\n')
            .map(str::trim)
            .filter(|l| !l.is_empty())
            .take(1500)
            .map(|l| format!("<p>{}</p>", escape_html(l)))
            .collect::<Vec<_>>()
            .join("\n");
        return out;
    }

    blocks.join("\n")
}

fn strip_inline_attrs(html: &str) -> String {
    // Allow only safe formatting tags with zero attributes (prevents XSS / broken inline styles)
    let mut out = String::with_capacity(html.len());
    let mut i = 0;
    let bytes = html.as_bytes();
    while i < bytes.len() {
        if bytes[i] == b'<' {
            if let Some(rel_end) = html[i..].find('>') {
                let tag_raw = &html[i + 1..i + rel_end];
                let tag_trim = tag_raw.trim();
                let is_close = tag_trim.starts_with('/');
                let name = tag_trim
                    .trim_start_matches('/')
                    .split_whitespace()
                    .next()
                    .unwrap_or("")
                    .trim_end_matches('/')
                    .to_lowercase();
                if matches!(
                    name.as_str(),
                    "ruby" | "rt" | "rp" | "em" | "i" | "strong" | "b" | "br" | "span" | "sup" | "sub"
                ) {
                    if is_close {
                        out.push_str(&format!("</{}>", name));
                    } else if name == "br" {
                        out.push_str("<br/>");
                    } else {
                        out.push_str(&format!("<{}>", name));
                    }
                }
                i += rel_end + 1;
                continue;
            }
        }
        if let Some(ch) = html[i..].chars().next() {
            out.push(ch);
            i += ch.len_utf8();
        } else {
            break;
        }
    }
    out
}

/// Split a large book's plain/HTML paragraphs into `total_parts` readable sections.
pub fn slice_paragraphs(paragraphs: &[String], total_parts: usize, part_1_based: usize) -> String {
    if paragraphs.is_empty() {
        return "<p>No readable content found in this section.</p>".to_string();
    }
    let parts = total_parts.max(1);
    let idx = part_1_based.saturating_sub(1).min(parts - 1);
    let chunk_size = (paragraphs.len() + parts - 1) / parts;
    let start = (idx * chunk_size).min(paragraphs.len());
    let end = if idx == parts - 1 {
        paragraphs.len()
    } else {
        (start + chunk_size).min(paragraphs.len())
    };
    if start >= end {
        return "<p>End of book.</p>".to_string();
    }
    paragraphs[start..end].join("\n")
}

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
            id: "mangapill".to_string(),
            name: "MangaPill".to_string(),
            media_type: MediaType::Manga,
            base_url: "https://mangapill.com".to_string(),
            status: "unknown".to_string(),
            status_message: Some("Fast HTML manga/manhwa source".to_string()),
            is_default: false,
            supports_popular: true,
            referer: Some("https://mangapill.com/".to_string()),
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
            id: "freewebnovel".to_string(),
            name: "FreeWebNovel".to_string(),
            media_type: MediaType::Novel,
            base_url: "https://freewebnovel.com".to_string(),
            status: "unknown".to_string(),
            status_message: Some("Large English light/web novel library".to_string()),
            is_default: false,
            supports_popular: true,
            referer: Some("https://freewebnovel.com/".to_string()),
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
        "mangapill" => "https://mangapill.com/",
        "mangadex" => "https://api.mangadex.org/manga?limit=1",
        "mangahook" => "https://www.natomanga.com/",
        "novelbuddy" => "https://novelbuddy.me/search?q=",
        "freewebnovel" => "https://freewebnovel.com/",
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
        "mangapill" => mangapill::get_popular(page, filters).await,
        "mangadex" => mangadex::get_popular(page, filters).await,
        "mangahook" => mangahook::get_popular(page).await,
        "novelbuddy" => novelbuddy::get_popular(page, filters).await,
        "freewebnovel" => freewebnovel::get_popular(page, filters).await,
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
        "mangapill" => mangapill::search(query, page, filters).await,
        "mangadex" => mangadex::search(query, page, filters).await,
        "mangahook" => mangahook::search(query, page).await,
        "novelbuddy" => novelbuddy::search(query, page, filters).await,
        "freewebnovel" => freewebnovel::search(query, page, filters).await,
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
        "mangapill" => mangapill::get_details(external_id).await,
        "mangadex" => mangadex::get_details(external_id).await,
        "novelbuddy" => novelbuddy::get_details(external_id).await,
        "freewebnovel" => freewebnovel::get_details(external_id).await,
        "gutendex" => gutendex::get_details(external_id).await,
        "syosetu" => syosetu::get_details(external_id).await,
        _ => Err(anyhow!("Details not available for source: {}", source_id)),
    }
}

pub async fn get_chapters(source_id: &str, external_id: &str) -> Result<Vec<SourceChapter>> {
    match source_id {
        "weebcentral" => weebcentral::get_chapters(external_id).await,
        "mangakatana" => mangakatana::get_chapters(external_id).await,
        "mangapill" => mangapill::get_chapters(external_id).await,
        "mangadex" => mangadex::get_chapters(external_id).await,
        "mangahook" => mangahook::get_chapters(external_id).await,
        "novelbuddy" => novelbuddy::get_chapters(external_id).await,
        "freewebnovel" => freewebnovel::get_chapters(external_id).await,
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
        "mangapill" => mangapill::get_chapter_content(chapter_id).await,
        "mangadex" => mangadex::get_chapter_content(chapter_id, data_saver).await,
        "mangahook" => mangahook::get_chapter_content(chapter_id).await,
        "novelbuddy" => novelbuddy::get_chapter_content(chapter_id).await,
        "freewebnovel" => freewebnovel::get_chapter_content(chapter_id).await,
        "gutendex" => gutendex::get_chapter_content(chapter_id).await,
        "syosetu" => syosetu::get_chapter_content(chapter_id).await,
        "standardebooks" => standardebooks::get_chapter_content(chapter_id).await,
        "royalroad" => royalroad::get_chapter_content(chapter_id).await,
        _ => Err(anyhow!("Unknown source: {}", source_id)),
    }
}
