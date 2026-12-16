# Aggiornamenti in-app KestrelTV — stato fail-closed e prerequisiti

- **Stato attuale**: l'updater è **OFF fail-closed in tutte le build attuali**. Non esiste una firma di produzione
  configurata né un feed autorizzato; nessuna build può interrogare GitHub, scaricare un APK o installarlo.
- **Ambito**: isolamento al solo fork `ErsiZyka/KestrelTV`; `playstore` resta privo di updater (`FEATURE_IN_APP_UPDATES_ENABLED=false`,
  stub di `UpdateViewModel`/`UpdateBannerHost`), `minSdk 24`, namespace `com.nuvio.tv` e resto dell'app invariati.
- **Nessun segreto**: in questo documento e nel repo non sono riportate chiavi o password di firma; i digest usati nei
  test sono valori sintetici.

## Gate implementati oggi

La decisione è strutturale e non si esaurisce in un flag: anche impostando `KESTREL_UPDATE_CHANNEL_AUTHORIZED=true` in
locale, l'autorizzazione resta falsa se manca una configurazione di firma valida o se la build non è idonea.

- **Build config** (`app/build.gradle.kts`, `AppFeaturePolicy` full):
  - `GITHUB_OWNER = "ErsiZyka"`, `GITHUB_REPO = "KestrelTV"` di default; `UPDATE_CHANNEL_AUTHORIZED = false`;
    `UPDATE_SIGNER_SHA256 = ""` di default.
  - `KESTREL_UPDATE_CHANNEL_AUTHORIZED=true` viene ignorato se `KESTREL_UPDATE_SIGNER_SHA256` non è un SHA-256 di 64
    cifre esadecimali minuscole oppure se `CI_USE_DEBUG_SIGNING=true`.
  - `FEATURE_IN_APP_UPDATES_ENABLED=false` in `full` e `AppFeaturePolicy.inAppUpdatesEnabled=false`; debug/benchmark
    hanno `IS_DEBUG_BUILD=true`.
- **Policy unica** (`UpdateChannelPolicy` e `UpdateChannelAuthorization` in `full`): autorizza solo se
  owner/repo sono esattamente `ErsiZyka`/`KestrelTV`, il canale è abilitato, la feature è abilitata, la build non è
  debug e il digest del firmatario è formalmente valido. Default fail-closed (`signerSha256=""`, `isDebugBuild=true`,
  `featureEnabled=false`).
- **Repository** (`UpdateRepository`): `getLatestUpdate` restituisce `NoAuthorizedUpdateChannelException` prima di
  qualsiasi chiamata a `GitHubReleaseApi`; usa owner/repo dell'autorizzazione, non costanti upstream.
- **Avvio e azioni manuali** (`UpdateViewModel`): `init` non autorizzato cancella tutti i job, svuota la cache APK e
  lascia lo stato inerte (`updatesEnabled=false`); `checkForUpdates`, `downloadUpdate`,
  `installUpdateOrRequestPermission`, `setUpdateChannel`, `setUpdateBannerEnabled`, `setAutoInstallEnabled`,
  `setAutoInstallNoticeEnabled`, `openUnknownSourcesSettings` e `syncBackgroundJobs` non avviano nulla.
- **Job** (`UpdateJobService`): gate su `onStartJob`, `checkAndDownload`, `installDownloaded` e su
  `schedulePeriodicCheck`/`scheduleCheckNow`/`scheduleIdleInstall`; in caso non autorizzato cancella tutti i job
  (`JOB_ID_CHECK`, `JOB_ID_INSTALL`, `JOB_ID_CHECK_NOW`) e non pianifica. `NoAuthorizedUpdateChannelException` non
  produce retry.
- **Download, cache e installazione** (`ApkDownloader`, `UpdateDownloadStore`, `ApkInstaller`,
  `UpdateInstallResultReceiver`): nessuna chiamata di rete, nessun riuso di APK in cache, nessuna installazione
  (sessione o installer di sistema) e nessun retry del receiver se il canale non è autorizzato.
- **UI** (`UpdateBannerHost` full, `UpdateChannelSettings`): l'host esce senza banner/dialoghi e non richiama
  l'installazione al `ON_RESUME` se `updatesEnabled=false`; le impostazioni sono nascoste da
  `AppFeaturePolicy.inAppUpdatesEnabled=false`.
