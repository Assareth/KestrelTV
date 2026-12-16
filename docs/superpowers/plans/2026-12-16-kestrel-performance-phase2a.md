# Kestrel Performance Engine — Phase 2A Implementation Plan

> **For agentic workers:** implement task-by-task with TDD (`- [ ]`), no new `@Ignore`, no push.

**Goal:** introdurre in Fase 2A il motore di policy puro (`AUTO`, `ULTRA_LITE`, `LITE`, `BALANCED`, `PERFORMANCE`), l'override persistente device-wide, la gestione a isteresi della pressione memoria e la prima integrazione reale sul budget/trim della memory cache Coil, senza ricreare il loader e senza superare i limiti esistenti.

**Architecture:** package puro `com.nuvio.tv.core.performance` senza dipendenze Android/Coil, con `PerformanceEngine` deterministico (clock monotono iniettato). `PerformanceRuntime` è un singleton Hilt applicativo economico: legge fatti di dispositivo, preferenza sincrona, registra `ComponentCallbacks2` e un solo job di deadline quando serve; espone `StateFlow` per profilo richiesto, policy effettiva e segnali avanzati, con setter per gli stessi. `CoilImageMemoryCacheApplier` applica solo `MemoryCache.setMaxSize(...)` (che in Coil 3.3.0 riduce e trima la LRU) e non ricrea il loader né tocca impostazioni/eviction esistenti.

**Tech Stack:** Kotlin, Hilt, Coil 3.3.0, JUnit4/MockK, coroutine test già presenti; nessuna dipendenza nuova, nessuna modifica a `local.properties`.

**Spec:** `docs/ARCHITECTURE.md` (D-07), proposta Fase 2A.

## Global Constraints

- Non toccare player, buffer, `largeHeap`, qualità video, trailer/effetti, `MemoryBudget` o stringhe/branding.
- `legacyImageCacheBytes` riproduce i limiti Coil esistenti (percentuali `0.15/0.20/0.25` su budget heap o `largeMemoryClass`) e resta il tetto massimo; il budget effettivo applica il moltiplicatore del tier effettivo sia in `AUTO` sia nei profili espliciti, con clamp hardware e cap pressione; nessun profilo o trim può aumentare il ceiling legacy.
- Segnali: RAM totale/disponibile, heap, `memoryClass`, `isLowRam`, core, API, ABI, display; valori ignoti → fallback conservativi; nessuna decisione da un solo segnale (RAM da sola non basta).
- Override persistente device-wide in `SharedPreferences` sincrona; profilo richiesto ed effettivo separati.
- Pressione memoria via `ComponentCallbacks2.onTrimMemory`/`onLowMemory` con isteresi a clock monotono; `UI_HIDDEN` non è pressione; recupero con un solo deadline job, nessun polling a regime.
- UI D-pad, effetti/trailer, thermal/network/frame/decoder: solo API (`StateFlow` + setter), nessun effetto dichiarato in Fase 2A.
- Nessun benchmark a startup, nessun GC forzato, nessuna modifica a `strings.xml`/test branding.
- Suite di verifica: `./gradlew :app:testFullDebugUnitTest --rerun-tasks --console=plain` senza `local.properties`; `git diff --check`; commit dedicati; nessun push/AVD.

---

## File Structure

- `app/src/main/java/com/nuvio/tv/core/performance/PerformanceProfile.kt`
- `app/src/main/java/com/nuvio/tv/core/performance/PerformanceSignals.kt`
- `app/src/main/java/com/nuvio/tv/core/performance/PerformanceAdvancedSignals.kt`
- `app/src/main/java/com/nuvio/tv/core/performance/PerformancePolicy.kt`
- `app/src/main/java/com/nuvio/tv/core/performance/PerformancePolicyTable.kt`
- `app/src/main/java/com/nuvio/tv/core/performance/PerformanceEngine.kt`
- `app/src/main/java/com/nuvio/tv/core/performance/PerformanceSignalSource.kt`
- `app/src/main/java/com/nuvio/tv/core/performance/AndroidPerformanceSignalSource.kt`
- `app/src/main/java/com/nuvio/tv/core/performance/CoilImageMemoryCacheApplier.kt`
- `app/src/main/java/com/nuvio/tv/core/performance/PerformanceRuntime.kt`
- `app/src/main/java/com/nuvio/tv/data/local/PerformanceProfilePreferences.kt`
- `app/src/main/java/com/nuvio/tv/core/di/PerformanceModule.kt`
- `app/src/main/java/com/nuvio/tv/NuvioApplication.kt` (avvio runtime, memory cache Coil)
- Test in `app/src/test/java/com/nuvio/tv/core/performance/` e `data/local/PerformanceProfilePreferencesTest.kt`.

