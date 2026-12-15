# Project Sanctuary Glass — Android Client (v2.1.0)

Native Jetpack Compose Android client for [Sanctuary Server](https://github.com/ash-forge/sanctuary-server) — **100% local, unrestricted, zero-telemetry sovereign fantasy & companion platform backed by native 64-bit HMB (`HAVENMEM`)**.

## Highlights in v2.1.0
- **Full RP Craft Controls in Chat**:
  - **Non-Destructive Swipes (`‹ 1/N ›`)**: Regenerate replies and cycle seamlessly across every alternate take stored in `.hmb`.
  - **Story Threads & Exact-Message Forking (`📖` / `🌿`)**: Manage multiple story branches per companion or branch a new alternate timeline from any message.
  - **Director Whisper (`🎬 OOC`)**: Inject out-of-character scene pacing, mood, or plot cues at depth without breaking immersion.
  - **5 Writing Style Presets + `▶ Continue`**: Cycle between `VividNovel`, `ActionRpg`, `SlowBurnProse`, `SnappyChat`, and `Unchained`, or tap `▶ Continue` to keep narration flowing.
- **Non-Blocking Async Scene Rendering (`haven-diff-server`)**: Chat streams back immediately while `haven-diff-server` renders LoRA-locked scene art in the background, hot-swapping finished visuals cleanly into Chat and Moments.
- **Roleplay Mode, Live Scene & HMB Chapter Chronicles**: Configure all 5 RP modes (`FantasyRpg`, `SlowBurn`, `DevotedPartner`, `SliceOfLife`, `CardPure`), live scene location, depth-injected Author's Note, and distill chapters into permanent 64-bit `.hmb` memory anchors right from the Partner tab.
- **Dynamic Sovereign Voice Roster**: Auto-discovers custom forged **Vocal Forge** (`:18940`) and **Haven Voice** voices via `/api/voice/voices` with zero cloud calls.
- **1-Click Fantasy Character Forge**: Choose an RP mode in the Lounge and manifest a complete companion (card, greetings, lorebooks, voice, and portrait) from a single prompt.
- **PBKDF2-SHA256 Privacy Vault Gate & Android 15/16 Edge-to-Edge**: Handles `HTTP 423 Locked`, locks/unlocks on demand, and respects display cutouts & IME insets (`compileSdk = 36`, `targetSdk = 36`).

## Connecting to Your Sanctuary Server
1. Start `sanctuary-server` on your home machine (default port `5200`).
2. Open **Sanctuary** on Android → tap **⚙️** (or **Vault → ⚙️ Vault**).
3. Enter your local LAN or private mesh address (e.g. `192.168.1.50:5200` or `100.x.y.z:5200`) and tap **Connect** (or **📡 Detect**).

## Building Locally
```bash
# Optional: create a gitignored keystore.properties for release signing
./gradlew assembleRelease lintVitalRelease
```
