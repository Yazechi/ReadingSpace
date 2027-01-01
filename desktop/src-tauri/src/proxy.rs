use std::collections::HashMap;
use std::io::Cursor;
use std::path::PathBuf;
use std::sync::atomic::{AtomicU16, Ordering};
use std::sync::{Arc, OnceLock};
use std::time::Duration;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpListener;
use tokio::sync::{Mutex, Semaphore};

pub const BROWSER_UA: &str =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

const MAX_CONCURRENT_PER_HOST: usize = 6;
const MAX_CACHE_BYTES: u64 = 250 * 1024 * 1024; // 250 MB disk cache

static PROXY_PORT: AtomicU16 = AtomicU16::new(0);
static CACHE_DIR: OnceLock<PathBuf> = OnceLock::new();
static HOST_LIMITERS: OnceLock<Mutex<HashMap<String, Arc<Semaphore>>>> = OnceLock::new();

pub fn get_port() -> u16 {
    PROXY_PORT.load(Ordering::Relaxed)
}

pub fn set_cache_dir(dir: PathBuf) {
    let _ = std::fs::create_dir_all(&dir);
    let _ = CACHE_DIR.set(dir);
}

fn cache_dir() -> Option<PathBuf> {
    CACHE_DIR.get().cloned()
}

fn get_host_limiter_map() -> &'static Mutex<HashMap<String, Arc<Semaphore>>> {
    HOST_LIMITERS.get_or_init(|| Mutex::new(HashMap::new()))
}

async fn host_semaphore(host: &str) -> Arc<Semaphore> {
    let mut map = get_host_limiter_map().lock().await;
    map.entry(host.to_lowercase())
        .or_insert_with(|| Arc::new(Semaphore::new(MAX_CONCURRENT_PER_HOST)))
        .clone()
}

pub fn get_image_cache_size() -> u64 {
    let Some(dir) = cache_dir() else {
        return 0;
    };
    let Ok(entries) = std::fs::read_dir(dir) else {
        return 0;
    };
    entries
        .flatten()
        .filter_map(|e| e.metadata().ok())
        .filter(|m| m.is_file())
        .map(|m| m.len())
        .sum()
}

pub fn clear_image_cache() -> u64 {
    let Some(dir) = cache_dir() else {
        return 0;
    };
    let mut removed = 0u64;
    if let Ok(entries) = std::fs::read_dir(&dir) {
        for entry in entries.flatten() {
            let p = entry.path();
            if p.is_file() {
                if let Ok(m) = p.metadata() {
                    removed += m.len();
                }
                let _ = std::fs::remove_file(p);
            }
        }
    }
    removed
}

fn fnv1a_hex(input: &str) -> String {
    let mut hash: u64 = 0xcbf29ce484222325;
    for b in input.as_bytes() {
        hash ^= *b as u64;
        hash = hash.wrapping_mul(0x100000001b3);
    }
    format!("{:016x}", hash)
}

fn cache_key(url: &str, data_saver: bool, max_width: u32) -> String {
    if data_saver {
        format!("{}_s{}.cache", fnv1a_hex(url), max_width)
    } else {
        format!("{}_o.cache", fnv1a_hex(url))
    }
}

fn infer_referer(url: &str, explicit: &str) -> Option<String> {
    if !explicit.is_empty() {
        return Some(explicit.to_string());
    }
    let lower = url.to_lowercase();
    if lower.contains("compsci88.com")
        || lower.contains("planeptune.us")
        || lower.contains("lowee.us")
        || lower.contains("leanbox.us")
        || lower.contains("weebcentral.com")
    {
        return Some("https://weebcentral.com/".to_string());
    }
    if lower.contains("mangakatana.com") || lower.contains("mkatana") {
        return Some("https://mangakatana.com/".to_string());
    }
    if lower.contains("mkklcdn")
        || lower.contains("manganato")
        || lower.contains("natomanga")
        || lower.contains("chapmanganato")
        || lower.contains("mangakakalot")
    {
        return Some("https://www.natomanga.com/".to_string());
    }
    if lower.contains("readdetectiveconan.com") || lower.contains("mangapill.com") {
        return Some("https://mangapill.com/".to_string());
    }
    if lower.contains("mangadex.org") || lower.contains("mangadex.network") {
        return Some("https://mangadex.org/".to_string());
    }
    if lower.contains("novelbuddy.me") {
        return Some("https://novelbuddy.me/".to_string());
    }
    if lower.contains("freewebnovel.com") {
        return Some("https://freewebnovel.com/".to_string());
    }
    if lower.contains("standardebooks.org") {
        return Some("https://standardebooks.org/".to_string());
    }
    if lower.contains("royalroadcdn") || lower.contains("royalroad.com") {
        return Some("https://www.royalroad.com/".to_string());
    }
    extract_origin(url).map(|origin| format!("{}/", origin))
}

