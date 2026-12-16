# Audit di base KestrelTV (Fase 0)

- **Base**: `NuvioMedia/NuvioTV` tag `1.1.1`, commit `4cb3e3492a1e17a911702e74926bedecd593edea` (`Merge branch 'hotfix-1.1.1'`, 2026-11-21).
- **Versione**: `versionName 1.1.1`, `versionCode 1081`, `compileSdk/targetSdk 36`, `minSdk 24` (`app/build.gradle.kts:128-139`).
- **Clone di sviluppo**: `KestrelTV`, branch `kestrel/main`, `origin` = `https://github.com/NuvioMedia/NuvioTV.git` (solo URL upstream; nessun fetch, push o pubblicazione).
- **Ambito di questa modifica**: solo documentazione e clone locale. Nessuna modifica a codice, risorse, build o release.
- **Metodo**: rilettura dei report di fase 0 (KestrelMobile, NuvioTV, QA test, baseline build/QA) e verifica statica sul clone. Nessuna build/test/device eseguita in questo task; le misure runtime restano **NOT TESTED** e i dati di build/test sono evidenze dei report richiamati in `BASELINE.md`.

Legenda: **F** = verificato staticamente nel repository; **R** = dato riportato dalla baseline di Fase 0, non rieseguito qui; **H** = ipotesi da validare con misura.

---

## 1. Architettura osservata (baseline 1.1.1)

- Monorepo Android con moduli `:app`, `:baselineprofile`, `:ffmpeg-decoder-downmix` (`settings.gradle.kts:26-29`); root project ancora denominato `"My Application"` (`settings.gradle.kts:26`).
- Kotlin + Jetpack Compose + TV Material 3, Hilt 2.58, Navigation Compose, DataStore Preferences, Retrofit/Moshi/OkHttp, Coil 3.3.0, Media3 **1.8.0** con moduli core sostituiti da AAR locali, MPV (`mpv-android-lib:0.1.12`) come secondo engine, Sentry opzionale (`gradle/libs.versions.toml`, `app/build.gradle.kts:443-608`).
- Unica `MainActivity`; attività launcher multiple per varianti icona (`app/src/main/AndroidManifest.xml:83-188`, `app/src/main/java/com/nuvio/tv/launcher/AppIconActivities.kt:5-15`). Navigazione centralizzata in `NuvioNavHost`.
- Flavor `full` e `playstore` (`app/build.gradle.kts:185-204`): `full` abilita updater/plugin/Cloudstream; `playstore` disabilita feature e permessi di update/foreground (`app/src/playstore/AndroidManifest.xml:5-24`).
- 1.377 file Kotlin sotto `app/src`; 166 file in `app/src/main/res`; 15 AAR locali in `app/libs` per circa 49 MB (`ls app/libs/*.aar`, `du -ch`). Nessuna scansione CVE/dipendenze eseguita.
- Persistenza DataStore/SharedPreferences e cache JSON su disco; nessuna dipendenza Room rilevata nei report. Player con Media3/MPV, libass, decoder AV1/MPEG-H/IAMF/FFmpeg, `lib-nuvio-engine-android-0.1.6.aar`, `nextlib` locale.

---

## 2. D-pad, focus e lifecycle TV