- **Manifest e permessi**: in `full` `UpdateJobService` e `UpdateInstallResultReceiver` sono dichiarati
  `android:enabled="false"` e `UPDATE_PACKAGES_WITHOUT_USER_ACTION` non è richiesto; `REQUEST_INSTALL_PACKAGES` è
  rimosso dal manifest principale; `file_paths.xml` non espone più `files/updates/` via `FileProvider` (restano i
  percorsi cache usati dai sottotitoli).

## Prerequisiti prima di abilitare

Tutti i punti seguenti sono **obbligatori** e devono essere implementati e coperti da test prima di riattivare
l'updater. Non basta impostare `KESTREL_UPDATE_CHANNEL_AUTHORIZED=true` né modificare un flag: l'attuale gate deve
restare fail-closed finché questi requisiti non sono soddisfatti.

1. **Origine e rete**
   - Client HTTP dedicato all'updater, solo HTTPS, senza la cache disco condivisa di `OkHttpClient`.
   - Allowlist rigorosa degli host GitHub per API/download (es. `api.github.com`, `github.com`,
     `objects.githubusercontent.com`) e validazione manuale di ogni redirect con la stessa allowlist.
   - Limiti su dimensione corpo/`Content-Length`, timeout e rifiuto di schemi/host non ammessi; nessuna fiducia
     all'URL fornito dall'asset senza verifica di provenienza.
2. **Firma e build di produzione**
   - Chiavi solo da CI/ambiente: rimuovere i fallback in chiaro di alias/password, il keystore di default relativo e la
     firma debug con signing release; non riusare chiavi upstream.
   - `CI_USE_DEBUG_SIGNING` non deve mai essere attivo per una release con updater; `IS_DEBUG_BUILD=false`,
     `versionCode` incrementato e `versionName`/tag allineati.
   - Configurare `KESTREL_UPDATE_SIGNER_SHA256` con il digest SHA-256 (64 hex minuscoli) del certificato di produzione
     della firma prevista, senza commettere il keystore né segreti.
3. **Verifica dell'APK candidato prima di pubblicarlo o installarlo**
   - `packageName == context.packageName` (`app.kestrel.tv`), firmatario SHA-256 uguale al digest configurato
     (rifiutare firmatari multipli o diversi), `versionCode` strettamente maggiore di quello installato,
     `versionName` coerente con il tag remoto, APK non debuggable.
   - Verifica del file regolare e canonico dentro `filesDir/updates` (nessun symlink/escape), integrità
     hash/dimensione, compatibilità ABI/librerie native senza fallback all'ultimo APK generico.
   - Eseguire la verifica dopo il download e prima di salvare il path e di ogni `install`/`UpdateDexMetadata.extract`
     (inclusi receiver e installer di sistema), ripetendola a ogni riuso.
4. **Cache atomica e circoscritta**
   - Download su file temporaneo `.part` nella stessa directory, limite di dimensione, verifica
     dimensione/hash/metadata, `fsync` e rename atomico; cancellare il temporaneo su errore.
   - Persistire solo metadati verificati; canonicalizzare il path letto da DataStore e rifiutarlo se fuori
     `filesDir/updates`; `clear()` deve rimuovere temporanei, APK e preferenze e va invocato su autorizzazione negata,
     installazione e obsolescenza. Nessuna riutilizzazione della cache tra tag diversi o da `http_cache`.
5. **Riattivazione esplicita controllata**
   - Aggiornare i test negativi esistenti e aggiungere copertura positiva per policy, origine/redirect, verifica APK,
     cache atomica, job e receiver.
   - Solo dopo i punti 1–4: abilitare `FEATURE_IN_APP_UPDATES_ENABLED`/`AppFeaturePolicy.inAppUpdatesEnabled`,
     riabilitare i componenti in `app/src/full/AndroidManifest.xml`, reintrodurre in `full` i permessi necessari
     (`UPDATE_PACKAGES_WITHOUT_USER_ACTION`, `REQUEST_INSTALL_PACKAGES`) e l'eventuale path `updates` del
     `FileProvider`. `playstore` deve restare senza updater.

## Verifica attuale

- `:app:testFullDebugUnitTest --tests 'com.nuvio.tv.updater.*'` verifica policy, repository isolato, scheduling job,
  receiver, downloader, download store e ViewModel senza accesso a rete o servizi reali.
- BuildConfig atteso: `GITHUB_OWNER="ErsiZyka"`, `GITHUB_REPO="KestrelTV"`, `UPDATE_CHANNEL_AUTHORIZED=false`,
  `UPDATE_SIGNER_SHA256=""`, `FEATURE_IN_APP_UPDATES_ENABLED=false`.
