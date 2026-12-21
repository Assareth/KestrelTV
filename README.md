<div align="center">

  <img src="assets/brand/app_logo_wordmark.png" alt="KestrelTV" width="300" />

  <p>
    KestrelTV is an independent, performance-focused community fork of Nuvio TV for Android TV.
    <br />
    Rebranded in charcoal &amp; coral, built with an integrated in-app updater, stripped of unnecessary animations and startup stalls, and hardened for Media3 playback and low-RAM Smart TV hardware.
  </p>

  <p>
    <a href="https://github.com/Assareth/KestrelTV/releases/latest">
      <img src="https://img.shields.io/badge/Release-v1.1.2%20(1082)-FF5A5F?style=flat-square&logo=github&logoColor=white" alt="Release v1.1.2" />
    </a>
    <img src="https://img.shields.io/badge/Android%20TV-7.0%2B%20(API%2024%E2%80%9336)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android TV 7.0+" />
    <img src="https://img.shields.io/badge/Kotlin-Compose%20%7C%20Media3-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin Compose Media3" />
    <a href="./LICENSE">
      <img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square" alt="License GPL-3.0" />
    </a>
  </p>

</div>

---

## Download

<p align="center">
  <a href="https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV.apk">
    <img src="https://img.shields.io/badge/Download%20Universal-KestrelTV.apk%20(Recommended)-FF5A5F?style=for-the-badge&logo=android&logoColor=white" alt="Download Universal KestrelTV.apk" />
  </a>
</p>

<p align="center">
  <a href="https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV-armeabi-v7a.apk">
    <img src="https://img.shields.io/badge/armeabi--v7a-~50%20MiB-2B2F36?style=flat-square&logo=android&logoColor=FF5A5F" alt="Download armeabi-v7a APK" />
  </a>
  <a href="https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV-arm64-v8a.apk">
    <img src="https://img.shields.io/badge/arm64--v8a-~52%20MiB-2B2F36?style=flat-square&logo=android&logoColor=FF5A5F" alt="Download arm64-v8a APK" />
  </a>
  <a href="https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV-x86_64.apk">
    <img src="https://img.shields.io/badge/x86__64-~54%20MiB-2B2F36?style=flat-square&logo=android&logoColor=FF5A5F" alt="Download x86_64 APK" />
  </a>
  <a href="https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV-x86.apk">
    <img src="https://img.shields.io/badge/x86-~53%20MiB-2B2F36?style=flat-square&logo=android&logoColor=FF5A5F" alt="Download x86 APK" />
  </a>
  <a href="https://github.com/Assareth/KestrelTV/releases/latest/download/SHA256SUMS.txt">
    <img src="https://img.shields.io/badge/Checksums-SHA256SUMS.txt-2B2F36?style=flat-square&logo=checkmarx&logoColor=3DDC84" alt="SHA256SUMS.txt" />
  </a>
</p>

| File | Best For | Size (approx.) |
| --- | --- | ---: |
| **[`KestrelTV.apk`](https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV.apk)** | **Universal — recommended if you don't know your TV's architecture** | ~129 MiB |
| [`KestrelTV-arm64-v8a.apk`](https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV-arm64-v8a.apk) | Modern 64-bit Android TV / Google TV boxes & TVs | ~52 MiB |
| [`KestrelTV-armeabi-v7a.apk`](https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV-armeabi-v7a.apk) | 32-bit ARM Smart TVs (e.g. Sony BRAVIA, older Android TVs) | ~50 MiB |
| [`KestrelTV-x86_64.apk`](https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV-x86_64.apk) | 64-bit x86 emulators & devices | ~54 MiB |
| [`KestrelTV-x86.apk`](https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV-x86.apk) | 32-bit x86 emulators & devices | ~53 MiB |