- **Focus/D-pad**: utility centrali `DpadThrottleModifier.kt:23-65` (gate repeat 80 ms orizzontale, 112 ms verticale) e `DpadFastScrollModifier.kt:94-260` (scroll frame-driven 3200 dp/s, timeout 160 ms). Usate in Home, dettagli, ricerca, cartelle e cataloghi (10 file). `LightweightCard.kt:54-156` evita ricomposizioni TV Material; gestisce solo `DPAD_CENTER`/`ENTER`/`NUMPAD_ENTER` (`:161-165`), con [H] gamepad/remoti che inviano `KEYCODE_BUTTON_A` da verificare.
- **Complessità**: circa 2.874 occorrenze focus/key handling, 74 `focusRestorer`, 139 `focusProperties`, 22 `focusGroup`; 19 file `androidTest` con 67 `@Test` non coprono una navigazione D-pad completa.
- **Lifecycle Activity**: `MainActivity` dichiara `configChanges` estesi (`app/src/main/AndroidManifest.xml:87`), evitando ricreazioni su TV. `onCreate` (`MainActivity.kt:366-399`) installa splash e avvia hook; `onResume` (`:1295-1313`) aggiorna accesso/sessione/sync; `onStart`/`onStop` (`:1375-1393`) gestiscono sync canale TV e pull periodici.
- **Lifecycle player**: `PlayerScreen.kt:482-516` chiama `pauseForLifecycle()` su `ON_PAUSE` (`PlayerRuntimeControllerMpv.kt:229-258`), `releaseForBackground()` su `ON_STOP` solo se `releaseDecoderOnBackground` è attivo (default `false`, `PlayerRuntimeController.kt:530`), `resumeForLifecycle()` su `ON_RESUME` senza auto-riprendere (`PlayerRuntimeControllerMpv.kt:289-322`). [H] impatto su dialoghi di sistema e codec trattenuto in background.
- **Stato**: 36 file usano `collectAsStateWithLifecycle`, 24 usano `collectAsState()`; [H] aggiornamenti in background su schermate pesanti da verificare.

## 3. Startup e lavoro in background

- `NuvioApplication.onCreate` (`NuvioApplication.kt:86-97`): `MemoryBudget.init(this)` prima di `super.onCreate()`, `SentryInitializer.start`, `PluginRuntimeHooks.onApplicationCreate`, `androidTvChannelSyncService.start()`, `serverUserStateProjection.start()`, lettura `app_locale`.
- **Blocco main thread**: `SentryInitializer.kt:27-33` esegue `runBlocking(Dispatchers.IO) { settings.enabled.first() }` in `Application.onCreate`; `SupabaseModule.kt:57-60` fa lo stesso alla creazione del client (`runBlocking(Dispatchers.IO)`). [H] jank/cold start; impatto non misurato.
- **Home**: grace 1,5 s e gate UI 5 s (`HomeViewModel.kt:428-436`, `HomeScreen.kt:75,206`); 4 cataloghi eager, concorrenza massima 3, refresh TTL 15 min (`HomeViewModel.kt:106,109,241,328`); `ReportDrawnWhen` (`HomeScreen.kt:243-244`). `MainActivity.kt:504-600` combina circa 11 flussi DataStore in `MainUiPrefs`.
- **Baseline profile**: `baselineprofile/` con `BaselineProfileGenerator`, `NuvioStartupBenchmark`, `NuvioFrameMetricsBenchmark`, `NuvioJourneys`, `NuvioUi`; target package hardcoded `com.nuvio.tv` / `com.nuvio.tv.debug` (`baselineprofile/src/main/java/com/nuvio/tv/baselineprofile/NuvioUi.kt:62-68`). Profili in repo: `baseline-prof.txt` 37.781 righe (3,9 MB) + `startup-prof.txt` 39.405 righe (4,1 MB), misure statiche; nessun benchmark eseguito in questo task. [R] `dev` contiene `baselineprofile` aggiornato ma non eseguito in CI.

## 4. Player, buffer, memoria e low-end

