# Roadmap incrementale KestrelTV — Fasi 0–12

- **Base**: `NuvioMedia/NuvioTV` `1.1.1`, commit `4cb3e3492a1e17a911702e74926bedecd593edea`; branch `kestrel/main`.
- **Principio**: ogni fase produce un incremento verificabile con test/benchmark e gate di review; nessuna fase adotta automaticamente `dev`/beta upstream. Ogni modifica di comportamento arriva solo dopo evidenza e misura.
- **Stato**: Fase 0 = clone + documentazione completati; modifiche foundation pianificate in `docs/superpowers/plans/2026-12-16-kestrel-foundation.md`. Fasi 1–12 = **[FUTURO]**, non implementate.
- **Misure runtime**: **NOT TESTED** in questa fase; le soglie delle fasi 3/6/11 saranno decise solo dopo misure reali.

Legenda stato: **[FATTO]** solo quanto realmente eseguito in Fase 0; **[PIANIFICATO]** task pronto nel piano foundation; **[FUTURO]** da progettare/implementare in fase; **[GATE]** condizione di accettazione.

---

## Fase 0 — Foundation, baseline e specifica

**Obiettivo**: congelare base stabile, clone di sviluppo, evidenze, decisioni e piano operativo.

- **[FATTO]** Clone `KestrelTV` `--no-hardlinks --no-checkout` da checkout locale `NuvioTV`, branch `kestrel/main` a `4cb3e34`, `origin` puntato a `https://github.com/NuvioMedia/NuvioTV.git` (solo URL; nessun fetch/push).
- **[FATTO]** Documentazione `docs/AUDIT.md`, `ARCHITECTURE.md`, `ROADMAP.md`, `UPSTREAM.md`, `BASELINE.md`, `KNOWN_ISSUES.md` e piano foundation.
- **[PIANIFICATO]** Fix TDD fixture HTTP 404 e credenziali Trakt; identità; isolamento updater; branding TV.
- **[GATE]** `git status --porcelain` vuoto dopo i commit per path; `git diff --check` pulito; nessun segreto; test foundation verdi secondo `ARCHITECTURE.md`.
- **Decisioni future**: `versionName`/`versionCode` di release, eventuale Play Store TV, soglie Performance Engine, traduzioni.

## Fase 1 — Ecosistema e servizi

**Obiettivo**: ecosistema addon/media server/debrid/tracking usabile in modalità locale, senza servizi privati upstream o chiavi mobile.

- **[FUTURO]** Verificare e documentare ogni integrazione (addon Stremio, Plex/Jellyfin/Emby/Silo, Trakt/Simkl/MDBList, debrid, Usenet/P2P) con stato opt-in, endpoint configurabili dall'utente e nessun default su backend Nuvio.
- **[FUTURO]** Preservare la modalità locale senza account: profili, libreria, progressi, file locali e addon funzionanti offline; nessuna chiave/segreti nel repo.
- **[FUTURO]** Rimuovere link/legali/URL Nuvio hardcoded non necessari; se il fork offre servizi hosted, dotarsi di propri termini/privacy (fase 12).
- **[GATE]** Test di avvio e uso locale senza `local.properties`; nessuna richiesta di rete a servizi upstream non configurati; revisione privacy.

## Fase 2 — Profili

**Obiettivo**: profili TV multipli, selezione/PIN, isolamento dati per profilo.

- **[FUTURO]** Verificare profili locali (max 6), PIN/hash, selezione e isolamento addon/libreria/watch progress; rimuovere dipendenze account per l'uso locale.
- **[FUTURO]** Test unitari su selezione profilo, PIN e migrazione/isolamento; misurare l'impatto della selezione profilo sul tempo di avvio.
- **[GATE]** Nessuna perdita dati passando tra profili; test locali verdi; nessuna chiamata obbligatoria a backend.

## Fase 3 — Memoria e Performance Engine

**Obiettivo**: centralizzare la policy prestazionale con modalità e isteresi, senza cap video RAM né cambi `largeHeap` non misurati.

