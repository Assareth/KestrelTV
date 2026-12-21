# Aggiornamenti in-app KestrelTV (`Assareth/KestrelTV`)

## Architettura
- **Fonte unica autorizzata**: `https://api.github.com/repos/Assareth/KestrelTV/releases/latest`. Qualsiasi altro repository (incluso `NuvioMedia/NuvioTV`) viene rifiutato da `UpdateChannelPolicy` e `UpdaterNetworkPolicy`.
- **Flavor**: attivo solo in `full` (`FEATURE_IN_APP_UPDATES_ENABLED=true`, `AppFeaturePolicy.inAppUpdatesEnabled=true`). `playstore` mantiene gli stub inerti (`false`).
- **Zero polling / zero servizi residenti**: il vecchio `UpdateJobService` è stato rimosso completamente (compresa la dichiarazione nel manifest); all'avvio vengono solo cancellati eventuali job legacy (`10020..10022`). Il controllo automatico avviene solo all'avvio in modo asincrono, con **cache di 12 ore** (`UpdatePreferences.lastCheckAtMs`). Nelle Impostazioni (`Aggiornamenti`) è presente il controllo manuale.
- **Asset selezionato**: `AbiSelector` dà priorità assoluta a `KestrelTV.apk`, poi al match esatto con le ABI del dispositivo, poi APK universal. Le release incomplete o senza APK compatibile vengono ignorate.
- **Confronto versioni**: `VersionUtils.isRemoteNewer(...)` confronta sia `versionCode` (estratto dai release notes se presente) sia `versionName`, ignorando prerelease, draft e downgrade.

## Sicurezza e verifica
1. **Rete isolata** (`UpdaterNetworkPolicy`): client OkHttp dedicato senza cache disco condivisa, solo HTTPS, allowlist stretta (`api.github.com`, `github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`) e validazione manuale di ogni redirect.
2. **Download atomico** (`ApkDownloader`): controllo spazio libero (`StatFs`, margine 25 MB), scrittura su `.part`, supporto annullamento pulito, verifica `Content-Length` e SHA-256 on-the-fly, `fsync` e rename atomico.
3. **Verifica APK** (`ApkVerifier`): controllo percorso canonico dentro `filesDir/updates`, SHA-256 (se presente nei checksum o nelle note), `packageName == context.packageName`, `longVersionCode > installedVersionCode` e singolo certificato di firma SHA-256 corrispondente all'app installata (e a `BuildConfig.UPDATE_SIGNER_SHA256` quando configurato).
4. **Installazione**: usa `PackageInstaller` nativo (con fallback via `FileProvider` limitato a `files/updates/` nel flavor `full`) e gestisce il permesso `REQUEST_INSTALL_PACKAGES`. Tutti i dati utente vengono preservati.

## Distribuzione (GitHub Actions)
`.github/workflows/android-release.yml`:
- Usa solo secret `KESTREL_RELEASE_KEYSTORE_BASE64`, `KESTREL_RELEASE_KEY_ALIAS`, `KESTREL_RELEASE_KEY_PASSWORD`, `KESTREL_RELEASE_STORE_PASSWORD` (nessun segreto nel codice).
- Calcola `KESTREL_UPDATE_SIGNER_SHA256` direttamente dal keystore durante la CI.
- Esegue i test unitari dell'updater, compila `:app:assembleFullRelease`, verifica la firma di ogni APK con `apksigner`, produce `KestrelTV.apk`, `KestrelTV.apk.sha256` e `SHA256SUMS.txt`, e pubblica la release solo dopo che tutti gli asset sono stati verificati.