---

### Task 1: Piano (documentazione)

- [ ] Creare questo piano in `docs/superpowers/plans/` (ignorato da `.gitignore`: `git add -f`).
- [ ] Commit dedicato: `docs(performance): add phase 2A implementation plan`.

### Task 2: Motore puro e policy table (TDD)

**Files:** `PerformanceProfile.kt`, `PerformanceSignals.kt`, `PerformanceAdvancedSignals.kt`, `PerformancePolicy.kt`, `PerformancePolicyTable.kt`, `PerformanceEngine.kt`, test `PerformancePolicyCompatibilityTest.kt`, `PerformanceTierTest.kt`, `PerformanceHysteresisTest.kt`, `PerformanceSignalMappingTest.kt`.

- [ ] Scrivere prima i test rossi: `legacyImageCacheBytes` = ceiling Coil legacy esatto per 1 GB/512 heap, 1 GB/256, 2 GB/512, 4 GB/1024, RAM sconosciuta; budget effettivo = ceiling legacy × fattore del tier effettivo (`ULTRA_LITE=0.50`, `LITE=0.65`, `BALANCED=0.85`, `PERFORMANCE=1.00`) sia `AUTO` sia esplicito, con clamp al `deviceTier`, cap pressione e mai aumento.
- [ ] Test tier multi-segnale: RAM alta da sola non basta per `PERFORMANCE`; RAM bassa da sola non forza `ULTRA_LITE`; `isLowRam` capea a `LITE`; core/API/ABI/display/heap/`memoryClass` mancanti sono conservativi; `isLowRam = null`/fatti vuoti → `ULTRA_LITE`.
- [ ] Test isteresi con clock virtuale: `CRITICAL` immediato; pressione non critica confermata dopo `downshiftConfirmMs`; osservazione contraria azzera il candidato; recupero dopo `recoveryHoldMs` senza osservazioni intermedie; nuovo evento di pressione estende il hold; nessun deadline quando stabile.
- [ ] Test mapping livelli: `UI_HIDDEN` → `NONE` (ignorato), `RUNNING_CRITICAL`/`COMPLETE`/`onLowMemory` → `CRITICAL`, `RUNNING_LOW` → `MODERATE`, `RUNNING_MODERATE` → `LOW`, valori ignoti conservativi; RAM disponibile derivata (5%/10%/15%) e `lowMemory`.
- [ ] Test invarianti policy: `effects`/`trailer` restano `Unchanged`; nessun campo qualità video/bitrate/height/width/codec/largeHeap; `maxBytes <= legacyCeilingBytes`.
- [ ] Implementare il motore puro e verificare verde con `./gradlew :app:testFullDebugUnitTest --tests 'com.nuvio.tv.core.performance.*' --rerun-tasks --console=plain`.
- [ ] Commit dedicato: `feat(performance): add pure performance policy engine`.

### Task 3: Persistenza device-wide (TDD)

**Files:** `data/local/PerformanceProfilePreferences.kt`, test `data/local/PerformanceProfilePreferencesTest.kt`.

- [ ] Test rossi: default `AUTO`; round-trip ogni profilo; valore null/invalido/corrotto → `AUTO`; `write` usa `commit()` sincrono sul file `performance_profile`; `read(context)` sincrona.
- [ ] Implementare SharedPreferences device-local (nessun profilo utente, nessun segreto).
- [ ] Commit dedicato: `feat(performance): persist device-wide performance profile`.

### Task 4: Runtime Hilt, segnali Android e API per slice successive (TDD)

**Files:** `PerformanceSignalSource.kt`, `AndroidPerformanceSignalSource.kt`, `PerformanceRuntime.kt`, `core/di/PerformanceModule.kt`, test `PerformanceRuntimeTest.kt`.

