use std::sync::atomic::{AtomicU16, Ordering};
use std::time::Duration;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpListener;

pub const BROWSER_UA: &str =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

static PROXY_PORT: AtomicU16 = AtomicU16::new(0);

pub fn get_port() -> u16 {
    PROXY_PORT.load(Ordering::Relaxed)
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
            .timeout(Duration::from_secs(20))
            .build()
            .unwrap_or_default();

        loop {
            let Ok((mut stream, _)) = listener.accept().await else {
                continue;
            };
            let client = client.clone();
            tokio::spawn(async move {
                let mut buf = vec![0u8; 8192];
                let Ok(n) = stream.read(&mut buf).await else {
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
                for pair in query.split('&') {
                    if let Some((k, v)) = pair.split_once('=') {
                        if k == "url" {
                            target_url = percent_decode(v);
                        } else if k == "referer" {
                            referer = percent_decode(v);
                        }
                    }
                }

                // Serve local downloaded files directly if path starts with file:// or absolute local
                if target_url.starts_with("local://") {
                    let file_path = target_url.trim_start_matches("local://");
                    if let Ok(bytes) = tokio::fs::read(file_path).await {
                        let ctype = guess_mime(file_path);
                        let header = format!(
                            "HTTP/1.1 200 OK\r\nContent-Type: {}\r\nContent-Length: {}\r\nAccess-Control-Allow-Origin: *\r\nCache-Control: public, max-age=86400\r\nConnection: close\r\n\r\n",
                            ctype,
                            bytes.len()
                        );
                        let _ = stream.write_all(header.as_bytes()).await;
                        let _ = stream.write_all(&bytes).await;
                        return;
                    }
                }

                if target_url.is_empty() || !(target_url.starts_with("http://") || target_url.starts_with("https://")) {
                    let resp = "HTTP/1.1 400 Bad Request\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: 11\r\nConnection: close\r\n\r\ninvalid url";
                    let _ = stream.write_all(resp.as_bytes()).await;
                    return;
                }

                let mut builder = client
                    .get(&target_url)
                    .header("User-Agent", BROWSER_UA)
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
                if !referer.is_empty() {
                    builder = builder.header("Referer", &referer);
                } else if let Some(origin) = extract_origin(&target_url) {
                    builder = builder.header("Referer", format!("{}/", origin));
                }

                match builder.send().await {
                    Ok(res) if res.status().is_success() => {
                        let ctype = res
                            .headers()
                            .get(reqwest::header::CONTENT_TYPE)
                            .and_then(|v| v.to_str().ok())
                            .unwrap_or("image/jpeg")
                            .to_string();
                        if let Ok(bytes) = res.bytes().await {
                            let header = format!(
                                "HTTP/1.1 200 OK\r\nContent-Type: {}\r\nContent-Length: {}\r\nAccess-Control-Allow-Origin: *\r\nCache-Control: public, max-age=86400\r\nConnection: close\r\n\r\n",
                                ctype,
                                bytes.len()
                            );
                            let _ = stream.write_all(header.as_bytes()).await;
                            let _ = stream.write_all(&bytes).await;
                            return;
                        }
                    }
                    Ok(res) => {
                        let msg = format!("upstream {}", res.status());
                        let resp = format!(
                            "HTTP/1.1 502 Bad Gateway\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                            msg.len(),
                            msg
                        );
                        let _ = stream.write_all(resp.as_bytes()).await;
                        return;
                    }
                    Err(e) => {
                        let msg = e.to_string();
                        let resp = format!(
                            "HTTP/1.1 502 Bad Gateway\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                            msg.len(),
                            msg
                        );
                        let _ = stream.write_all(resp.as_bytes()).await;
                        return;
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

pub fn guess_mime(path: &str) -> &'static str {
    let lower = path.to_lowercase();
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
