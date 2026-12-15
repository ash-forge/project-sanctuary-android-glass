# Project Sanctuary Glass — Android Client (v2.0)

Native Jetpack Compose Android client for [Sanctuary Server](https://github.com/ash-forge/sanctuary-server) — **100% local, sovereign, zero-telemetry AI companion platform backed by native 64-bit HMB (`HAVENMEM`)**.

## Highlights in v2.0.0
- **Real-Time SSE Token Streaming**: Live word-by-word responses over `/api/chat/stream` (with automatic fallback to `/api/chat/send`), plus inline **Voice**, **Regenerate**, **Edit**, **Delete**, and **Reset Chat** controls.
- **PBKDF2-SHA256 Privacy Vault Gate**: Automatically handles `HTTP 423 Locked`, locks on demand from the top bar, and unlocks via a dedicated PIN overlay.
- **64-Bit HMB Cognitive Memory & Semantic Search**: Inspect, commit, delete, and semantically search 128-dim vector memory anchors right from your phone (`/api/memories/{cardId}` & `/api/hmb/search`).
- **Companion Lounge & Instant Generator**: Search and filter companions by archetype, launch private chat or sovereign voice calls, or manifest brand-new companions on the fly (`/api/cards/generate-fantasy`).
- **Offline Neural Voice & Sovereign Calls**: Plays Sanctuary's local Vocal Forge / Kokoro / offline TTS audio (`/api/voice/tts`) with seamless device TTS fallback.
- **Bond, Wardrobe & Sovereign Profile**: All 4 moods (`CozyCaring`, `PlayfulWitty`, `PassionateIntimate`, `LoyalProtective`), preset & custom outfits, voice picker, and personal profile synced to 64-bit HMB.
- **Android 15/16 Edge-to-Edge Ready**: Safe status bar / display cutout & IME keyboard insets (`compileSdk = 36`, `targetSdk = 36`).

## Connecting to Your Sanctuary Server
1. Start `sanctuary-server` on your home machine (default port `5200`).
2. Open **Sanctuary** on Android → tap **⚙️** (or **Vault → ⚙️ Vault**).
3. Enter your local LAN or private mesh address (e.g. `192.168.1.50:5200` or `100.x.y.z:5200`) and tap **Connect** (or **📡 Detect**).

## Building Locally
```bash
# Optional: create a gitignored keystore.properties for release signing
./gradlew assembleRelease lintVitalRelease
```
