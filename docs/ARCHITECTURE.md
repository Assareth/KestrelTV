# Architettura e decisioni KestrelTV (specifica Fase 0)

- **Stato del documento**: specifica approvata per il fork; descrive anche modifiche future non ancora implementate. Implementato in questo task: solo clone, documentazione e piano operativo.
- **Base**: `NuvioMedia/NuvioTV` `1.1.1`, commit `4cb3e3492a1e17a911702e74926bedecd593edea`; branch di sviluppo `kestrel/main`; `origin` clone = `https://github.com/NuvioMedia/NuvioTV.git`.
- **Specifica operativa**: `docs/superpowers/plans/2026-12-16-kestrel-foundation.md`.
- **Stato misure**: tutte le misure runtime sono **NOT TESTED** (nessuna build/device in questo task); evidenze statiche e di build nei documenti `AUDIT.md`, `BASELINE.md`, `KNOWN_ISSUES.md`.

Legenda: **[IMPLEMENTATO-OGGI]** presente nella base o nel clone; **[DECISIONE]** vincolo approvato; **[FUTURO]** da realizzare nel piano/fasi; **[NON IMPLEMENTATO]** esplicitamente fuori da questo task.

---

## 1. Decisioni approvate

| ID | Decisione | Vincolo operativo |
|---|---|---|
| D-01 | Fork stabile GPL-3.0 | Base bloccata su `1.1.1` `4cb3e34`; `LICENSE` GPLv3 preservata; ogni modifica distribuita resta GPL-3.0 con sorgente corrispondente e notice; nessuna adozione automatica di `dev`/beta. |
| D-02 | Identità distinta, namespace interno preservato | `applicationId` `app.kestrel.tv`; suffisso `.debug` per la build debug; `namespace` e package Kotlin restano `com.nuvio.tv`/`com.nuvio.tv.*`; classi launcher, componenti JNI e nomi librerie native non cambiano. Scheme deep link `kestrel-tv`; `stremio` resta per gli addon; `nuvio://` non è più accettato. |
| D-03 | Aggiornamenti esclusivi e fail-closed | Solo `ErsiZyka/KestrelTV`; nessuna chiamata API, download, job o install se il canale non è autorizzato esplicitamente; nessun aggiornamento da `NuvioMedia/NuvioTV`; nessun push/pubblicazione. |
| D-04 | Nessun servizio privato upstream o chiave mobile; modalità locale preservata | Non importare da KestrelMobile endpoint/backend Nuvio, chiavi Supabase/anon, URL legali o servizi mobile; nessun segreto nel repo. La modalità locale (profili, addon, file locali, nessun account obbligatorio) resta il percorso predefinito e funzionante senza configurazione. Le integrazioni opzionali usano solo configurazione esplicita dell'utente/build locale. |
| D-05 | Branding ufficiale da KestrelMobile adattato TV | Nome visualizzato `Kestrel TV`; palette charcoal `#0B0C0E`, coral `#FF5A5F`, light coral `#FFB4B8`, testo `#F4F4F5`; glifo/wordmark/icone/banner/splash derivati dal branding KestrelMobile; attribuzione Kestrel TV + upstream Nuvio TV; fonti/asset/licenze tracciati. Nessun ID, chiave o risorsa mobile copiata alla cieca. |
| D-06 | Stack e requisiti invariati | Kotlin, Jetpack Compose, TV Material 3, Hilt, Media3 `1.8.0` con AAR locali, `minSdk 24`, `compileSdk/targetSdk 36`. Nessuna riscrittura KMP né upgrade di SDK/Media3 in questa fase. |
| D-07 | Performance Engine centralizzato | Un unico motore di policy con modalità `AUTO`, `ULTRA_LITE`, `LITE`, `BALANCED`, `PERFORMANCE`, adattamento multiparametro (RAM totale/disponibile, heap, low-RAM, pressione memoria, contesto di riproduzione) e **isteresi** per evitare oscillazioni. Nessun cap video basato sulla RAM; nessun cambio di `largeHeap` senza benchmark misurato. |
| D-08 | Solo sviluppo locale sicuro | Nessun push, nessuna release, nessun segreto, nessuna modifica a checkout diversi da `KestrelTV`. `docs/` e `scripts/*` sono ignorati da `.gitignore`: i file tracciati vanno aggiunti esplicitamente (`git add -f`) o whitelisted con una modifica dedicata. |

## 2. Stato: implementato oggi vs futuro