fn downscale_for_data_saver(bytes: Vec<u8>, orig_ctype: &str, max_width: u32) -> (Vec<u8>, String) {
    // Only skip SVG/GIF animations
    let lower_ct = orig_ctype.to_lowercase();
    if lower_ct.contains("svg") || lower_ct.contains("gif") || bytes.len() < 28_000 {
        return (bytes, orig_ctype.to_string());
    }
    let Ok(img) = image::load_from_memory(&bytes) else {
        return (bytes, orig_ctype.to_string());
    };
    let (w, h) = (img.width(), img.height());
    let target = if w > max_width {
        let new_h = ((h as f64) * (max_width as f64 / w as f64)).round().max(1.0) as u32;
        img.resize(max_width, new_h, image::imageops::FilterType::Triangle)
    } else if bytes.len() > 140_000 {
        img
    } else {
        return (bytes, orig_ctype.to_string());
    };

    let mut out = Vec::with_capacity(bytes.len() / 2);
    let mut cursor = Cursor::new(&mut out);
    let mut enc = image::codecs::jpeg::JpegEncoder::new_with_quality(&mut cursor, 66);
    if enc.encode_image(&target.to_rgb8()).is_ok() && out.len() + 4_096 < bytes.len() {
        (out, "image/jpeg".to_string())
    } else {
        (bytes, orig_ctype.to_string())
    }
}

fn write_cache_entry(key: &str, ctype: &str, bytes: &[u8]) {
    let Some(dir) = cache_dir() else {
        return;
    };
    // Avoid unbounded growth
    if get_image_cache_size() > MAX_CACHE_BYTES {
        let _ = clear_image_cache();
    }
    let data_path = dir.join(key);
    let meta_path = dir.join(format!("{}.ct", key));
    let _ = std::fs::write(&data_path, bytes);
    let _ = std::fs::write(&meta_path, ctype.as_bytes());
}

fn read_cache_entry(key: &str) -> Option<(Vec<u8>, String)> {
    let dir = cache_dir()?;
    let data_path = dir.join(key);
    let meta_path = dir.join(format!("{}.ct", key));
    let bytes = std::fs::read(&data_path).ok()?;
    if bytes.is_empty() {
        return None;
    }
    let ctype = std::fs::read_to_string(&meta_path)
        .unwrap_or_else(|_| "image/jpeg".to_string())
        .trim()
        .to_string();
    Some((bytes, ctype))
}

async fn send_http_response(
    stream: &mut tokio::net::TcpStream,
    status: &str,
    ctype: &str,
    body: &[u8],
    cache_control: &str,
) {
    let header = format!(
        "HTTP/1.1 {}\r\nContent-Type: {}\r\nContent-Length: {}\r\nAccess-Control-Allow-Origin: *\r\nCache-Control: {}\r\nConnection: close\r\n\r\n",
        status,
        ctype,
        body.len(),
        cache_control
    );
    let _ = stream.write_all(header.as_bytes()).await;
    let _ = stream.write_all(body).await;
}

