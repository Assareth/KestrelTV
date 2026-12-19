<div align="center">

  <img src="assets/brand/app_logo_wordmark.png" alt="KestrelTV" width="300" />

  <p>
    KestrelTV is an independent, performance-focused community fork of Nuvio TV for Android TV.
    <br />
    Rebranded in charcoal &amp; coral, stripped of unnecessary animations and startup errors, and hardened for Media3 playback and low-RAM TV hardware.
    <br />
    <strong>Android TV · Kotlin · Jetpack Compose · TV Material 3 · Media3 · GPL-3.0</strong>
  </p>

</div>

## Installation

<p align="left">
  <a href="https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV.apk">
    <img src="https://img.shields.io/badge/Download-KestrelTV.apk%20(Latest)-FF5A5F?style=for-the-badge&logo=android&logoColor=white" alt="Download KestrelTV.apk" />
  </a>
</p>

- **Direct download (always latest stable):** [`https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV.apk`](https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV.apk)
- **All releases & changelogs:** [github.com/Assareth/KestrelTV/releases](https://github.com/Assareth/KestrelTV/releases)

### Install directly on Android TV / Google TV (no PC, ADB, or USB drive)

1. Open **Google Play Store** on your TV and install **Downloader by AFTVnews** (or another browser/downloader app).
2. Enable unknown sources for that app: **Settings → Apps → Security & restrictions → Unknown sources** (or **Install unknown apps**) → allow **Downloader**.
3. Open **Downloader**, enter the direct link below, and press **Go**:
   ```text
   https://github.com/Assareth/KestrelTV/releases/latest/download/KestrelTV.apk
   ```
4. When the download finishes, select **Install** and open **KestrelTV**.

### Compatibility

- **OS:** Android TV / Google TV, Android 7.0+ (`minSdk 24`, `targetSdk 36`)
- **Architectures:** Universal APK (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`)
- **Package ID:** `app.kestrel.tv.debug` (keeps update compatibility with existing field installations)
- **Build:** R8-minified with embedded ART Baseline Profile

## Overview & Key Improvements

KestrelTV is derived from [NuvioMedia/NuvioTV](https://github.com/NuvioMedia/NuvioTV) `1.1.1` (`4cb3e3492`) and adapts its visual identity from KestrelMobile (`#0B0C0E` charcoal, `#FF5A5F` coral, `#FFB4B8` light coral, `#F4F4F5` text) while keeping the internal `com.nuvio.tv` package namespace and local-first setup.

Compared to upstream `1.1.1`, KestrelTV applies **75 commits across 336 files**:

- **Zero-animation, instant D-pad UI:** All `NuvioMotion` and `NuvioFocus` tokens are set to `0 ms` and `1.0x` scale, `NavHost` uses `EnterTransition.None` / `ExitTransition.None`, continuous GPU shimmer/pulse loops are removed from browsing/skeleton/loading overlays, and first-install defaults prioritize fast D-pad responsiveness (`startupSplashEnabled = false`, `focusedPosterBackdropExpandEnabled = false`, `episodeOptionsOverlayStyle = NONE`, `smoothBringIntoViewEnabled = false`, `fastHorizontalNavigationEnabled = true`).
- **Startup & local-first error elimination:** Shares a single `ActivityManager.getMemoryInfo` binder read at startup via `PhysicalRam` (without caching memory pressure), skips `SentryInitializer` main-thread `runBlocking` when `SENTRY_DSN` is blank, guards `AvatarRepository` and `ProfileBackgroundRepository` against unconfigured backends with `hasConfiguredBackend()` so local-first launches emit zero doomed Supabase RPC errors, and limits `JankStats` frame tracking to `BuildConfig.DEBUG`.
- **Adaptive RAM & bounded cache budgets:** `PerformancePolicyTable` scales Coil's in-memory image cache ceiling (`50%`–`100%`) by hardware tier and live `MemoryPressure`, while `ResultCaches` replaces 8 unbounded TMDB `ConcurrentHashMap` caches and unbounded trailer caches with weighted, pressure-aware LRUs.
- **Media3 / ExoPlayer lifecycle hardening:** Delays playback retries until foreground regardless of `releaseDecoderOnBackground` (both lightweight and full-rebuild paths), invalidates pending retries on in-place subtitle reload via `mediaSourceGeneration`, separates mute volume updates from source preparation in `TrailerPlayer`, clears only the owning `liveAllocator` atomically on early `releasePlayer()`, and caps low-RAM trailer buffering at `48 MiB`.

## Project Status & Verification Scope

> **Verification scope:** All metrics reported below come from static codebase analysis, deterministic policy tables (`PerformancePolicyTable`, `ResultCaches`, `NuvioMotion`), Gradle build artifacts (`assembleFullDebug`), the JVM unit-test suite (`2,737` tests), and real-device measurements on a Sony BRAVIA KD-50X72K (see Table 5).
>
> Installation on physical TV hardware or emulators, live FPS, wall-clock cold-start latency, DRM, D-pad behaviour, and native decoder memory RSS are **NOT TESTED** for this fork in this repository.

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

### Table 4 — Build Artifacts (`assembleFullDebug`) & Automated Test Coverage

| Artifact / Suite | Measured Value | Notes |
| --- | --- | --- |
| `app-full-armeabi-v7a-debug.apk` | `74,251,780` bytes (`70.81 MiB`) | 32-bit ARM ABI split |
| `app-full-arm64-v8a-debug.apk` | `76,129,192` bytes (`72.60 MiB`) | 64-bit ARM ABI split (primary modern Android TV) |
| `app-full-x86-debug.apk` | `76,815,976` bytes (`73.26 MiB`) | x86 ABI split |
| `app-full-x86_64-debug.apk` | `77,787,126` bytes (`74.18 MiB`) | x86_64 ABI split |
| `app-full-universal-debug.apk` | `156,954,554` bytes (`149.68 MiB`) | Multi-ABI universal APK (includes Media3, FFmpeg, libmpv, libass) |
| JVM unit tests (`:app:testFullDebugUnitTest`) | `2,734` passed · `1` skipped · `0` failed (`2,735` total) | `400` test files (up from `370` in `1.1.1`); 1 skipped in `FrameRateUtilsAfrTest` |
| Python branding & signing checks (`scripts/tests`) | All tests passing | Covers branding assets, README rules, and release signing configuration |

### Table 5 — Real-Device Benchmark: Sony BRAVIA `KD-50X72K` (MediaTek m7332, 1.65 GiB RAM, Android TV 11, 32-bit ARMv7)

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

> **Scope note:** these numbers come from a single device and a scripted D-pad session, not a statistical benchmark suite. Results will vary by device, content and addon set.

---

## Build from Source

```bash
git clone https://github.com/ErsiZyka/KestrelTV.git
cd KestrelTV
./gradlew :app:assembleFullDebug
```

Run verification suites:

```bash
./gradlew :app:testFullDebugUnitTest
python -m unittest discover -s scripts/tests -p "test_*.py"
```

KestrelTV uses Kotlin, Jetpack Compose, TV Material 3, and Media3. Development requires Android Studio, a JDK, and the Android SDK.

Brand assets are generated deterministically from the Kestrel glyph with `python scripts/branding/generate_tv_brand_assets.py` (Pillow required; no system fonts are used). See `scripts/branding/FONT_LICENSE.md` for the font licensing decision and `scripts/branding/licenses/Inter-OFL.txt` for the OFL text.

## Documentation

- [docs/BUILD.md](./docs/BUILD.md) — Signing contract, release safeguards, and build environment variables
- [docs/UPSTREAM.md](./docs/UPSTREAM.md) — Upstream `1.1.1` baseline snapshot and divergence tracking
- [docs/EXPORT.md](./docs/EXPORT.md) — Clean source snapshot export & pinned upstream input verification (`tools/export.py`, `tools/bootstrap.py`)
- [NOTICE.md](./NOTICE.md) — Third-party notices, licenses, and native/asset inventory
- [CONTRIBUTING.md](./CONTRIBUTING.md) — Contribution guidelines

## License and Upstream Attribution

KestrelTV is licensed under the [GNU General Public License v3.0](./LICENSE). It is an independent fork of [Nuvio TV](https://github.com/NuvioMedia/NuvioTV) (`NuvioMedia/NuvioTV`), which is also licensed under GPL-3.0; upstream copyright, attribution, and service credits are preserved.
