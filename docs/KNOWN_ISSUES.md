# Known Issues — KestrelTV (base 1.1.1, Fase 0)

- **Base**: `4cb3e3492a1e17a911702e74926bedecd593edea` (`1.1.1`).
- **Stato di questo documento**: elenco rischi noti dalla Fase 0. Nessun codice applicativo è stato modificato in questo task; i riferimenti di piano/fase indicano dove verranno trattati.
- **Scala**: **P0** = blocca fork/rilascio o sicurezza critica; **P1** = alto (continuità, privacy, regressione, compliance); **P2** = medio (qualità, manutenibilità, copertura); **P3** = basso/pulizia.
- **Misure runtime**: **NOT TESTED**; vedi `BASELINE.md` §5.

## P0 — bloccanti

### KI-01 — Identità e updater non isolati
- **Evidenza**: `applicationId = "com.nuvio.tv"` (`app/build.gradle.kts:134`); `GITHUB_OWNER="NuvioMedia"`, `GITHUB_REPO="NuvioTV"` (`:180-181`); `UpdateRepository.kt:17-60` interroga GitHub upstream; `UpdateJobService.kt:82-108,115-145` scarica e installa in idle (Android 12+); `VersionUtils.kt:73-77` confronta solo la semver e ignora `versionCode`; `AbiSelector.kt:15-40` con fallback all'ultimo APK.
- **Impatto**: rischio di download/auto-install di APK Nuvio, conflitto di firma/appId, confronto versioni incoerente con `versionCode`; fork non indipendente.
- **Trattamento**: **piano foundation Task 4** (fail-closed: solo `ErsiZyka/KestrelTV`, policy + test) e **Task 3** (applicationId `app.kestrel.tv`, debug `.debug`); bump `versionCode` > 1086 in fase 9 prima di release. Non implementato oggi.

### KI-02 — Segreti/fallback di firma nel build
- **Evidenza**: `app/build.gradle.kts:119-126` valori di fallback in chiaro per alias/password keystore (valori non riportati); `debug` usa la signing config release (`:225-226`).
- **Impatto**: rischio sicurezza e release non riproducibili/firmate in modo improprio.
- **Trattamento**: **Fase 12 / Fase 9** — rimuovere fallback, usare env/local.properties/CI secret, debug con debug key; ruotare eventuali chiavi. Non in foundation per non ampliare il piano.

### KI-03 — Baseline test non deterministica
- **Evidenza**: `LocalhostZeroCopyDataSourceTest.kt:196-206` chiude il socket senza drenare la richiesta GET; `LocalhostZeroCopyDataSourceTest.kt:187-227` fallisce in suite Windows e passa isolato (`BASELINE.md` §2). `TraktAuthServiceTest.kt:17-43` fallisce senza `BuildConfig.TRAKT_CLIENT_ID/SECRET` non vuoti (`app/build.gradle.kts:146-147`; `TraktAuthService.kt:120-122,262-263`). `FrameRateUtilsAfrTest.kt:828` è `@Ignore` live esistente.
- **Impatto**: suite non verde, gate QA non affidabile, dipendenza da credenziali/ambiente.
- **Trattamento**: **piano foundation Task 1** (fix test-only fixture + loop 10/10) e **Task 2** (`TraktCredentials` iniettabili, senza `Assume`/skip/credenziali). Non implementato oggi.

## P1 — alti