- **[FUTURO]** Introdurre `PerformanceEngine` con modalità `AUTO/ULTRA_LITE/LITE/BALANCED/PERFORMANCE`, input multiparametro e isteresi; consolidare `MemoryBudget`/helper esistenti senza duplicare.
- **[FUTURO]** Baseline misurata su 1 GB, 1,7 GB, 2 GB e 4K prima di cambiare default di buffer, decoder o `largeHeap`.
- **[FUTURO]** Test unitari della matrice decisionale e dei cambi tier con isteresi.
- **[GATE]** Benchmark comparativo (memoria/PSS/LMK/ANR/frame) e review; nessun cap video RAM; nessun cambio `largeHeap` senza dati; **misure runtime NOT TESTED finché non eseguite**.

## Fase 4 — UI D-pad e accessibilità TV

**Obiettivo**: navigazione 10-foot completa e stabile con telecomando/gamepad.

- **[FUTURO]** Audit e test delle utility `DpadThrottleModifier`/`DpadFastScrollModifier`; copertura gamepad (`KEYCODE_BUTTON_A`), focus restoration tra righe dinamiche, dialoghi/overlay, overscan/safe area, hit target.
- **[FUTURO]** Estendere test Compose/androidTest e aggiungere percorsi D-pad automatizzati sulle schermate critiche.
- **[FUTURO]** Verificare accessibilità (semantica, contrasto palette Kestrel) e schermate 10-foot.
- **[GATE]** Test D-pad/focus su emulatore/device TV; nessuna regressione di focus; report accessibilità.

## Fase 5 — Immagini e cache

**Obiettivo**: ridurre decodifiche a piena risoluzione e consumo memoria/storage.