pub fn spawn_image_proxy() {
    tauri::async_runtime::spawn(async move {
        let Ok(listener) = TcpListener::bind("127.0.0.1:0").await else {
            return;
        };
        if let Ok(addr) = listener.local_addr() {
            PROXY_PORT.store(addr.port(), Ordering::Relaxed);
        }

        let client = reqwest::Client::builder()
            .user_agent(BROWSER_UA)
            .connect_timeout(Duration::from_secs(8))
            .timeout(Duration::from_secs(24))
            .pool_max_idle_per_host(12)
            .tcp_nodelay(true)
            .build()
            .unwrap_or_default();

        loop {
            let Ok((mut stream, _)) = listener.accept().await else {
                continue;
            };
            let client = client.clone();
            tokio::spawn(async move {
                let mut buf = vec![0u8; 8192];
                let Ok(Ok(n)) = tokio::time::timeout(Duration::from_secs(5), stream.read(&mut buf)).await else {
                    return;
                };
                if n == 0 {
                    return;
                }
                let req = String::from_utf8_lossy(&buf[..n]);
                let first_line = req.lines().next().unwrap_or("");
                if first_line.starts_with("OPTIONS ") {
                    let resp = "HTTP/1.1 204 No Content\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, OPTIONS\r\nConnection: close\r\n\r\n";
                    let _ = stream.write_all(resp.as_bytes()).await;
                    return;
                }
                let path = first_line.split_whitespace().nth(1).unwrap_or("");
                let query = path.split_once('?').map(|(_, q)| q).unwrap_or("");

                let mut target_url = String::new();
                let mut referer = String::new();
                let mut data_saver = false;
                let mut max_width: u32 = 840;
                let mut bypass_cache = false;

                for pair in query.split('&') {
                    if let Some((k, v)) = pair.split_once('=') {
                        match k {
                            "url" => target_url = percent_decode(v),
                            "referer" => referer = percent_decode(v),
                            "saver" => data_saver = v == "1" || v.eq_ignore_ascii_case("true"),
                            "w" => {
                                if let Ok(w) = v.parse::<u32>() {
                                    max_width = w.clamp(240, 1600);
                                }
                            }
                            "rs_retry" => bypass_cache = true,
                            _ => {}
                        }
                    }
                }

                // Serve local downloaded files directly if path starts with local://
                if target_url.starts_with("local://") {
                    let file_path = target_url.trim_start_matches("local://");
                    match tokio::fs::read(file_path).await {
                        Ok(bytes) => {
                            let ctype = guess_mime(file_path);
                            send_http_response(
                                &mut stream,
                                "200 OK",
                                ctype,
                                &bytes,
                                "public, max-age=604800",
                            )
                            .await;
                        }
                        Err(_) => {
                            send_http_response(
                                &mut stream,
                                "404 Not Found",
                                "text/plain",
                                b"local file not found",
                                "no-store",
                            )
                            .await;
                        }
                    }
                    return;
                }

                if target_url.is_empty()
                    || !(target_url.starts_with("http://") || target_url.starts_with("https://"))
                {
                    send_http_response(
                        &mut stream,
                        "400 Bad Request",
                        "text/plain",
                        b"invalid url",
                        "no-store",
                    )
                    .await;
                    return;
                }

                let ckey = cache_key(&target_url, data_saver, max_width);
                if !bypass_cache {
                    if let Some((cached, ctype)) = read_cache_entry(&ckey) {
                        send_http_response(
                            &mut stream,
                            "200 OK",
                            &ctype,
                            &cached,
                            "public, max-age=604800",
                        )
                        .await;
                        return;
                    }
                }

                let host = extract_host(&target_url).unwrap_or_else(|| "default".to_string());
                let sem = host_semaphore(&host).await;
                let Ok(_permit) = sem.acquire_owned().await else {
                    send_http_response(
                        &mut stream,
                        "503 Service Unavailable",
                        "text/plain",
                        b"proxy limiter closed",
                        "no-store",
                    )
                    .await;
                    return;
                };

                let resolved_referer = infer_referer(&target_url, &referer);
                let mut last_err = String::from("upstream fetch failed");
                let mut fetched: Option<(Vec<u8>, String)> = None;

                for attempt in 0..3u32 {
                    let mut builder = client
                        .get(&target_url)
                        .header("User-Agent", BROWSER_UA)
                        .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                        .header("Accept-Language", "en-US,en;q=0.9");
                    if let Some(ref ref_hdr) = resolved_referer {
                        builder = builder.header("Referer", ref_hdr.as_str());
                    }

                    match builder.send().await {
                        Ok(res) if res.status().is_success() => {
                            let ctype = res
                                .headers()
                                .get(reqwest::header::CONTENT_TYPE)
                                .and_then(|v| v.to_str().ok())
                                .map(|s| s.split(';').next().unwrap_or("image/jpeg").trim().to_string())
                                .unwrap_or_else(|| guess_mime(&target_url).to_string());
                            match res.bytes().await {
                                Ok(bytes) if !bytes.is_empty() => {
                                    fetched = Some((bytes.to_vec(), ctype));
                                    break;
                                }
                                Ok(_) => {
                                    last_err = "empty response body".to_string();
                                }
                                Err(e) => {
                                    last_err = format!("body read error: {}", e);
                                }
                            }
                        }
                        Ok(res) => {
                            let code = res.status().as_u16();
                            last_err = format!("upstream HTTP {}", code);
                            if !(code == 429 || code == 500 || code == 502 || code == 503 || code == 504) {
                                break;
                            }
                        }
                        Err(e) => {
                            last_err = e.to_string();
                        }
                    }

                    if attempt < 2 {
                        let backoff_ms = 260u64 * (1u64 << attempt);
                        tokio::time::sleep(Duration::from_millis(backoff_ms)).await;
                    }
                }

                drop(_permit);

                match fetched {
                    Some((raw_bytes, raw_ctype)) => {
                        let (final_bytes, final_ctype) = if data_saver {
                            let raw_ct_clone = raw_ctype.clone();
                            tokio::task::spawn_blocking(move || {
                                downscale_for_data_saver(raw_bytes, &raw_ct_clone, max_width)
                            })
                            .await
                            .unwrap_or_else(|_| (Vec::new(), raw_ctype))
                        } else {
                            (raw_bytes, raw_ctype)
                        };

                        if final_bytes.is_empty() {
                            send_http_response(
                                &mut stream,
                                "502 Bad Gateway",
                                "text/plain",
                                b"image processing failed",
                                "no-store",
                            )
                            .await;
                            return;
                        }

                        let key_clone = ckey.clone();
                        let ct_clone = final_ctype.clone();
                        let bytes_for_cache = final_bytes.clone();
                        tokio::task::spawn_blocking(move || {
                            write_cache_entry(&key_clone, &ct_clone, &bytes_for_cache);
                        });

                        send_http_response(
                            &mut stream,
                            "200 OK",
                            &final_ctype,
                            &final_bytes,
                            "public, max-age=604800",
                        )
                        .await;
                    }
                    None => {
                        send_http_response(
                            &mut stream,
                            "502 Bad Gateway",
                            "text/plain",
                            last_err.as_bytes(),
                            "no-store",
                        )
                        .await;
                    }
                }
            });
        }
    });
}