### KI-04 — Divergenza upstream e candidato `dev` instabile
- **Evidenza**: `UPSTREAM.md` §2-3: `1.1.1..dev` 1.432 commit / 1.214 file / +193.651/-22.378; `dev` `1.2.0-beta.7` non pubblicata; `BitrateAwareLoadControl` usa riflessione su campi privati Media3; `TraktProgressService` rimosso; download Usenet/sherpa in build; fix MediaTek revertito (#5080/#5269).
- **Impatto**: regressioni/merge costosi e dipendenze native/build non riproducibili se si adotta `dev`.
- **Trattamento**: base congelata `1.1.1`; backport solo su decisione, commit pinnato, test e benchmark (Fasi 6/7/11). Vedi `UPSTREAM.md` §4-5.

### KI-05 — Startup main-thread `runBlocking`
- **Evidenza**: `SentryInitializer.kt:27-33` (`runBlocking` su DataStore in `Application.onCreate`, `NuvioApplication.kt:86-97`); `SupabaseModule.kt:57-60` (`runBlocking(Dispatchers.IO)` alla creazione client).
- **Impatto**: [H] jank/cold start; **NOT TESTED**.
- **Trattamento**: Fase 8 — inizializzazione lazy/background e misura con `NuvioStartupBenchmark`; non modificare senza dati.

### KI-06 — Pressione memoria e low-end
- **Evidenza**: target nativo 200 MB per RAM 1,15–2,3 GB e 175 MB default (`NuvioExoPlayerPerformanceHelper.kt:56,238-251`); `largeHeap=true` (`app/src/main/AndroidManifest.xml:40`); `useLegacyPackaging=true` (`app/build.gradle.kts:345`); `MemoryBudget.kt:18-54,115-147`; issue #5088/#4772/#5151 nel report Fase 0.
- **Impatto**: [H] LMK/ANR e stutter su device 1–2 GB; classificazione tier basata su heap con `largeHeap` 512 MB.
- **Trattamento**: Fasi 3/6/11 — Performance Engine multiparametro con isteresi, nessun cap video RAM, nessun cambio `largeHeap` senza benchmark; misurare 1/1,7/2/4 GB.

### KI-07 — Trakt polling 60 s
- **Evidenza**: `TraktProgressService.kt:258-259` (base 60.000 ms, max 600.000 ms), `:1014-1019` ticker, `:1058-1064` `checkActivityChanged` a ogni refresh; issue #5192; `dev` usa 5 min (`TraktRefreshPolicy.kt:5-6`) ma non è adottato.
- **Impatto**: consumo quota API `/sync/last_activities`, rischio 429/`Retry-After`.
- **Trattamento**: Fase 7 — refresh condizionale 5 min con test e misura; backport mirato solo dopo decisione.

### KI-08 — `GridContentCard` senza `.size()`
- **Evidenza**: `GridContentCard.kt:270-275` e `:331-336` creano `ImageRequest` senza `.size(...)`; confronto `ContentCard.kt:275,290-296`; issue #4817 (anche in `dev`).
- **Impatto**: decodifica a piena risoluzione, picchi heap/GC su TV.
- **Trattamento**: Fase 5 / Task branding non correlato; fix `.size(...)` con test/verifica sizing.

### KI-09 — Server locali e rete permissiva
- **Evidenza**: `AddonConfigServer.kt:21,34-51,222-250` e `RepositoryConfigServer.kt:17,44-56,122-140` (NanoHTTPD senza token nei `serve()` osservati e bind wildcard; conferma TV per modifiche `:156-202`); `NetworkModule.kt:147-164` trust-all addon; `app/src/main/AndroidManifest.xml:42` cleartext globale; `network_security_config.xml` permissivo.
- **Impatto**: [H] lettura/modifica configurazioni/URL/segreti su LAN non fidata, MITM su traffico addon.
- **Trattamento**: Fase 7/12 — token per sessione, bind loopback/controllo LAN, policy cleartext/trust-all documentata e ristretta; test di sicurezza.

## P2 — medi

### KI-10 — Complessità e copertura focus/D-pad
- **Evidenza**: ~2.874 hit focus/key, 74 `focusRestorer`, 139 `focusProperties`; `LightweightCard.kt:54-165` (solo `DPAD_CENTER`/`ENTER`/`NUMPAD_ENTER`); 19 file `androidTest` / 67 `@Test` non coprono navigazione D-pad completa (report Fase 0).
- **Impatto**: regressioni focus, supporto gamepad/remoti incompleto.
- **Trattamento**: Fase 4/10 — test Compose/D-pad e verifica su telecomandi/gamepad.

### KI-11 — Lifecycle player
- **Evidenza**: `PlayerScreen.kt:482-516`, `PlayerRuntimeControllerMpv.kt:229-322`, `PlayerRuntimeController.kt:530` (`releaseDecoderOnBackground=false` default); `ON_PAUSE` mette in pausa, `ON_RESUME` non riprende automaticamente.
- **Impatto**: [H] codec trattenuto in background, UX su dialoghi/overlay; **NOT TESTED** su device.
- **Trattamento**: Fase 6/11 — matrice lifecycle/device e decisione default con dati.

### KI-12 — Bitmap su heap, `largeHeap`, cache disco
- **Evidenza**: `NuvioApplication.kt:151-188` (`allowHardware(false)`, memory cache % con `largeHeap`, disk cache 200 MB), `NetworkModule.kt:104-136` (cache 50 MB), `PlayerMediaSourceFactory.kt:261-290` (VOD cache opt-in); `app/src/main/AndroidManifest.xml:40`.
- **Impatto**: [H] pressione heap/Java su 1–2 GB e storage su TV piccole.
- **Trattamento**: Fasi 3/5/11 — misura PSS/storage e policy centralizzata; nessun cambio senza benchmark.

### KI-13 — Build/native/ABI
- **Evidenza**: 15 AAR locali ~49 MB (`app/libs`), solo 21,7–28,8 MB di `.so` per ABI (report), `pickFirsts` (`app/build.gradle.kts:347-356`), `useLegacyPackaging=true` (`:345`), `extractNativeLibs=true` (`AndroidManifest.xml:41`), solo `dovi_bridge` imposta `max-page-size=16384`; `AbiSelector.kt:15-40` fallback ultimo APK.
- **Impatto**: [H] duplicati/conflitti ABI, allineamento 16 KB non verificato, fallback ABI errato su nomi asset inattesi.
- **Trattamento**: Fase 9 — audit ELF 16 KB, checksum/provenance, verifica split; test policy ABI.

### KI-14 — Copertura CI limitata
- **Evidenza**: `.github/workflows/pr-full-debug-build.yml:69-70` e `.github/workflows/android-release.yml:219-221`: solo `--tests 'com.nuvio.tv.updater.*'` + assemble; nessuna suite completa, lint, androidTest, macrobenchmark; workflow ancora Nuvio.
- **Impatto**: regressioni non intercettate.
- **Trattamento**: Fase 9/10 — CI Kestrel dedicata con suite completa/lint/test Python, nessun bypass.

### KI-15 — Licenze, attribuzioni e provenance
- **Evidenza**: `LICENSE` GPLv3; `ffmpeg-decoder-downmix/NOTICE.md:1-26`; `app/libs/README.md:1-13` solo decoder FFmpeg; nessun notice dedicato per gli altri AAR/native (`lib-nuvio-engine`, `nextlib`, `nuvio-libass`, decoder, QuickJS, MPV, libdovi); `LicensesAttributionsScreen.kt:353-357,410-422` mostra solo Nuvio TV; `strings.xml:444-445`; `CONTRIBUTING.md`/workflow Nuvio.
- **Impatto**: obblighi GPL/LGPL/Apache/MIT/OFL non documentati; attribuzione fork/Kestrel assente; rischio compliance alla distribuzione.
- **Trattamento**: **piano Task 5** per nome/attribuzione Kestrel + upstream Nuvio; Fase 12 per inventario notice/testi sorgente/AAR.

### KI-16 — Riproducibilità e verifica fornitura
- **Evidenza**: `gradle.properties:9` `-Xmx6144m`; `gradle-wrapper.properties` senza `distributionSha256Sum`; nessun dependency verification/lockfile; release workflow richiede secret (`android-release.yml:33-38,100-104`); baseline JDK21 vs CI JDK17; `local.properties` placeholder; nessuna build release reale/firma reale.
- **Impatto**: build non deterministiche, supply chain non verificata, segreti/ambiente necessari.
- **Trattamento**: Fasi 9/12 — wrapper checksum, verifica dipendenze, CI riproducibile, firma release sicura.

## P3 — bassi/pulizia

### KI-17 — Nome/metadati incoerenti
- **Evidenza**: `settings.gradle.kts:26` rootProject `"My Application"`; `README.md:1-32` e `assets/nuviotv.png` ancora Nuvio; `ACCESSIBILITY_HANDOVER.md` nota NDK stantia; `docs/` e `scripts/*` ignorati (`.gitignore:44,64`).
- **Impatto**: confusione branding/repository, file documentali facili da perdere.
- **Trattamento**: Task 5 branding/README; Fase 9 pulizia nomi; whitelist `.gitignore` per `scripts/branding/`.

### KI-18 — Cache disco multiple
- **Evidenza**: `NuvioApplication.kt:178-182` (Coil 200 MB), `NetworkModule.kt:104-136` (OkHttp 50 MB), `PlayerMediaSourceFactory.kt:261-290` (VOD opt-in), cache addon/sottotitoli (report).
- **Impatto**: [H] consumo storage su TV con spazio limitato.
- **Trattamento**: Fase 5/11 — misurare occupazione reale e definire budget cache.

### KI-19 — `dev` aggiunge download e superficie nativa
- **Evidenza**: report Fase 0: `dev` scarica `libnuvio_usenet.so` per ABI con SHA-256 e `sherpa-onnx` in build; `native/usenet/licenses/`; `mpv 0.2.2`, engine `0.1.9`; APK beta.6 73,7–80,3 MB/ABI, 216,8 MB universal.
- **Impatto**: build dipendente da rete, maggiore dimensione/dipendenze; `sherpa-onnx` senza notice nel repo 1.1.1.
- **Trattamento**: non adottato in foundation; Fase 9/12 se si deciderà un backport (checksum, notice, licenze, test).

## Note operative
- Nessun P0/P1 sopra è dichiarato risolto in questo task; KI-01/KI-03 sono affrontati dal piano foundation, KI-02 da Fase 9/12.
- Le voci **[H]** richiedono misura/device (Fase 11) prima di modificare default o dichiarare miglioramenti.
- Nessun segreto o dato personale è riportato; i valori di fallback del build script non sono trascritti.