### Implementato nella base/clone **[IMPLEMENTATO-OGGI]**
- Clone `KestrelTV` creato con `--no-hardlinks --no-checkout`, branch `kestrel/main` a `4cb3e34`, `origin` impostato all'upstream; nessun fetch/push.
- Applicazione TV 1.1.1 funzionante per struttura: Manifest leanback (feature/banner/`LEANBACK_LAUNCHER`), UI TV Compose, focus/D-pad parziale, player Media3/MPV, DataStore, rete, updater, baseline profile e suite test descritti in `AUDIT.md`.
- Documentazione di fase 0 e piano operativo.

### Decisioni future da realizzare **[FUTURO]**
- Identità (`applicationId`, scheme, inviti party, target package baseline profile).
- Isolamento updater fail-closed e relativo gate di autorizzazione.
- Branding TV completo (nome, palette, tema predefinito, asset, attribuzione, test).
- Fix test-only fixture HTTP 404 e iniezione credenziali Trakt senza skip/segreti.
- Performance Engine centralizzato, roadmap fasi 1–12, misure runtime e benchmark.
- Pulizia firma/segreti build, verifica dipendenze, notice/licenze mancanti: fase Security (12), non in questo task.

### Dettagli da confermare in review **[FUTURO]**
- Precisione delle soglie dell'Performance Engine e parametri di isteresi (da calibrare solo dopo benchmark; niente numeri inventati).
- `versionName`/`versionCode` del fork: restano `1.1.1`/`1081` finché non esiste un canale di release autorizzato; il prossimo bump andrà deciso prima della prima release (deve superare `versionCode 1086` di `dev`).
- Eventuale canale Play Store TV dedicato (il flavor `playstore` esiste ma non è oggetto di release in questa fase).
- Gestione completa delle stringhe localizzate (il branding di base aggiorna il default English; le 38 traduzioni esistenti restano da allineare).

## 3. Architettura applicativa di riferimento

- **Moduli**: `:app` (applicazione Android TV), `:baselineprofile` (macrobenchmark/profili ART), `:ffmpeg-decoder-downmix` (opzionale). Root project da rinominare in `KestrelTV` in una fase di pulizia.
- **Entry point**: `MainActivity` (`com.nuvio.tv.MainActivity`), attività alias per icona (`com.nuvio.tv.launcher.AppIcon*`), manifest con `LEANBACK_LAUNCHER`, `android.software.leanback`, `touchscreen required=false`, banner (`app/src/main/AndroidManifest.xml:24-32,83-188`).
- **Layer**: `ui` (Compose TV, schermate, tema/focus), `domain` (modelli/use case), `data` (repository, API Retrofit, DataStore, player settings), `core` (DI Hilt, player/Media3/MPV, sync, deeplink, rete, util). `full` aggiunge plugin/Cloudstream/updater; `playstore` disabilita feature e permessi.
- **Persistenza**: DataStore Preferences e SharedPreferences; nessun Room. Il player usa cache file/disk e Media3 `VodCache` opzionale.
- **Rete**: OkHttp/Retrofit; client dedicati per addon/Coil/debrid/Trakt. Cleartext/trust-all esistenti sono un debito di sicurezza (KI-09) da ridurre senza rompere gli addon locali.
- **Modalità locale**: nessun login obbligatorio; profili, libreria, progressi, addon e media locali devono funzionare senza endpoint esterni. Le funzionalità account/cloud sono opt-in e non devono introdurre chiavi o servizi Nuvio di default.

## 4. Performance Engine (specifica; nucleo Fase 2A integrato su `kestrel/integration`)

**Obiettivo**: sostituire la logica sparsa (`MemoryBudget`, `NuvioExoPlayerPerformanceHelper`, buffer settings, cache Coil/HTTP, politica startup) con un unico punto decisionale testabile, senza modificare i default finché non misurati.