fn extract_origin(url: &str) -> Option<String> {
    let rest = url.split("://").nth(1)?;
    let scheme = url.split("://").next()?;
    let host = rest.split('/').next()?;
    Some(format!("{}://{}", scheme, host))
}

fn extract_host(url: &str) -> Option<String> {
    let rest = url.split("://").nth(1)?;
    let host = rest.split('/').next()?;
    Some(host.to_string())
}

pub fn guess_mime(path: &str) -> &'static str {
    let lower = path.split('?').next().unwrap_or(path).to_lowercase();
    if lower.ends_with(".png") {
        "image/png"
    } else if lower.ends_with(".webp") {
        "image/webp"
    } else if lower.ends_with(".gif") {
        "image/gif"
    } else if lower.ends_with(".avif") {
        "image/avif"
    } else if lower.ends_with(".svg") {
        "image/svg+xml"
    } else {
        "image/jpeg"
    }
}

pub fn percent_decode(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        match bytes[i] {
            b'+' => {
                out.push(b' ');
                i += 1;
            }
            b'%' if i + 2 < bytes.len() => {
                if let (Some(h), Some(l)) = (hex_val(bytes[i + 1]), hex_val(bytes[i + 2])) {
                    out.push((h << 4) | l);
                    i += 3;
                } else {
                    out.push(bytes[i]);
                    i += 1;
                }
            }
            b => {
                out.push(b);
                i += 1;
            }
        }
    }
    String::from_utf8_lossy(&out).to_string()
}

fn hex_val(b: u8) -> Option<u8> {
    match b {
        b'0'..=b'9' => Some(b - b'0'),
        b'a'..=b'f' => Some(b - b'a' + 10),
        b'A'..=b'F' => Some(b - b'A' + 10),
        _ => None,
    }
}