- **All releases & changelogs:** [github.com/Assareth/KestrelTV/releases](https://github.com/Assareth/KestrelTV/releases)
- **Checksums:** [`SHA256SUMS.txt`](https://github.com/Assareth/KestrelTV/releases/latest/download/SHA256SUMS.txt) and [`KestrelTV.apk.sha256`](https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV.apk.sha256)

---

## Installation & Updating

### First-Time Install on Android TV / Google TV (no PC, ADB, or USB needed)

1. Install **Downloader by AFTVnews** from the Google Play Store on your TV.
2. Enable unknown sources for **Downloader**: **Settings → Apps → Security & restrictions → Unknown sources** (or **Install unknown apps**).
3. Open **Downloader**, enter the permanent universal link below, and press **Go**:
   ```text
   https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV.apk
   ```
4. When the download finishes, select **Install** and launch **KestrelTV**.

### Automatic In-App Updates (v1.1.2+)

Once KestrelTV `1.1.2` is installed, future updates happen **directly inside the app** — no manual sideloading required:

- **Automatic check:** Checks `https://api.github.com/repos/Assareth/KestrelTV/releases/latest` asynchronously on startup with a **12-hour cache**. Zero background polling and zero resident services.
- **Per-ABI downloads:** Automatically selects the smaller APK matching your TV's CPU architecture (e.g. `KestrelTV-armeabi-v7a.apk`, ~61% smaller than the universal build) and falls back to `KestrelTV.apk` when needed.
- **Verified before install:** Checks **SHA-256 checksum**, **`applicationId`**, **`versionCode`**, and **signing certificate** before launching Android's native package installer.
- **Playback-safe & D-pad friendly:** Never interrupts video or trailer playback; displays a charcoal/coral remote-friendly banner with **Download & Update** / **Later** plus progress and cancel controls.
- **Manual check:** Go to **Settings → Updates** anytime to see your installed version and trigger a manual check.
- **Data preserved:** All accounts, profiles, addons, preferences, and watch history remain intact across updates.

### Compatibility

- **OS:** Android TV / Google TV, Android 7.0+ (`minSdk 24`, `targetSdk 36`)
- **Architectures:** `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`, plus universal APK
- **Package ID:** `app.kestrel.tv.debug` (kept unchanged to preserve seamless in-place updates for existing installations)
- **Build:** Non-debuggable (`android:debuggable="false"`), R8-minified with embedded ART Baseline Profile

---

## Changelog

### v1.1.2 (`versionCode 1082`)
- **In-app updater:** Complete, lightweight updater locked strictly to `Assareth/KestrelTV` with 12-hour startup cache, prerelease/downgrade filtering, streaming progress & cancel, SHA-256 + signature verification, unknown-sources handling, and **Settings → Updates**.
- **Per-ABI APK distribution:** Publishes signed APKs for `arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`, and universal `KestrelTV.apk` with `SHA256SUMS.txt` (~61% smaller downloads on `armeabi-v7a` TVs).
- **TV addon sync fix:** Ensures remote sync updates primary addons when profiles use primary addons, fixes case-sensitive base64 manifest URL shadowing, and refreshes addons periodically and on manual sync.
- **Profile-switch stability fix:** Added ProGuard keep rules and defensive guards for `ContinueWatchingEnrichmentCache`, awaits profile persistence on switch, and closes the drawer cleanly before switching profiles.
- **Release hardening:** Verified `android:debuggable=false`, unchanged signing fingerprint, and duplicate-release guard on tag CI workflow.

### v1.1.1-kestrel
- Initial optimized KestrelTV build with charcoal & coral branding, `0 ms` motion tokens, R8 + ART Baseline Profile, MediaTek Mali Coil software bitmaps, bounded caches, Media3 hardening, and official Nuvio backend + email/password & QR login support.

---

## Overview & Smart TV Optimizations

KestrelTV is derived from [NuvioMedia/NuvioTV](https://github.com/NuvioMedia/NuvioTV) `1.1.1` (`4cb3e3492`) and adapts its visual identity from KestrelMobile (`#0B0C0E` charcoal, `#FF5A5F` coral, `#FFB4B8` light coral, `#F4F4F5` text) while keeping the internal `com.nuvio.tv` package namespace and Supabase sync compatibility.

Key optimizations for **Smart TVs with limited RAM and CPU**:

- **Zero-animation, instant D-pad UI:** All `NuvioMotion` and `NuvioFocus` tokens are set to `0 ms` and `1.0x` scale, `NavHost` uses `EnterTransition.None` / `ExitTransition.None`, continuous GPU shimmer/pulse loops are removed from browsing/skeleton/loading overlays, and first-install defaults prioritize fast D-pad responsiveness.
- **Startup & error elimination:** Shares a single `ActivityManager.getMemoryInfo` binder read at startup via `PhysicalRam`, skips `SentryInitializer` main-thread `runBlocking` when `SENTRY_DSN` is blank, guards `AvatarRepository` and `ProfileBackgroundRepository` against unconfigured backends, and limits `JankStats` frame tracking to `BuildConfig.DEBUG`.
- **Adaptive RAM & bounded cache budgets:** `PerformancePolicyTable` scales Coil's in-memory image cache ceiling (`50%`–`100%`) by hardware tier and live `MemoryPressure`, while `ResultCaches` replaces 8 unbounded TMDB `ConcurrentHashMap` caches and unbounded trailer caches with weighted, pressure-aware LRUs.
- **MediaTek Mali GPU stability:** Keeps `allowHardware(false)` in Coil to prevent GPU frame stalls on MediaTek Mali Smart TV chipsets.
- **Media3 / ExoPlayer lifecycle hardening:** Delays playback retries until foreground, invalidates pending retries on in-place subtitle reload via `mediaSourceGeneration`, separates mute volume updates from source preparation in `TrailerPlayer`, clears only the owning `liveAllocator` atomically on early `releasePlayer()`, and caps low-RAM trailer buffering at `48 MiB`.
- **Lightweight APK & runtime footprint:** Per-ABI R8-minified builds with embedded ART Baseline Profiles cut TV downloads to ~50 MiB, with zero resident updater services.

---

## Charts & Architecture Diagrams

### 1. UI Animation & Transition Latency (ms) — Before (`4cb3e3492`) vs KestrelTV (`0 ms`)

```mermaid
xychart-beta
    title "UI Transition & Motion Token Durations (ms) — Upstream 1.1.1 vs KestrelTV"
    x-axis ["quick", "fast", "NavHost", "sidebar", "splash", "overlay", "slow", "hero", "shimmer"]
    y-axis "Duration (ms)" 0 --> 1250
    bar "Upstream 1.1.1 (4cb3e3492)" [125, 180, 350, 385, 400, 400, 450, 480, 1200]
    bar "KestrelTV (main)" [0, 0, 0, 0, 0, 0, 0, 0, 0]
```

### 2. Compose Animation & GPU Offscreen Primitives in `app/src/main/java/`

```mermaid
xychart-beta
    title "Compose Animation & GPU Offscreen Call Sites (Before vs Now)"
    x-axis ["Infinite", "FloatAnim", "DpAnim", "Crossfade", "AnimVis", "Offscreen"]
    y-axis "Occurrences in app/src/main/java" 0 --> 70
    bar "Upstream 1.1.1 (4cb3e3492)" [15, 49, 29, 10, 66, 20]
    bar "KestrelTV (main)" [10, 40, 26, 6, 64, 18]
```

### 3. Coil RAM Image Cache Ceiling by Hardware Tier & Pressure (MiB)

```mermaid
xychart-beta
    title "Coil In-Memory Image Cache Ceiling (MiB) — Fixed Upstream vs Adaptive KestrelTV"
    x-axis ["1GB LowRAM", "2GB Balanced", "2GB ModPress", "4GB Perf", "4GB CritPress"]
    y-axis "Max Cache (MiB)" 0 --> 270
    bar "Upstream 1.1.1 (Fixed)" [38.4, 76.8, 76.8, 256.0, 256.0]
    bar "KestrelTV (Policy Cap)" [19.2, 65.3, 49.9, 256.0, 128.0]
```

### 4. Adaptive Performance & Memory Pipeline

```mermaid
flowchart LR
    Facts["DeviceFacts (RAM, Heap, Cores, SDK, ABI, Display)"] --> Policy["PerformancePolicyTable"]
    Pressure["Live MemoryPressure (NONE / LOW / MODERATE / CRITICAL)"] --> Policy
    Policy --> Coil["Coil MemoryCache (50%–100% of legacy ceiling)"]
    Policy --> Results["ResultCaches Weighted LRU (Metadata, Episodes, Header, Trailer)"]
    Policy --> Effects["UiEffectsPolicy (Blur, Prefetch, Opaque Spoiler Mask, Auto-Trailer)"]
    MemoryBudget["MemoryBudget.isLowRamTier"] --> TrailerPool["TrailerPlayerPool (48 MiB low-RAM / 100 MiB std)"]
```

---

## Before vs After Comparison Tables

### Table 1 — UI Speed, Motion Tokens & GPU Primitives

| Metric / Component | Before (`NuvioTV 1.1.1` / `4cb3e3492`) | Now (`KestrelTV` / `main`) | Delta |
| --- | --- | --- | --- |
| `NuvioMotion` durations (`quick` → `shimmer`) | `125 ms` – `1,200 ms` | `0 ms` across all 15 duration tokens | `-100%` motion delay |
| `NuvioFocus` & `NuvioMotion` scale transforms | `1.02x` focus, `1.01x` selected, `0.98x` pressed | `1.0x` (no scale churn) | `0` layout/scale motion |
| `NuvioNavHost` screen transitions | `350 ms` `fadeIn` / `fadeOut` | `EnterTransition.None` / `ExitTransition.None` | Instant navigation |
| `rememberInfiniteTransition` call sites | `15` | `10` (removed from card/skeleton/wordmark/loading overlays) | `-33%` |
| `animateFloatAsState` / `animateDpAsState` | `49` / `29` | `40` / `26` | `-18%` / `-10%` |
| `Crossfade` / `AnimatedVisibility` | `10` / `66` | `6` / `64` | `-40%` / `-3%` |
| `CompositingStrategy.Offscreen` layers | `20` | `18` | `-10%` |

### Table 2 — Startup Overhead, Eliminated Errors & Lean Defaults

| Area / Component | Before (`NuvioTV 1.1.1`) | Now (`KestrelTV`) | Measured Effect |
| --- | --- | --- | --- |
| `SentryInitializer.start` | `runBlocking(Dispatchers.IO)` + DataStore collector in `NuvioApplication.onCreate` | Immediate return when `BuildConfig.SENTRY_DSN` is blank | Eliminates main-thread startup stall & idle collector |
| `AvatarRepository` (local-first) | Fires `postgrest.rpc` even when no backend is configured | Guarded by `ServerConfiguration.hasConfiguredBackend()` | `0` doomed network calls & `0` startup exception logs |
| `ProfileBackgroundRepository` | Fires `get_member_profile_background_catalog` RPC and logs stacktrace warning | Guarded by `hasConfiguredBackend()` in `ensureLoaded()` | `0` recurring warning stacktraces on local-first launch |
| `AndroidPerformanceSignalSource` | 2 separate `ActivityManager.getMemoryInfo` binder IPCs during startup | 1 shared read via `PhysicalRam` (without caching pressure) | `-50%` startup RAM binder IPCs |
| `JankStats` frame monitor | Active in all builds with `Log.w("JankStats", ...)` | Active only when `BuildConfig.DEBUG` | `0` per-frame tracking & log overhead in release |
| Fresh-install layout defaults (`LayoutPreferenceDataStore`) | Splash on, backdrop expand on, episode overlay blur, smooth scroll on, fast nav off | Splash off, expand off, overlay `NONE`, smooth scroll off, fast nav on | Faster cold entry to Home & instant D-pad repeat |

### Table 3 — Memory Budgets, Bounded Caches & Media3 Stability

| Area / Scenario | Before (`NuvioTV 1.1.1`) | Now (`KestrelTV`) | Verification |
| --- | --- | --- | --- |
| TMDB in-memory caches (`TmdbMetadataService`) | 8 unbounded `ConcurrentHashMap` caches | Bounded weighted LRUs via `ResultCaches` (`METADATA 384`, `EPISODES 512`, `HEADER 32` × tier scale × pressure %) | `PerformanceRuntimeTest` & `ResultCaches` tests |
| Trailer preview & availability caches | Unbounded maps | Bounded via `ResultCaches` (`TRAILER 16` × tier scale × pressure %) | `PerformanceRuntimeTest` |
| Spoiler masks (`SpoilerMaskMode`) | Fetches image & constructs blur even when hidden | `SpoilerMaskMode.OPAQUE` skips image request & blur shader | `PerformanceUiEffectsPolicyTest` |
| Background playback retries | Retries could call `prepare()` or resume in background, even during `PLAYER_REBUILD_SETTLE_DELAY_MS` | Gated by `lifecycleBackground.first { !it }` and `awaitForegroundBeforePlayerPrepare` regardless of `releaseDecoderOnBackground` | `DelayedPlaybackRetryTest` (`10/10`) |
| In-place subtitle reload during retry | Pending retry on same player/URL could re-seek and re-prepare | `mediaSourceGeneration` + `invalidatePendingMediaRetries()` cancels & rejects stale retries | `DelayedPlaybackRetryTest` |
| `TrailerPlayer` mute toggle | `muted` keyed source-preparation effect (re-prepared & lost position) | `TrailerPlaybackEffects` separates volume from media source keys | `TrailerPlaybackEffectsTest` |
| Early `releasePlayer()` allocator cleanup | `liveAllocator` stayed globally referenced until `onCleared()` | `clearLiveAllocator(owner)` with `AtomicReference.compareAndSet` in `releaseLoadControl()` | `ReleaseLoadControlTest` (`4/4`) |
| `TrailerPlayerPool` buffer cap | Media3 default buffer (~144 MB) | `48 MiB` on `MemoryBudget.isLowRamTier`, `100 MiB` standard | `TrailerPlayerPool.kt` |

### Table 4 — Real-Device Benchmark: Sony BRAVIA `KD-50X72K` (MediaTek m7332, 1.65 GiB RAM, Android TV 11, 32-bit ARMv7)

Measured with `adb shell dumpsys gfxinfo` / `dumpsys meminfo` on a physical TV while navigating with the D-pad. "Before" is the stock `assembleFullDebug` build; "After" is the R8-minified `assembleFullBenchmark` build with ART Baseline Profile (`cmd package compile -m speed-profile`) plus the fixes below.

| Metric | Before (debug APK) | After (R8 + ART + fixes) | Change |
| --- | ---: | ---: | ---: |
| 90th percentile frame time | `77 ms` | `48 ms` | `-37.7%` |
| 95th percentile frame time | `150 ms` | `53 ms` | `-64.7%` |
| 99th percentile frame time | `550 ms` | `53 ms` | `-90.4%` |
| App memory (PSS) | `214.6 MB` | `133.2 MB` | `-37.9%` |
| Native heap | `50.0 MB` | `16.5 MB` | `-67.0%` |
| Java heap | `24.7 MB` | `15.8 MB` | `-36.0%` |
| Code in RAM | `62.3 MB` | `37.5 MB` | `-39.8%` |
| zRAM swap (PSS) | `5.1 MB` | `0.16 MB` | `-96.7%` |
| Trakt `IOException` log spam when disconnected | recurring | `0` | eliminated |
| Live JIT compiler stalls | present | `0` | eliminated |

```mermaid
xychart-beta
    title "Frame time percentiles on Sony KD-50X72K (ms, lower is better)"
    x-axis ["p90", "p95", "p99"]
    y-axis "ms" 0 --> 600
    bar [77, 150, 550]
    bar [48, 53, 53]
```

> Bars: first series = before, second series = after.

**What changed**

- **Player:** controls overlay no longer recomposes on every playback tick; scrub previews no longer copy the full UI state; closed subtitle menu does no work; sidecar subtitles use binary search; low-RAM `DefaultLoadControl` buffer cap.
- **Browse / details / streams:** no ExoPlayer instantiated on opening a title without a trailer; stream sorting and grouping run off the main thread; fewer badge-driven recompositions; bounded image decode sizes; removed unneeded offscreen compositing layers.
- **Build:** release-like R8 + ART profile instead of the debug build.
- **Stability:** ProGuard keep rules for Gson/`@Serializable` models in `data.local` and `core.sync` (without them R8 renamed fields and profile switching crashed).

**Known device finding:** on this MediaTek Mali GPU, enabling Coil hardware bitmaps caused GPU frame stalls, so `allowHardware(false)` is kept. After the final fix the GPU percentiles were `10 / 17 / 19 / 21 ms` (p50/p90/p95/p99) with no multi-second GPU stalls.

> **Verification scope:** These numbers come from real-device testing on a Sony BRAVIA `KD-50X72K` (including live Supabase sync, profiles, addons, watch history, and in-place upgrades) plus automated JVM unit tests. Results may vary by device, content, and addon set. DRM and emulator-specific behavior are not exhaustively tested.

---

## Build from Source

```bash
git clone https://github.com/Assareth/KestrelTV.git
cd KestrelTV
./gradlew :app:assembleFullBenchmark
```

Run verification suites:

```bash
./gradlew :app:testFullDebugUnitTest
python -m unittest discover -s scripts/tests -p "test_*.py"
```

KestrelTV uses Kotlin, Jetpack Compose, TV Material 3, and Media3. Development requires Android Studio, a JDK, and the Android SDK.

Brand assets are generated deterministically from the Kestrel glyph with `python scripts/branding/generate_tv_brand_assets.py` (Pillow required; no system fonts are used). See `scripts/branding/FONT_LICENSE.md` for the font licensing decision and `scripts/branding/licenses/Inter-OFL.txt` for the OFL text.

---

## Documentation

- [docs/UPDATER.md](./docs/UPDATER.md) — In-app updater architecture, security checks, and release contract
- [docs/BUILD.md](./docs/BUILD.md) — Signing contract, release safeguards, and build environment variables
- [docs/UPSTREAM.md](./docs/UPSTREAM.md) — Upstream `1.1.1` baseline snapshot and divergence tracking
- [docs/EXPORT.md](./docs/EXPORT.md) — Clean source snapshot export & pinned upstream input verification (`tools/export.py`, `tools/bootstrap.py`)
- [NOTICE.md](./NOTICE.md) — Third-party notices, licenses, and native/asset inventory
- [CONTRIBUTING.md](./CONTRIBUTING.md) — Contribution guidelines

---

## License and Upstream Attribution

KestrelTV is licensed under the [GNU General Public License v3.0](./LICENSE). It is an independent fork of [Nuvio TV](https://github.com/NuvioMedia/NuvioTV) (`NuvioMedia/NuvioTV`), which is also licensed under GPL-3.0; all original NuvioTV copyright notices, developer credits, and third-party service attributions are preserved.