- [ ] Test rossi con fake `PerformanceSignalSource`, clock e scheduler virtuali: `start` idempotente; nessun job schedulato a regime; un solo job per deadline; `UI_HIDDEN` non cambia policy; `CRITICAL` applica subito; pressione non critica confermata al deadline; recupero al deadline; cancellazione job su nuovo evento/override; `selectProfile` persiste e separa `selectedProfile` da `effectivePolicy`; `close` cancella job e callback; setter `thermal/network/frame/decoder` aggiornano solo `advancedSignals` senza alterare budget/tier (nessun vantaggio inventato); `effects`/`trailer` restano invariati.
- [ ] Implementare runtime singleton economico: `ComponentCallbacks2` registrato una volta, nessuna Activity trattenuta, nessuna coroutine/polling, un solo deadline job.
- [ ] Implementare `AndroidPerformanceSignalSource` con RAM totale/disponibile (fallback `/proc/meminfo`), heap, `largeMemoryClass`/`memoryClass`, lowRam, core, API, ABI, display; mapping trim via puro `MemoryPressureMapper`; `UI_HIDDEN` non notificato come pressione.
- [ ] Verificare test runtime verdi.
- [ ] Commit dedicato: `feat(performance): add runtime signals and profile flow API`.

### Task 5: Integrazione reale Coil memory cache/trim (TDD)

**Files:** `PerformanceSignalSource.kt` (`PerformanceImageCacheApplier`), `CoilImageMemoryCacheApplier.kt`, `NuvioApplication.kt`, test `CoilImageMemoryCacheApplierTest.kt`.

- [ ] Test rossi: applier con `MemoryCache` Coil reale (o fake registrante) applica `setMaxSize` con target clampato a `[0, legacyCeilingBytes]`; non chiama mai `clear`/`remove`; cache reale trimma le entry LRU eccedenti; target mai sopra legacy; `attach` applica l'ultimo budget pendente; applicazione ripetuta non ridonda.
- [ ] In `NuvioApplication.newImageLoader` costruire la memory cache con `effectivePolicy.value.image.maxBytes`, allegarla all'applier e lasciare invariati tutti gli altri parametri (RGB565, hardware off, crossfade, disco 200 MB, dispatcher, interceptor, decoder).
- [ ] Avviare il runtime in `onCreate` dopo `super.onCreate()`; `MemoryBudget.init(this)` resta prima di `super`.
- [ ] Verificare test applier/runtime verdi.
- [ ] Commit dedicato: `feat(image): cap and trim Coil memory cache from performance policy`.

### Task 6: Verifica finale ed evidenze

- [ ] `./gradlew :app:testFullDebugUnitTest --rerun-tasks --console=plain` con `local.properties` assente; registrare totale test, failures, skipped e SHA.
- [ ] `git diff --check`; `git status --short`; elencare commit prodotti.
- [ ] Nessuna modifica a stringhe/branding/player/buffer/`largeHeap`; nessun push/AVD.

---

## Limiti dichiarati (Fase 2A)

- Decisione di integrazione (post-review Fase 2A): la specifica missione/`docs/ARCHITECTURE.md` prevale sulla provvisoria compatibilità numerica `AUTO` = ceiling legacy. `legacyImageCacheBytes` resta il limite massimo e la sua formula è testata separatamente; il budget effettivo scala col tier effettivo per `AUTO` e profili espliciti (clamp hardware + pressione). Fattori e soglie restano provvisori: hit rate cache, qualità percepita, PSS/jank e benefici non sono misurati (**NOT TESTED**). Nessuna modifica a qualità video, player o `largeHeap`; UI su branch separato.
- Nessuna misura runtime/PSS/jank/benchmark: nessun beneficio quantitativo dichiarato; i fattori dei profili (incluso `AUTO`) sono tetti conservativi provisional.
- `PerformanceTuning`/soglie e fattori sono centralizzati in `PerformancePolicyTable`/`PerformanceTuning`, da calibrare solo con benchmark in fase 11.
- Thermal/network/frame/decoder, effetti/trailer e UI D-pad restano fuori dal comportamento di questa slice; sono esposte solo le API.
- `DiskCache` Coil non è modificabile a runtime e resta invariato (nessun `AppRestarter`).