- **Modalità**: `AUTO`, `ULTRA_LITE`, `LITE`, `BALANCED`, `PERFORMANCE`. `AUTO` seleziona il tier in base ai parametri; le altre forzano il profilo.
- **Budget immagine Fase 2A (decisione di integrazione)**: `legacyImageCacheBytes` (formula Coil `0.15/0.20/0.25` su budget heap o `largeMemoryClass`) resta il **limite massimo** ed è testato separatamente. Il budget effettivo `image.maxBytes` applica il moltiplicatore del **tier effettivo** sia in `AUTO` (tier hardware rilevato) sia nei profili espliciti (clampati al tier hardware), poi cappato dalla pressione memoria (`LOW`→`BALANCED`, `MODERATE`→`LITE`, `CRITICAL`→`ULTRA_LITE`); `AUTO` su hardware low-end non può risultare più permissivo di un profilo esplicito. Fattori `0.50/0.65/0.85/1.00` provvisori e non misurati. Nessuna riduzione della qualità video, nessuna modifica al player o a `largeHeap`.
- **Ingressi multiparametro**: RAM totale, RAM disponibile/pressione memoria (`onTrimMemory`/LMK), `heapMb`, `isLowRam`, numero core, API/device TV, stato di riproduzione (SD/HD/4K, codec, HDR/DV), cache/decoder attivi. Nessuna decisione basata su un solo valore (es. solo RAM o solo heap).
- **Isteresi**: cambi di tier solo dopo soglie superate per un numero minimo di campioni/isteresi temporale e con margine tra salita/discesa; evitare flip-flop durante playback o picchi temporanei. Valori esatti da definire con benchmark.
- **Vincoli**: nessun cap della memoria video basato su RAM; `largeHeap` non si cambia senza benchmark comparativo; nessuna regressione dei 4 buffer/allocator esistenti senza misura; ogni modifica deve avere test unitari della policy (tabella ingressi→modalità→soglie) e benchmark su 1 GB, 1,7 GB, 2 GB e device 4K.
- **Stato**: **[PARZIALE — Fase 2A]**. Motore puro, runtime Hilt, persistenza device-wide e cap/trim della memory cache Coil sono integrati in `kestrel/integration`; restano **[FUTURO]** calibrazione con benchmark fase 11, misure runtime/PSS/jank e gli altri consumatori. Nessun valore o soglia è misurato (**NOT TESTED**).

## 5. Specifica delle modifiche foundation (per il primo piano)

Le asserzioni e i comandi completi sono nel piano `docs/superpowers/plans/2026-12-16-kestrel-foundation.md`. Vincoli comuni: TDD, test-first dove c'è codice, nessun segreto, nessuno skip nuovo, un commit per path, nessun push.

### 5.1 Fixture HTTP 404 (test-only)
- `LocalhostZeroCopyDataSourceTest.kt:187-227` deve leggere/consumare la richiesta GET fino alla riga vuota prima di scrivere la risposta 404 e chiudere il socket (stesso schema di `:30-34` e `:90-94`). Nessuna modifica all'AAR: `ba710a269` già in `4cb3e34`.
- Riproduzione rossa deterministica: forzare il reset (`setSoLinger(true, 0)`) o eseguire in loop la suite per osservare `AssertionError` atteso `InvalidResponseCodeException` vs `HttpDataSourceException`; poi applicare il drain e verificare 10/10 esecuzioni del test e 4/4 della classe.
- Nessuno `@Ignore`/skip nuovo; il test live AFR resta skipped con motivazione esistente.

### 5.2 Credenziali Trakt iniettabili (TDD, senza skip né credenziali)
- Nuovo contratto `TraktCredentials(clientId, clientSecret, redirectUri)` in `data/repository` e fornitura Hilt da `BuildConfig`; `TraktAuthService` riceve il contratto nel costruttore e sostituisce tutti i riferimenti `BuildConfig.TRAKT_CLIENT_ID/SECRET/REDIRECT_URI` (`TraktAuthService.kt:116-122,160,215-216,278-279,313-314`).
- I test costruiscono il servizio con credenziali placeholder non segrete; nessun `Assume`, nessun `local.properties` richiesto, nessuna credenziale reale. Aggiungere test negativo: credenziali vuote → `refreshTokenIfNeeded(force=true)` falso e `traktApi.refreshToken` mai chiamato.
- Aggiornare entrambi i costruttori nei test (`TraktAuthServiceTest.kt:30-35`, `TraktPublicListSourceResolverTest.kt:306-311`) e verificare con `local.properties` assente.

### 5.3 Identità
- `app/build.gradle.kts`: `defaultConfig.applicationId = "app.kestrel.tv"`; flavor `playstore` senza applicationId `com.nuvio.app` (eredita `app.kestrel.tv`); rimuovere l'override debug `com.nuviodebug.com`/`com.nuvio.appdebug`; `debug.applicationIdSuffix = ".debug"`; `benchmark` conserva `.debug`. `namespace = "com.nuvio.tv"` invariato.
- Deep link: `app/src/main/AndroidManifest.xml:95` scheme `kestrel-tv`; `DeepLinkParser.kt:21` accetta `kestrel-tv`, rifiuta `nuvio`; `PartyModels.kt:193` e `PartyRepository.kt:704` (ramo custom) usano `kestrel-tv://party/...`. `stremio` addon invariato.
- Baseline profile: `NuvioUi.kt:62-68` target `app.kestrel.tv` e `app.kestrel.tv.debug`.
- Test: `DeepLinkParserTest` aggiornato a `kestrel-tv://` e con assert di rifiuto per `nuvio://`; comandi di verifica su BuildConfig generati e manifest.

