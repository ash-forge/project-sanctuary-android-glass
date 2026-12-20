# Project Sanctuary Glass — Android Client (v2.2.0)

Native Jetpack Compose Android client for [Sanctuary Server](https://github.com/ash-forge/sanctuary-server) — **100% local, unrestricted, zero-telemetry sovereign fantasy & companion platform backed by native 64-bit HMB (`HAVENMEM`)**.

## Highlights in v2.2.0
- **Background-Safe Transmissions & Disconnect Recovery (`SanctuaryBackgroundService` + `SanctuarySessionStore`)**:
  - Leaving the app, switching tabs, or locking the screen no longer kills in-flight messages, SSE token streams, regenerations, continuations, selfies, or async scene renders.
  - Runs an Android 14–16 compliant `dataSync` Foreground Service only while work is active, then posts a tappable **Reply Ready / Scene Ready** notification if you're in another app and shuts itself down cleanly to save battery.
  - Paired with `sanctuary-server`'s disconnect-resilient generation & `/api/chat/inflight/{conversationId}` reattachment so even network handoffs (Wi-Fi ↔ 5G) never lose a reply.
- **Prefetched Sentence-Chunked Neural TTS (`AudioPlayerHelper`)**:
  - Splits long replies into ~240-char sentence chunks, prefetches chunk `i+1` while chunk `i` plays, raises read timeout to **180s** for CPU neural voices (`haven-voice` / Kokoro), and adds live `⏳` / `⏹ Stop` per-bubble playback controls.
- **Active Chats Pinned to Top & Tap-to-Zoom Portraits**:
  - Active conversations (`userMessageCount` / `lastChatAt`) automatically float to the top of the Drawer and Companion Lounge.
  - Tapping any companion's portrait bubble opens the fullscreen portrait lightbox.
- **Full Multi-LoRA & Remote Engine Control**:
  - Preserves all Tavern V2 + dual-LoRA card fields on save (`loraTriggers`, `secondaryLoraModel`, `secondaryLoraWeight`, `autoMatchLoras`) and adds full Primary/Secondary LoRA + trigger editing in **Vault → Bond**.
  - Remote **▶ Start / ⏹ Stop** controls for `haven-cpp`, `haven-diffusion`, and `haven-voice` directly in **Vault → Telemetry**.
- **Sovereign User Gender & Pronouns + Runtime Permissions**:
  - Full Gender & Pronouns presets synced to `/api/profile`, plus proper runtime `RECORD_AUDIO` and Android 13+ `POST_NOTIFICATIONS` permission flows.
- **Leaner APK**: Removed unused 7.88 MB legacy GLB/WebView assets.

## Previous Highlights (v2.1.0)
- **Full RP Craft Controls**: Non-destructive Swipes (`‹ 1/N ›`), Story Threads & Exact-Message Forking (`📖` / `🌿`), Director Whisper (`🎬 OOC`), 5 Writing Style presets + `▶ Continue`, Async Scene Rendering, 64-bit HMB Memory Vault + Semantic Search, PBKDF2-SHA256 Privacy Vault Gate (`HTTP 423`), and Android 15/16 edge-to-edge insets (`compileSdk = 36`, `targetSdk = 36`).

## Connecting to Your Sanctuary Server
1. Start `sanctuary-server` on your home machine (default port `5200`).
2. Open **Sanctuary** on Android → tap **⚙️** (or **Vault → ⚙️ Vault**).
3. Enter your local LAN or private mesh address (e.g. `192.168.1.50:5200` or `100.x.y.z:5200`) and tap **Connect** (or **📡 Detect**).

## Building Locally
```bash
# Optional: create a gitignored keystore.properties for release signing
./gradlew assembleRelease lintVitalRelease
```
