# Baseline build e QA — KestrelTV 1.1.1 (Fase 0)

- **Commit baseline**: `4cb3e3492a1e17a911702e74926bedecd593edea` (`Merge branch 'hotfix-1.1.1'`, 2026-11-21), detached nel clone `KestrelTV-baseline`, branch `kestrel/main` nel clone `KestrelTV`.
- **Versione**: `versionName 1.1.1`, `versionCode 1081`, `compileSdk/targetSdk 36`, `minSdk 24`.
- **Stato**: evidenze di build/test **riportate dai report di Fase 0** (`KestrelTV-evidence/SUMMARY.md` e log 00–09) e non rieseguite in questo task di documentazione. Misure runtime: **NOT TESTED**.
- **Sorgente**: clone `--no-hardlinks --no-checkout` da `NuvioTV`; checkout sorgente verificato invariato e pulito prima/dopo.

## 1. Ambiente di baseline

- Windows 11 10.0 amd64; Java `Eclipse Adoptium OpenJDK 21.0.12.1+1-LTS`; Gradle `8.13` (wrapper); Python `3.12.10`.
- Android SDK con build-tools `36.0.0`/`37.0.0` e platform `android-37.1` preesistenti; installato solo `platforms;android-36` con `sdkmanager` (exit 0, nessun prompt di licenza, nessuna licenza accettata dall'agente).
- NDK/CMake non usati: `DOVI_NATIVE_ENABLED`/`DOVI_*` non abilitati, `useLocalFfmpegDecoder` non abilitato; nessuna build nativa eseguita.
- `local.properties` non tracciato/gitignored con soli placeholder sintetici non segreti per `TRAKT_CLIENT_ID` e `TRAKT_CLIENT_SECRET`; nessuna credenziale reale, nessuna chiave release privata, nessun segreto riportato.
- `KestrelTV-baseline` e sorgente `NuvioTV`: `git status --porcelain` vuoto; solo path ignorati (`.gradle/`, `app/build/`, `build/`, `local.properties`).

## 2. Test — iniziali vs rerun

### Python (script di release)
- Comando: `PYTHONDONTWRITEBYTECODE=1 PYTHONPATH=scripts python -B -m unittest discover -s scripts/tests -v`
- Esito: **21 test passati**, 0 falliti/errori/skipped [R].

### Unit test Android full debug — prima esecuzione (senza `local.properties`)
- Comando: `./gradlew :app:testFullDebugUnitTest --console=plain --stacktrace`
- Esito: **2.546 test, 2 falliti, 1 skipped** [R]:
  - `LocalhostZeroCopyDataSourceTest.testHttpError404` FAILED;
  - `TraktAuthServiceTest.refresh token 400 clears credentials and prevents another refresh` FAILED;
  - skipped: `FrameRateUtilsAfrTest > live test real extensionless debrid MP4 URL detects frame rate` (`@Ignore` esistente, `FrameRateUtilsAfrTest.kt:828`).

### Causa e rerun Trakt
- Causa: `BuildConfig.TRAKT_CLIENT_ID`/`SECRET` vuoti (`app/build.gradle.kts:146-147`); `TraktAuthService.hasRequiredCredentials()` falso (`TraktAuthService.kt:120-122`), `refreshTokenIfNeeded` esce (`:262-263`), `TraktApi.refreshToken` mai chiamato → fallisce `coVerify` a `TraktAuthServiceTest.kt:40`.
- Rimedio di baseline: aggiunti placeholder non segreti in `local.properties` non tracciato; rigenerata `BuildConfig`.
- Rerun: `TraktAuthServiceTest` **1 test, 0 falliti, 0 skipped, 0,052 s**; XML corrente senza failure Trakt [R]. Nessuna modifica a sorgenti test.

### Localhost 404 — rerun isolato e suite piena
- Rerun mirato: `./gradlew :app:testFullDebugUnitTest --tests 'androidx.media3.datasource.LocalhostZeroCopyDataSourceTest' --rerun-tasks --console=plain` → **4/4 passati** (`testHttpError404` 1,049 s), exit 0 [R].
- Rerun completo con placeholder: `./gradlew :app:testFullDebugUnitTest --console=plain --stacktrace` → **2.546 test, 1 fallito, 0 errori, 1 skipped**; unico fail `LocalhostZeroCopyDataSourceTest.testHttpError404` [R].
- Causa: race della fixture loopback su Windows. `LocalhostZeroCopyDataSourceTest.kt:196-206` scrive 404 e chiude senza leggere la richiesta GET; il client in `LocalhostZeroCopyDataSource.open` legge il socket (bytecode AAR `lib-datasource-release.aar` riga 85/211) e riceve `IOException` (“Connessione interrotta dal software del computer host”) → `HttpDataSourceException` invece di `InvalidResponseCodeException`. Il commit `ba710a269` (fix AAR) è già antenato di `4cb3e34` e presente in `dev`. Fix test-only previsto nel piano foundation; nessuno skip aggiunto.
- XML correnti (report QA): 364 file XML, 2.546 test, 1 skipped, 1 failure, 0 errors; `LocalhostZeroCopyDataSourceTest` 4 test / 1 failure; `TraktAuthServiceTest` 1/0; `FrameRateUtilsAfrTest` 59 test / 1 skipped.

### Esito sintetico test al termine della baseline
- Suite **non completamente verde su Windows** al termine della baseline: 2.546 test, 1 failure flaky (Localhost) + 1 skipped AFR. Trakt risolto via configurazione locale non segreta. Il rerun isolato Localhost passa; il fix deterministico della fixture è nel piano.

## 3. Build APK e risultati

- Comando: `./gradlew :app:assembleFullDebug :app:assembleFullRelease --console=plain --stacktrace`
- Firma di prova: `CI_USE_DEBUG_SIGNING=true`; debug firmato con keystore debug temporanea (`keytool`, alias `androiddebugkey`, validità 10000); release firmata con debug keystore locale preesistente via `CI_USE_DEBUG_SIGNING=true`. **Nessuna chiave release privata, nessun publishing, nessuna installazione.**
- Esito: **BUILD SUCCESSFUL in 7m 2s**, 5 APK fullDebug + 5 APK fullRelease.
- Badging: fullDebug package `com.nuviodebug.com` (override debug), fullRelease package `com.nuvio.tv`; entrambi `versionName 1.1.1`, `versionCode 1081`, compile/target 36, min 24 [R].
- Firma: tutti i 10 APK verificati con `apksigner verify --verbose --print-certs`, exit 0; **solo APK Signature Scheme v2** (`v1=false, v2=true, v3=false, v3.1=false, v4=false`).
  - Cert debug (APK debug): DN `CN=Android Debug, O=Android, C=US`, cert SHA-256 `e44e2b52373c92cd32968a7fa49d076df5d06c716e596e0ef2e84dbdfd11e157`.
  - Cert debug locale (APK release firmati in prova): DN `C=US, O=Android, CN=Android Debug`, cert SHA-256 `a031ce713f34d7268e5fc8bfb59fb469de0b4d23657ed18311cdf8e2c9d10149`.
  - Release mapping SHA-256: `d395363cc1f4731a8a8f1650272e9198291193d1e1e663cf044256ad522092d5`.

### Dimensioni e hash APK (prova, non release)

| APK | Byte | SHA-256 | ABI (`.so`) | Firma (cert SHA-256) |
|---|---:|---|---|---|
| app-full-arm64-v8a-debug.apk | 75.522.149 | `279de2d529b0fc90df513f2ad5c334edbd1fce313b12e45ceadba0170c8ecf41` | arm64-v8a (26) | `e44e2b52…` |
| app-full-armeabi-v7a-debug.apk | 73.644.737 | `a654308dd66e4d3b0043b23917b5ea37b04e845dd97177990a31195032f083f5` | armeabi-v7a (26) | `e44e2b52…` |
| app-full-universal-debug.apk | 156.347.511 | `bbc14989ef90306b69709f78dd563d816777acbc368bc3088b7b818d3e6b9544` | 4 ABI (104) | `e44e2b52…` |
| app-full-x86-debug.apk | 76.208.933 | `8bdd49f6c11dc7fd6fdd7c504b1601f0fc183ea4d3174d59eb1ec7966fcb1885` | x86 (26) | `e44e2b52…` |
| app-full-x86_64-debug.apk | 77.180.083 | `bcbbd48bc0336e3ee587d03e6b93dc491c9fca30c327829d93a1ecb8f3a756e4` | x86_64 (26) | `e44e2b52…` |
| app-full-arm64-v8a-release.apk | 54.801.976 | `5502c14ad697f6422d88968d554d4ed6f9b2e47046688fe5ebebe2da622a917e` | arm64-v8a (26) | `a031ce71…` |
| app-full-armeabi-v7a-release.apk | 52.924.564 | `224d1588bb86b3b42f25547480ccf49f9aacd055dbcc53dae62f992097ab9973` | armeabi-v7a (26) | `a031ce71…` |
| app-full-universal-release.apk | 135.627.338 | `adfdabaaff765c61658d25982b586957a20a66b1005d544689ab667f0bead445` | 4 ABI (104) | `a031ce71…` |
| app-full-x86-release.apk | 55.488.756 | `656e3732f6b9ebd3d5a7e26891fb583f94d0e7bf898200565b7e5ff3fe4a4a9a` | x86 (26) | `a031ce71…` |
| app-full-x86_64-release.apk | 56.459.906 | `c87d7573a564000a79d480a3066e2827706757d5c995a67485cfee67ab7e2c6e` | x86_64 (26) | `a031ce71…` |

Note: ogni APK split contiene 1 ABI con 26 librerie `.so`; l'universale contiene 4 ABI × 26 = 104 `.so`. `app-full-universal-release.apk` (prova) 135.627.338 byte; debug universale 156.347.511 byte. I valori `e44e2b52…`/`a031ce71…` sono certificati **debug di prova**, non chiavi di release.

### Asset e profili statici
- 15 AAR locali in `app/libs` per circa 49 MB (misura statica sul clone).
- Profili ART in repo: `app/src/main/baseline-prof.txt` 37.781 righe / 3,9 MB; `app/src/main/startup-prof.txt` 39.405 righe / 4,1 MB; nessuna rigenerazione/benchmark eseguito.
- Wrapper/build script: SHA-256 registrati nei log 03–04; `gradle-wrapper.properties` non contiene `distributionSha256Sum` (verificato solo hash locale e contenuto jar); `bash -n` OK e parsing AST Python OK; `./gradlew --version` = Gradle 8.13/JVM 21.0.12.1.

## 4. Comandi ripetibili (con placeholder non segreti)

```bash
# 1) clone e pin base (destinazione assente)
git clone --no-hardlinks --no-checkout <NuvioTV> KestrelTV
cd KestrelTV
git checkout --detach 4cb3e3492a1e17a911702e74926bedecd593edea

# 2) platform Android 36 (solo se manca; SDK esistente)
<ANDROID_SDK>/cmdline-tools/latest/bin/sdkmanager.bat --sdk_root=<ANDROID_SDK> "platforms;android-36"

# 3) local.properties non tracciato con placeholder sintetici NON segreti
printf 'TRAKT_CLIENT_ID=ci-baseline-placeholder-client-id\nTRAKT_CLIENT_SECRET=ci-baseline-placeholder-client-secret\n' > local.properties

# 4) test Python
PYTHONDONTWRITEBYTECODE=1 PYTHONPATH=scripts python -B -m unittest discover -s scripts/tests -v

# 5) suite unit test full debug
./gradlew :app:testFullDebugUnitTest --console=plain --stacktrace

# 6) rerun mirato fixture localhost
./gradlew :app:testFullDebugUnitTest --tests 'androidx.media3.datasource.LocalhostZeroCopyDataSourceTest' --rerun-tasks --console=plain

# 7) build comparabile debug+release con firma debug di prova (keystore fuori repo)
export CI_USE_DEBUG_SIGNING=true
export NUVIO_RELEASE_STORE_FILE="$TEMP/ci-debug.jks"
export NUVIO_RELEASE_KEY_ALIAS=androiddebugkey
export NUVIO_RELEASE_KEY_PASSWORD="$DEBUG_STORE_PASSWORD"
export NUVIO_RELEASE_STORE_PASSWORD="$DEBUG_STORE_PASSWORD"
./gradlew :app:assembleFullDebug :app:assembleFullRelease --console=plain --stacktrace

# 8) verifica firma APK
<ANDROID_SDK>/build-tools/36.0.0/apksigner.bat verify --verbose --print-certs app/build/outputs/apk/full/release/app-full-universal-release.apk
```

I valori/segreti reali di firma e credenziali non sono inclusi e non devono essere committati; `$DEBUG_STORE_PASSWORD` è la password della keystore debug di prova, non una chiave release (valore omesso).

## 5. NOT TESTED e limiti

- **NOT TESTED runtime**: installazione/avvio su Android TV/emulatore, playback/DRM/decoder, D-pad/telecomando, cold start, jank/frame, PSS/heap/LMK/ANR, batteria/energia, rete reale, server locali, aggiornamento end-to-end.
- **NOT TESTED build**: `testFullReleaseUnitTest`, flavor `benchmark`/`playstore`, `androidTest`/instrumented, lint, macrobenchmark `baselineprofile`, build nativa DOVI/ffmpeg locale, build iOS.
- **Firma**: nessuna firma release reale, nessun publishing/upload; APK di prova non comparabili byte-per-byte con build che usano segreti reali (placeholder in `local.properties`).
- **Ambiente**: JDK 21 vs CI JDK 17; suite Windows non verde per race fixture Localhost; nessuna conferma Linux/JDK 17; wrapper non confrontato con checksum ufficiale indipendente.
- **Dati**: dimensioni/hash/firme/test sono quelli registrati nei log di Fase 0; non sono stati rigenerati in questo task. Il clone `KestrelTV` non contiene `local.properties` né artefatti di build.
