use crate::models::{LibraryData, ProgressData, SyncResult};
use crate::storage::{
    load_achievements, load_library, load_progress, save_library, save_progress,
};
use serde::{Deserialize, Serialize};
use std::net::SocketAddr;
use std::sync::atomic::{AtomicU16, Ordering};
use std::time::Duration;
use tauri::AppHandle;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::{TcpListener, UdpSocket};

static SYNC_PORT: AtomicU16 = AtomicU16::new(48292);

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PeerDevice {
    pub device_id: String,
    pub device_name: String,
    pub ip: String,
    pub port: u16,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct SyncPayload {
    library: LibraryData,
    progress: ProgressData,
}

pub fn get_port() -> u16 {
    SYNC_PORT.load(Ordering::Relaxed)
}

pub async fn broadcast_presence(device_id: String, device_name: String) -> anyhow::Result<()> {
    let socket = UdpSocket::bind("0.0.0.0:0").await?;
    socket.set_broadcast(true)?;
    let payload = serde_json::json!({
        "app": "kotoma",
        "deviceId": device_id,
        "deviceName": device_name,
        "port": get_port()
    })
    .to_string();
    socket
        .send_to(payload.as_bytes(), "255.255.255.255:48291")
        .await?;
    Ok(())
}

pub async fn discover_peers(timeout_ms: u64) -> Vec<PeerDevice> {
    let mut peers = Vec::new();
    let Ok(socket) = UdpSocket::bind("0.0.0.0:48291").await else {
        return peers;
    };
    let mut buf = [0u8; 1024];
    let deadline = tokio::time::Instant::now() + Duration::from_millis(timeout_ms);

    while tokio::time::Instant::now() < deadline {
        let remaining = deadline.saturating_duration_since(tokio::time::Instant::now());
        match tokio::time::timeout(remaining, socket.recv_from(&mut buf)).await {
            Ok(Ok((len, addr))) => {
                if let Ok(val) = serde_json::from_slice::<serde_json::Value>(&buf[..len]) {
                    if matches!(val["app"].as_str(), Some("kotoma") | Some("readingspace")) {
                        let device_id = val["deviceId"].as_str().unwrap_or_default().to_string();
                        let device_name = val["deviceName"].as_str().unwrap_or("Peer").to_string();
                        let port = val["port"].as_u64().unwrap_or(48292) as u16;
                        if !peers.iter().any(|p: &PeerDevice| p.device_id == device_id) {
                            peers.push(PeerDevice {
                                device_id,
                                device_name,
                                ip: addr.ip().to_string(),
                                port,
                            });
                        }
                    }
                }
            }
            _ => break,
        }
    }
    peers
}

pub fn spawn_sync_server(app: AppHandle) {
    tauri::async_runtime::spawn(async move {
        let primary: SocketAddr = "0.0.0.0:48292".parse().unwrap();
        let listener = match TcpListener::bind(primary).await {
            Ok(l) => l,
            Err(_) => match TcpListener::bind("0.0.0.0:0").await {
                Ok(l) => l,
                Err(_) => return,
            },
        };
        if let Ok(addr) = listener.local_addr() {
            SYNC_PORT.store(addr.port(), Ordering::Relaxed);
        }

        loop {
            let Ok((mut stream, _)) = listener.accept().await else {
                continue;
            };
            let app = app.clone();
            tokio::spawn(async move {
                let mut buf = vec![0u8; 65536];
                let Ok(n) = stream.read(&mut buf).await else {
                    return;
                };
                if n == 0 {
                    return;
                }
                let req = String::from_utf8_lossy(&buf[..n]).to_string();
                let first_line = req.lines().next().unwrap_or("");

                let body = if first_line.contains("/sync/manifest") {
                    let lib = load_library(&app).unwrap_or_default();
                    let prog = load_progress(&app).unwrap_or_default();
                    serde_json::json!({
                        "status": "ok",
                        "version": 3,
                        "seriesCount": lib.series.len(),
                        "updatedAt": lib.updated_at.max(prog.updated_at)
                    })
                    .to_string()
                } else if first_line.contains("/sync/export") {
                    let lib = load_library(&app).unwrap_or_default();
                    let prog = load_progress(&app).unwrap_or_default();
                    let ach = load_achievements(&app).unwrap_or_default();
                    serde_json::json!({
                        "library": lib,
                        "progress": prog,
                        "achievements": ach
                    })
                    .to_string()
                } else if first_line.starts_with("POST /sync/merge") {
                    let body_str = req.split("\r\n\r\n").nth(1).unwrap_or("{}");
                    if let Ok(incoming) = serde_json::from_str::<SyncPayload>(body_str) {
                        let (sm, pm) = merge_local(&app, incoming).unwrap_or((0, 0));
                        serde_json::json!({
                            "success": true,
                            "message": "Merged successfully",
                            "seriesMerged": sm,
                            "progressMerged": pm
                        })
                        .to_string()
                    } else {
                        serde_json::json!({
                            "success": false,
                            "message": "Invalid sync payload",
                            "seriesMerged": 0,
                            "progressMerged": 0
                        })
                        .to_string()
                    }
                } else {
                    serde_json::json!({ "status": "ok", "app": "kotoma" }).to_string()
                };

                let resp = format!(
                    "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n{}",
                    body.len(),
                    body
                );
                let _ = stream.write_all(resp.as_bytes()).await;
            });
        }
    });
}

fn merge_local(app: &AppHandle, incoming: SyncPayload) -> anyhow::Result<(u32, u32)> {
    let mut local_lib = load_library(app)?;
    let mut local_prog = load_progress(app)?;
    let mut series_merged = 0u32;
    let mut progress_merged = 0u32;

    for col in incoming.library.collections {
        if !local_lib.collections.contains(&col) {
            local_lib.collections.push(col);
        }
    }
    for s in incoming.library.series {
        if let Some(pos) = local_lib.series.iter().position(|x| x.id == s.id) {
            if s.updated_at > local_lib.series[pos].updated_at {
                local_lib.series[pos] = s;
                series_merged += 1;
            }
        } else {
            local_lib.series.push(s);
            series_merged += 1;
        }
    }
    for (k, v) in incoming.progress.items {
        let should_update = match local_prog.items.get(&k) {
            Some(existing) => v.updated_at > existing.updated_at,
            None => true,
        };
        if should_update {
            local_prog.items.insert(k, v);
            progress_merged += 1;
        }
    }
    for h in incoming.progress.history {
        if !local_prog.history.contains(&h) {
            local_prog.history.push(h);
        }
    }
    save_library(app, &local_lib)?;
    save_progress(app, &local_prog)?;
    Ok((series_merged, progress_merged))
}

pub async fn sync_with_peer(app: &AppHandle, ip: &str, port: u16) -> anyhow::Result<SyncResult> {
    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(10))
        .build()?;
    let url = format!("http://{}:{}/sync/export", ip, port);
    let incoming: SyncPayload = client.get(&url).send().await?.json().await?;
    let (sm, pm) = merge_local(app, incoming)?;

    // Push our merged state back
    let merged = SyncPayload {
        library: load_library(app)?,
        progress: load_progress(app)?,
    };
    let push_url = format!("http://{}:{}/sync/merge", ip, port);
    let _ = client.post(&push_url).json(&merged).send().await;

    Ok(SyncResult {
        success: true,
        message: format!("Synced with {}:{}", ip, port),
        series_merged: sm,
        progress_merged: pm,
    })
}