- **Media3 locale**: moduli `media3-exoplayer`, `media3-common`, `media3-datasource`, `media3-datasource-okhttp`, `media3-exoplayer-hls`, `media3-extractor` esclusi globalmente e sostituiti da AAR locali (`app/build.gradle.kts:401-409,522-530`).
- **Load control** (`NuvioExoPlayerPerformanceHelper.kt`): target nativo default 175 MB (`:51-57`), `minBufferMs 15 s` / `maxBufferMs 45 s` (`:58-59`), back buffer 15 s (`:62`), bitrate iniziale 50 Mbps (`:63`), pool condiviso 32 (`:66`), `targetBufferSizeMb` 250 (`:87`); `getSafeNativeMemoryLimitMb` = 100 MB sotto 1,15 GB, **200 MB** 1,15–2,3 GB, 500 MB 2,3–3,2 GB, 1000 MB 3,2–4,8 GB, 1600/2000 MB oltre (`:238-251`); allocator `DefaultAllocator` 64 KB e load control nativo (`:282-330`).
- **Rami di inizializzazione** (`PlayerRuntimeControllerInitialization.kt:487-600`): performance mode (`nuvioPerformanceModeEnabled=false` di default, `PlayerSettingsDataStore.kt:374`) → helper nativo; `bufferEngineEnabled=false` di default (`:390`) → `BitrateAwareLoadControl`; stock → `DefaultLoadControl` con back buffer 1,5 s. `BufferSettings.DEFAULT_TARGET_BUFFER_SIZE_MB=50` (`:225`).
- **Memoria**: `MemoryBudget.kt:18-54,115-147` (ratio heap 0,65/0,85, riserva 210 MB, tetto chunk 16 MB su low tier, dimezzamento heap per RAM <1,15 GB). `android:largeHeap="true"` (`app/src/main/AndroidManifest.xml:40`) e `useLegacyPackaging=true` (`app/build.gradle.kts:345`) aumentano il footprint; [R] issue #5088/#4772 su Fire TV 1,7 GB e #5151 FLAC.
- **Rischio H**: con `largeHeap` il tier è basato su heap (512 MB) e il dimezzamento scatta solo sotto 1,15 GB di RAM fisica: device 1,5–2 GB potrebbero essere classificati più capaci del reale. `dev` non è base stabile: `BitrateAwareLoadControl` usa riflessione su campi privati Media3 (`loadingStates`, `targetBufferBytes`, `internalPlayer`, `backBufferDurationUs`) e `TraktProgressService` è rimosso (-2.953 righe).
- **Decodifica**: `FrameRateUtils.kt:346-439` (match display mode con polling 60 ms, cache 64), priorità thread UI a `THREAD_PRIORITY_DISPLAY` (`PlayerScreen.kt:522-533`), fallback decoder (`PlayerRuntimeControllerInitialization.kt:887-961`), libass, tunneling e downmix. [R] fix frame-rate MediaTek mergiato e revertito (#5080/#5269).

## 5. Immagini, cache e rete

- **Coil**: `NuvioApplication.kt:101-188`: OkHttp immagini dispatcher 32/16 per host, DNS IPv4-first, `NoDelaySocketFactory`, timeout 4/5/8 s; memory cache 15% ≤2 GB / 20% ≤3 GB / 25% oltre; disk cache 200 MB in `cacheDir/image_cache` (`:178-182`); `allowHardware(false)` (`:160`) e `bitmapFactoryMaxParallelism(4)`.
- **Gap concreto**: `GridContentCard.kt:270-275` (logo landscape) e `:331-336` (`showLogo`) creano `ImageRequest` senza `.size(...)` → decodifica a risoluzione piena; [R] issue aperta #4817; confronto con `ContentCard.kt:275,290-296` che dimensiona correttamente. Presente anche in `dev`.
- **Rete**: `NetworkModule.kt:104-136` OkHttp cache 50 MB, timeout 30/60 s, header UA/Accept-Language; client addon dedicato con trust-all SSL e hostname verifier sempre vero (`NetworkModule.kt:147-164`); `usesCleartextTraffic="true"` (`app/src/main/AndroidManifest.xml:42`) e network security config permissiva. [H] traffico addon/self-hosted esposto su rete non fidata; da documentare e restringere per quanto compatibile.
- **Server locali**: NanoHTTPD avviati su richiesta (Addon, Repository, CustomPoster, DebridFormatter, StreamBadge) senza token nei `serve()` osservati e bind wildcard (`AddonConfigServer.kt:21,34-51,222-250`; `RepositoryConfigServer.kt:17,44-56,122-140`). [H] modifiche/letture da LAN non fidata sebbene le modifiche richiedano conferma TV (`AddonConfigServer.kt:156-202`).
- **Trakt polling**: `TraktProgressService.kt:258-259` `baseRefreshIntervalMs=60_000`, `maxRefreshIntervalMs=600_000`; ticker ogni 60 s (`:1014-1019`); `checkActivityChanged()` a ogni refresh (`:1058-1064`); backoff solo su fallimento (`:1025-1045`). [R] issue #5192 su volume chiamate `/sync/last_activities`; `dev` passa a 5 min con `TraktRefreshPolicy.kt:5-6` e rimuove il vecchio servizio. Non backportato in questa fase.

## 6. Build, firma e fornitura

- `namespace = "com.nuvio.tv"`, `applicationId = "com.nuvio.tv"` (`app/build.gradle.kts:129,134`), flavor `playstore` con `com.nuvio.app` (`:197`), override debug `com.nuviodebug.com`/`com.nuvio.appdebug` (`:365-369`). Updater hardcoded `GITHUB_OWNER="NuvioMedia"`, `GITHUB_REPO="NuvioTV"` (`:180-181`).
- **Firma**: `signingConfigs.release` contiene fallback in chiaro per alias/password (`app/build.gradle.kts:121-126`) e `debug` usa la signing config release (`:225-226`). I valori non sono riportati in questa sede. [H] rischio sicurezza e di riproducibilità; da rimuovere in fase Security.
- **ABI/native**: splits `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64` + universal (`app/build.gradle.kts:304-310`); `pickFirsts` su `libc++_shared.so` e `libav*.so` (`:347-356`); `useLegacyPackaging=true`; `extractNativeLibs=true` (`AndroidManifest.xml:41`). Solo `dovi_bridge` imposta `max-page-size=16384`; allineamento 16 KB degli AAR prebuilt non verificato. [R] AAR locali 21,7–28,8 MB di solo `.so` per ABI; APK 1.1.1 53,6–57,2 MB per ABI e 138,5 MB universal.
- **Dipendenze/reproducibilità**: 15 AAR locali senza checksum/verifica dipendenze; `gradle.properties:9` `-Xmx6144m`; wrapper Gradle 8.13 senza `distributionSha256Sum`; download in build assenti in 1.1.1 (presenti in `dev` per Usenet/sherpa). `compileSdk 36` allineato; root project `"My Application"`.
- **CI**: `.github/workflows/pr-full-debug-build.yml:69-70` e `.github/workflows/android-release.yml:219-221` eseguono solo test `com.nuvio.tv.updater.*` + assemble; nessuna suite unitaria completa, lint, androidTest o macrobenchmark in CI. Release richiede secret `LOCAL_PROPERTIES_BASE64`, `LOCAL_DEV_PROPERTIES_BASE64`, keystore (`android-release.yml:33-38,100-104`). Workflow/`CONTRIBUTING.md`/issue automation sono ancora quelli Nuvio.

## 7. Licenze e attribuzioni

- `LICENSE`: GNU GPL v3 (673 righe, `LICENSE:1-673`); il fork resta GPL-3.0 con obbligo di sorgente corrispondente e notice.
- `ffmpeg-decoder-downmix/NOTICE.md:1-26` dichiara base AndroidX Media3 Apache-2.0 e downmix adattato da Kodi `GPL-2.0-or-later`, modulo distribuito GPL-3.0-only con notice Apache preservati.
- **Gap**: gli altri AAR locali (Media3 fork, `lib-nuvio-engine`, `nextlib-mediainfo`, `nuvio-libass`, decoder AV1/IAMF/MPEG-H, QuickJS, MPV, libdovi) non hanno notice/offerte sorgente dedicate in repo; `app/libs/README.md:1-13` descrive solo il decoder FFmpeg. `DV7/libdovi` contiene solo archivi `.a`. La schermata `LicensesAttributionsScreen.kt:353-357,410-422` espone GPL e alcune librerie, ma non la riga Kestrel né i testi mancanti. `dev` aggiunge `native/usenet/licenses/`, non presente in 1.1.1.
- **Attribuzione fork**: in 1.1.1 la schermata mostra solo `Nuvio TV` (`app/src/main/res/values/strings.xml:444-445`, `LicensesAttributionsScreen.kt:353-357`); dovrà mostrare sia Kestrel TV sia il progetto upstream Nuvio TV, preservando GPL e notice.

## 8. Test e stato della suite

- Conteggio statico in 1.1.1: `app/src/test` 369 file / 2.511 `@Test`; `app/src/testFull` 4 file / 11 `@Test`; `app/src/androidTest` 19 file / 67 `@Test`; totale 392 file / 2.589 `@Test` (grep). Esecuzione Gradle resa: **2.546 test** (differenza dovuta a parametrizzazioni/istanze).
- **Run iniziale** [R, `BASELINE.md`]: 2.546 test, **2 falliti**, 1 skipped — `LocalhostZeroCopyDataSourceTest.testHttpError404` e `TraktAuthServiceTest.refresh token 400 clears credentials and prevents another refresh`.
- **Trakt**: causa configurazione compile-time (`BuildConfig.TRAKT_CLIENT_ID/SECRET` vuoti → `TraktAuthService.kt:120-122,262-263` esce prima della `coVerify` a `TraktAuthServiceTest.kt:40`). Con placeholder non segreti in `local.properties` il test passa (XML 1 test, 0 fail, 0,052 s). [R]
- **Localhost 404**: test flaky su Windows: fallisce nella full suite, passa isolato (4/4, 1,049 s). La fixture `LocalhostZeroCopyDataSourceTest.kt:196-206` scrive il 404 e chiude senza leggere la richiesta GET; `LocalhostZeroCopyDataSource.open` (AAR `lib-datasource-release.aar`, bytecode riga 85/211) legge il socket e riceve `IOException`/`HttpDataSourceException` invece di `InvalidResponseCodeException`. Il commit `ba710a269` (fix AAR) è già antenato di `4cb3e34`. [R] Serve fix test-only (drenare la richiesta) + rerun ripetuto.
- **Skip**: `FrameRateUtilsAfrTest > live test real extensionless debrid MP4 URL detects frame rate` è `@Ignore("Live integration test requiring active debrid credentials")` (`FrameRateUtilsAfrTest.kt:828`), con URL placeholder; resta skipped documentato, nessuno skip aggiunto. [R]
- **Python**: 21 test in `scripts/tests` passati [R].
- **CI**: solo test updater in workflow (`pr-full-debug-build.yml:70`, `android-release.yml:221`), non l'intera suite.

## 9. Rischi P0–P3 (sintesi; dettaglio in `KNOWN_ISSUES.md`)

Scala: **P0** bloccante per fork/rilascio o sicurezza critica; **P1** alto (fork, privacy, continuità, regressione); **P2** medio (qualità, compliance, manutenibilità); **P3** basso/pulizia.

| ID | Livello | Rischio | Evidenza (base `4cb3e34`) |
|---|---|---|---|
| KI-01 | **P0** | Identità e updater non isolati: `applicationId com.nuvio.tv` e updater verso `NuvioMedia/NuvioTV`; auto-install e confronto semver senza `versionCode`; rischio firma/upgrade incrociato. | `app/build.gradle.kts:134,180-181`; `UpdateRepository.kt:17-60`; `UpdateJobService.kt:82-108,115-145`; `VersionUtils.kt:73-77` |
| KI-02 | **P0** | Fallback firma in chiaro nel build script e debug firmato con signing release; da rimuovere e ruotare. | `app/build.gradle.kts:119-126,225-226` |
| KI-03 | **P0** | Baseline test non verde/deterministica su Windows: fixture 404 + dipendenza credenziali Trakt; blocca il gate QA. | `LocalhostZeroCopyDataSourceTest.kt:187-227`; `TraktAuthServiceTest.kt:17-43`; `TraktAuthService.kt:120-122,262-263` |
| KI-04 | **P1** | `dev`/beta non stabili e lontani: 1.432 commit / 1.214 file rispetto a 1.1.1; riflessione su campi privati Media3; fix e revert; non adottare senza decisione e matrice test. | report Fase 0 NuvioTV; `UPSTREAM.md` |
| KI-05 | **P1** | Startup main-thread con `runBlocking` su DataStore/Supabase; [H] jank/cold start non misurato. | `SentryInitializer.kt:27-33`; `SupabaseModule.kt:57-60`; `NuvioApplication.kt:86-97` |
| KI-06 | **P1** | Pressione memoria/low-end: target nativo 200 MB per RAM 1,15–2,3 GB, `largeHeap=true`, buffer/decoder; [H] LMK/ANR su 1–2 GB. | `NuvioExoPlayerPerformanceHelper.kt:56,238-251`; `app/src/main/AndroidManifest.xml:40`; `MemoryBudget.kt:18-54,115-147` |
| KI-07 | **P1** | Trakt polling ogni 60 s e `last_activities` a ogni giro; rischio quota (#5192); `dev` ha 5 min ma non è adottato. | `TraktProgressService.kt:258-259,1014-1019,1058-1064` |
| KI-08 | **P1** | `GridContentCard` decodifica logo a piena risoluzione senza `.size()`; impatto memoria immagini. | `GridContentCard.kt:270-275,331-336`; `ContentCard.kt:275,290-296` |
| KI-09 | **P1** | Server NanoHTTPD locali senza token e bind wildcard; cleartext globale e trust-all addon; [H] esposizione LAN/MITM. | `AddonConfigServer.kt:21,34-51,222-250`; `RepositoryConfigServer.kt:17,44-56,122-140`; `NetworkModule.kt:147-164`; `AndroidManifest.xml:42` |
| KI-10 | **P2** | Complessità D-pad/focus e copertura insufficiente; [H] gamepad non gestito in `LightweightCard`. | `LightweightCard.kt:54-165`; `DpadThrottleModifier.kt:23-65`; `DpadFastScrollModifier.kt:94-260`; 19 file androidTest |
| KI-11 | **P2** | Lifecycle player: pausa sempre su `ON_PAUSE`, resume non automatico, rilascio decoder default false; [H] codec/UX su overlay/dialoghi. | `PlayerScreen.kt:482-516`; `PlayerRuntimeControllerMpv.kt:229-322`; `PlayerRuntimeController.kt:530` |
| KI-12 | **P2** | `allowHardware(false)` + `largeHeap` + cache disco (200 MB Coil + 50 MB OkHttp + 50 MB addon + VOD opt-in); trade-off memoria/storage su TV piccole. | `NuvioApplication.kt:151-188`; `NetworkModule.kt:104-136`; `PlayerMediaSourceFactory.kt:261-290` |
| KI-13 | **P2** | Build/native: AAR prebuilt 49 MB, `pickFirsts`, `useLegacyPackaging`, allineamento 16 KB non verificato su tutti i `.so`, ABI fallback `AbiSelector` su nomi inattesi. | `app/build.gradle.kts:304-358`; `app/libs/*.aar`; `AbiSelector.kt:15-40` |
| KI-14 | **P2** | Copertura CI limitata ai soli test updater + assemble; niente suite completa/lint/androidTest/macrobenchmark. | `.github/workflows/pr-full-debug-build.yml:69-70`; `.github/workflows/android-release.yml:219-221` |
| KI-15 | **P2** | Licenze/provenienza incomplete per AAR prebuilt e font; manca attribuzione Kestrel e notice Kestrel; `CONTRIBUTING.md`/workflow restano Nuvio; `docs/` e `scripts/*` sono in `.gitignore`. | `LICENSE`; `ffmpeg-decoder-downmix/NOTICE.md`; `app/libs/README.md`; `LicensesAttributionsScreen.kt:353-357`; `.gitignore:44,64` |
| KI-16 | **P2** | Test/build non riproducibili pienamente: placeholder in `local.properties`, JDK 21 vs CI 17, wrapper senza checksum in `gradle-wrapper.properties`, nessun dependency verification; release con firma reale non eseguita. | `gradle.properties:9`; `.github/workflows/android-release.yml:33-38,100-104,219-221`; `BASELINE.md` |
| KI-17 | **P3** | Incoerenze nome/metadati: root project `"My Application"`, `assets/nuviotv.png`, testi README/attribuzioni Nuvio, `ACCESSIBILITY_HANDOVER.md` con nota NDK stantia. | `settings.gradle.kts:26`; `README.md:1-32`; `ACCESSIBILITY_HANDOVER.md` |
| KI-18 | **P3** | Cache disco multiple (Coil 200 MB + OkHttp 50 MB + addon + VOD opt-in); [H] consumo storage su TV con spazio limitato. | `NuvioApplication.kt:178-182`; `NetworkModule.kt:104-136`; `PlayerMediaSourceFactory.kt:261-290` |
| KI-19 | **P3** | `dev` aggiunge download in build (Usenet/sherpa), `sherpa-onnx` senza notice nel repo 1.1.1 e maggiore superficie nativa; non adottato. | report Fase 0 NuvioTV; `UPSTREAM.md` |

> Nota: la baseline 1.1.1 non presenta un P0 di sicurezza/crash conclamato oltre ai punti sopra; eventuali P0 runtime (perdita dati/download, playback/DRM) richiedono test su device e sono **NOT TESTED**.

## 10. Decisioni approvate per il fork (non ancora implementate)

Vedi `ARCHITECTURE.md` per la specifica e `ROADMAP.md` per le fasi. In sintesi: fork stabile GPL-3.0; base `1.1.1` `4cb3e34`; namespace interno `com.nuvio.tv` preservato per JNI/compatibilità; `applicationId app.kestrel.tv` (debug `.debug`); scheme `kestrel-tv`; aggiornamenti esclusivi `ErsiZyka/KestrelTV` fail-closed senza canale autorizzato; nessun servizio privato upstream o chiave mobile; modalità locale preservata; branding ufficiale da KestrelMobile adattato TV; Media3/Compose TV/minSdk 24 invariati; Performance Engine centralizzato `AUTO/ULTRA_LITE/LITE/BALANCED/PERFORMANCE` multiparametrico con isteresi, nessun cap video RAM, nessun cambio `largeHeap` senza benchmark.

## 11. Lacune dell'audit e NOT TESTED

- Nessuna build, test Gradle, lint, androidTest o device/emulatore eseguito in questo task; tutte le misure runtime (cold start, jank, PSS, LMK/ANR, batteria, frame rate, rete reale, D-pad) sono **NOT TESTED**.
- Dati di esecuzione (2.546 test, 10 APK, dimensioni/firme, hash) provengono dai report di Fase 0 e sono riportati in `BASELINE.md`; non sono stati rigenerati qui.
- Nessuna verifica dinamica di backend/servizi esterni, nessuna scansione CVE, nessuna verifica di allineamento 16 KB degli ELF prebuilt, nessuna verifica di build iOS (fuori scope: base Android TV).
- I file `local.properties`/`local.dev.properties` non sono presenti nel clone; i segreti reali non sono stati letti né riportati.