### 5.4 Isolamento updater fail-closed
- Policy pura `UpdateChannelPolicy.isAuthorized(owner, repo, channelAuthorized)` vera solo per `ErsiZyka`/`KestrelTV` con canale esplicitamente autorizzato; `UpdateChannelAuthorization` fornito via Hilt dai `BuildConfig`.
- `app/build.gradle.kts`: `GITHUB_OWNER`/`GITHUB_REPO` da `KESTREL_UPDATE_OWNER`/`KESTREL_UPDATE_REPO` (default `ErsiZyka`/`KestrelTV`), `UPDATE_CHANNEL_AUTHORIZED` da `KESTREL_UPDATE_CHANNEL_AUTHORIZED` con default **false** (fail-closed). Nessun valore in chiaro.
- `UpdateRepository.getLatestUpdate`, `UpdateViewModel` (init/check/sync job) e `UpdateJobService` (periodic/check/install) devono fermarsi prima di qualunque chiamata API, download, scheduling o install se non autorizzati; eccezione dedicata `NoAuthorizedUpdateChannelException`. Test unitari: policy (incluso `NuvioMedia/NuvioTV` rifiutato) e repository che non invoca `GitHubReleaseApi` quando non autorizzato.
- Permessi/feature di update restano solo nel flavor `full`; `playstore` continua a disabilitarli. Nessun bump di versione in questa fase.

### 5.5 Branding TV
- `scripts/branding/generate_tv_brand_assets.py` adattato da KestrelMobile (`scripts/branding/generate_brand_assets.py`): glifo/wordmark, varianti esistenti, palette D-05; font bundled con licenza OFL in `scripts/branding/fonts/` (niente font di sistema Windows); output su icone/banner/splash/wordmark esistenti e `assets/brand/`. Whitelist in `.gitignore` per `scripts/branding/`.
- `strings.xml`: `app_name=Kestrel TV`, sottotitolo licenze Kestrel TV, riga Kestrel TV + riga upstream Nuvio TV; `LicensesAttributionsScreen.kt` con URL `ErsiZyka/KestrelTV` e `NuvioMedia/NuvioTV`; `colors.xml` `splash_background=#0B0C0E`; `ThemeColors.kt` Crimson allineato (coral/charcoal/focus), default tema `AppTheme.CRIMSON` aggiornato nei fallback e test `ThemeAccessTest` aggiornato.
- Test: Python stdlib per dimensioni PNG (banner 320×180, icone 48/72/96/144/192, tv_banner 1280×720 e 1920×1080, logo 1080×1080), nome/attribuzioni/colore in XML; test JVM palette `KestrelPaletteTest`; comandi script + unittest + Gradle.
- Da mantenere: nessuna chiave mobile, nessun URL backend Nuvio; attribuzione GPL e upstream obbligatoria.

## 6. Gate di verifica e review

1. **Red→Green**: ogni task con codice parte da test/asserzione fallita e termina con comando verde documentato.
2. **Suite**: `./gradlew :app:testFullDebugUnitTest --rerun-tasks --console=plain` atteso 2.546 test, 0 fallimenti, 1 skipped (AFR live `@Ignore` esistente). Python `unittest discover -s scripts/tests -v` verde. Eventuali nuovi test inclusi nei totali attesi.
3. **Review gate**: revisione indipendente dopo i task 1–5 su diff, assenza segreti/skip, nessuna modifica a namespace/JNI, fail-closed updater dimostrato dai test, asset/licenze coerenti; solo dopo si considera chiusa la foundation.
4. **Divieti**: nessun push, nessuna build release reale, nessun `local.properties` con segreti, nessuna modifica a `KestrelTV-baseline` o `NuvioTV`, nessun fetch implicito da upstream.
5. **NOT TESTED**: installazione su TV/emulatore, playback/DRM, D-pad reale, memoria/PSS/LMK, cold start, jank, batteria, rete esterna, allineamento 16 KB ELF.
