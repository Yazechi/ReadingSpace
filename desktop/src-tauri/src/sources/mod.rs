pub mod mangadex;
pub mod mangahook;
pub mod royalroad;

use crate::models::{ChapterContent, SourceChapter, SourceSeries};
use anyhow::{anyhow, Result};

pub async fn search_source(source_id: &str, query: &str) -> Result<Vec<SourceSeries>> {
    match source_id {
        "mangadex" => mangadex::search(query).await,
        "mangahook" => mangahook::search(query).await,
        "royalroad" => royalroad::search(query).await,
        _ => Err(anyhow!("Unknown source: {}", source_id)),
    }
}

pub async fn get_chapters(source_id: &str, external_id: &str) -> Result<Vec<SourceChapter>> {
    match source_id {
        "mangadex" => mangadex::get_chapters(external_id).await,
        "mangahook" => mangahook::get_chapters(external_id).await,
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
        "mangadex" => mangadex::get_chapter_content(chapter_id, data_saver).await,
        "mangahook" => mangahook::get_chapter_content(chapter_id).await,
        "royalroad" => royalroad::get_chapter_content(chapter_id).await,
        _ => Err(anyhow!("Unknown source: {}", source_id)),
    }
}