- **[FUTURO]** Fix `GridContentCard` con `.size(...)` per logo/poster (KI-08, issue #4817); uniformare tutti gli `ImageRequest`.
- **[FUTURO]** Misurare cache Coil/OkHttp/addon e dimensione disco su TV 1–2 GB; definire tetti coerenti con `PerformanceEngine` (D-07) e strategie di eviction.
- **[FUTURO]** Test unitari/strumentati su sizing e cache; valutare `allowHardware` solo con evidenza.
- **[GATE]** Nessuna decodifica full-res non intenzionale; metriche memoria/storage misurate; nessuna regressione visiva.

## Fase 6 — Player

**Obiettivo**: playback stabile, codec/decoder efficienti, lifecycle corretto, senza adottare `dev` alla cieca.

- **[FUTURO]** Mantenere Media3 1.8.0/AAR locali e `minSdk 24`; evitare la riflessione Media3 di `dev` o sostituirla prima di qualunque backport; valutare backport selettivi (Trakt 5 min, fix frame-rate) solo con test e misura.
- **[FUTURO]** Lifecycle: pausa/ripresa su dialoghi e background, rilascio decoder opzionale, PiP/foreground, Audio Sync/AutoSync, libass, downmix, DRM ClearKey, P2P/Usenet solo se configurati.
- **[FUTURO]** Test di riproduzione matrice device (SD/HD/4K, HDR/DV, ABI, codec audio) e ANR/LMK.
- **[GATE]** Matrice playback verde su device reali 1–4 GB; nessun ANR/kill; regressioni misurate; **NOT TESTED** finché non eseguita.

## Fase 7 — Rete, sync e privacy

**Obiettivo**: ridurre polling, hardening rete/server locali, rispetto modalità locale.

- **[FUTURO]** Trakt: passare a intervallo 5 min con refresh condizionale (ispirato a `TraktRefreshPolicy.kt:5-6` di `dev`, senza adottare `dev`) o backport verificato; test su carico/quota.
- **[FUTURO]** Server locali NanoHTTPD: token per sessione e bind loopback/controllo LAN; policy cleartext/trust-all documentata e ristretta dove compatibile con addon self-hosted.
- **[FUTURO]** Timeout/retry/circuit breaker, cache rete entro budget, test offline e assenza di chiamate a servizi non configurati.
- **[GATE]** Test di sicurezza/rete e scansione traffico; nessuna esposizione LAN senza consenso; quota Trakt misurata.

## Fase 8 — Avvio e profilazione

**Obiettivo**: eliminare blocchi sul main thread e rigenerare i profili ART.

- **[FUTURO]** Rimuovere `runBlocking` da `SentryInitializer`/`SupabaseModule` in `Application.onCreate` (spostare in background/lazy), ridurre il fan-in DataStore di `MainActivity`/`HomeViewModel` con dati misurati.
- **[FUTURO]** Rigenerare `baseline-prof.txt`/`startup-prof.txt` con `baselineprofile` dopo il rebranding/identità e verificare i profili in CI.
- **[FUTURO]** Misurare cold start e jank su device 1–2 GB e 4 GB.
- **[GATE]** Cold start/jank misurati e migliorati o invariati; nessun blocco main-thread noto; profili aggiornati.

## Fase 9 — APK, packaging e release interna

**Obiettivo**: pacchetto KestrelTV riproducibile, firmato in modo sicuro, aggiornabile solo dal canale autorizzato.

- **[FUTURO]** Pulizia signing: rimuovere fallback in chiaro (`app/build.gradle.kts:119-126`), debug non firmato con chiave release, segreti solo da env/CI/local.properties ignorato; CI Kestrel dedicata (non workflow Nuvio).
- **[FUTURO]** Verificare ABI split/universal, allineamento 16 KB di tutti i `.so`, `pickFirsts`, useLegacyPackaging, checksum wrapper/dipendenze e `versionCode` fork > 1086.
- **[FUTURO]** Canale updater `ErsiZyka/KestrelTV` fail-closed; release solo su decisione esplicita, mai push/publish automatico in fase di sviluppo.
- **[GATE]** APK verificate con `apksigner`, hash registrati, build senza segreti nel repo, updater testato; nessuna pubblicazione senza approvazione.

## Fase 10 — QA e CI

**Obiettivo**: suite verde e riproducibile su CI, copertura D-pad/unità/integrazione.

- **[FUTURO]** Eseguire tutta la suite unitaria (non solo `updater.*`), lint, test Python, androidTest/Compose; matrice Linux/JDK 17 e Windows/JDK 21; fixture HTTP 404 deterministica e Trakt senza credenziali/skip.
- **[FUTURO]** Archiviare XML/risultati e soglie di test; nessun `@Ignore` nuovo senza motivazione.
- **[GATE]** CI verde con 0 fallimenti (1 skip AFR documentato); report QA allegato; nessun bypass.

## Fase 11 — Benchmark e misure runtime

**Obiettivo**: sostituire le ipotesi con numeri misurati prima di ottimizzare.

- **[FUTURO]** Macrobenchmark startup/jank/frame (`baselineprofile`), PSS/Java heap/native, LMK/ANR, batteria/energia, rete; device/emulatore TV API 24+ e 1–4 GB.
- **[FUTURO]** Registrare metodologia, build, device, hash e risultati; confrontare baseline/after e `PerformanceEngine` solo su dati.
- **[GATE]** Report benchmark ripetibile; decisioni su buffer/decoder/`largeHeap` basate sulle misure; nessun claim non misurato. In Fase 0: **NOT TESTED**.

## Fase 12 — Security, licenze e compliance

**Obiettivo**: chiudere debiti P0/P1 di sicurezza, segreti, licenze e privacy.

- **[FUTURO]** Rimuovere credenziali di fallback dal build, ruotare eventuali chiavi, usare Keystore/EncryptedSharedPreferences per token/credenziali locali, ridurre cleartext/trust-all, token server locali.
- **[FUTURO]** Inventario AAR/native/font: notice, testi licenza, offerta sorgente GPL/LGPL/Apache/OFL, checksum/provenance, dipendenze verificate.
- **[FUTURO]** Se il fork offre account/servizi: privacy policy e termini propri; altrimenti documentare chiaramente modalità locale e nessun servizio upstream di default.
- **[GATE]** Revisione sicurezza e licenze firmata; nessun segreto nel repo; nessun P0/P1 aperto senza mitigazione accettata.
