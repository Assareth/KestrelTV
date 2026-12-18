# Build e firma — KestrelTV

## Contratto di firma

La configurazione di firma è in `app/build.gradle.kts`. Le chiavi e le password non sono mai committate,
non hanno fallback in chiaro e non vengono lette né stampate dai test.

### Debug

- Il build type `debug` usa esclusivamente la signing config standard di Android (`signingConfigs.getByName("debug")`).
- Non richiede chiavi di produzione né variabili `KESTREL_RELEASE_*`.
- I file di debug restano `app.kestrel.tv.debug` (suffisso `.debug`).

### Release QA esplicita

- Solo con `CI_USE_DEBUG_SIGNING=true` il build type `release` viene firmato con la chiave debug standard di Android.
- È un canale di QA: gli aggiornamenti in-app restano sempre disattivati. Anche in questa modalità
  `FEATURE_IN_APP_UPDATES_ENABLED=false`, `UPDATE_CHANNEL_AUTHORIZED=false`, i componenti updater nel manifest
  restano `android:enabled="false"` e non vengono reintrodotti i permessi di installazione.
- Non usare questa modalità per distribuire una release di produzione.

### Release di produzione

La release di produzione è possibile solo con una configurazione KestrelTV esplicita e completa. Devono essere
presenti tutti e quattro i valori seguenti:

| Variabile | Significato |
|---|---|
| `KESTREL_RELEASE_STORE_FILE` | path del keystore KestrelTV (assoluto oppure relativo alla radice del repository) |
| `KESTREL_RELEASE_KEY_ALIAS` | alias della chiave di firma KestrelTV |
| `KESTREL_RELEASE_KEY_PASSWORD` | password della chiave |
| `KESTREL_RELEASE_STORE_PASSWORD` | password del keystore |

Iniettare i quattro valori **solo come variabili d’ambiente** da un gestore di segreti in un job di firma
isolato, senza `CI_USE_DEBUG_SIGNING`. Montare il keystore fuori dal checkout, in sola lettura. Non usare
`local.properties`, parametri della riga di comando, log di debug o chiavi upstream. Le variabili
`NUVIO_RELEASE_*` sono ignorate. Non riutilizzare credenziali esposte nella cronologia Git.

Il controllo richiede valori non vuoti (non di soli spazi) e un file regolare leggibile. Le password non
vengono modificate. Se manca un requisito, `:app:verifyKestrelReleaseSigning` blocca il packaging APK/AAB
senza produrre una nuova release unsigned o usare un fallback. La validità crittografica delle credenziali
è verificata solo durante la firma. Usare output puliti: un fallimento non elimina artefatti QA precedenti.

Per `fullRelease` e `playstoreRelease` la verifica è collegata ai task APK (anche universal),
packaging del bundle, firma AAB e validazione della firma. Risorse, jar delle classi e metadati
non richiedono credenziali. Il task `package…Bundle` produce un intermedio: distribuire solo
l’output finale di `bundle…Release`, dopo averne controllato il certificato.

### Upload Sentry

L’upload dei mapping è disabilitato per default per entrambi i flavor, anche con credenziali
Sentry presenti. Solo in un job autorizzato impostare `KESTREL_SENTRY_UPLOAD=true` insieme a
`SENTRY_AUTH_TOKEN`, `SENTRY_ORG` e `SENTRY_PROJECT`. Con `CI_USE_DEBUG_SIGNING=true` l’upload
è sempre disabilitato, anche con consenso. Non affidarsi a `--offline` per impedire upload esterni.

## Verifica locale (Bash, dipendenze già in cache)

Usare un ambiente senza segreti di produzione, configurazione locale o credenziali Sentry. I comandi di
release escludono l’upload dei mapping; la telemetria del plugin è disattivata.

```bash
unset KESTREL_SENTRY_UPLOAD CI_USE_DEBUG_SIGNING KESTREL_RELEASE_STORE_FILE KESTREL_RELEASE_KEY_ALIAS \
  KESTREL_RELEASE_KEY_PASSWORD KESTREL_RELEASE_STORE_PASSWORD
./gradlew --offline :app:packageFullReleaseResources :app:packagePlaystoreReleaseResources
./gradlew --offline :app:assembleFullDebug
# Controllo negativo: deve fallire indicando le quattro variabili mancanti.
./gradlew --offline :app:assembleFullRelease
# QA, non distribuire.
CI_USE_DEBUG_SIGNING=true ./gradlew --offline :app:assembleFullRelease
for apk in app/build/outputs/apk/full/{debug,release}/*.apk; do
  apksigner verify --verbose --print-certs "$apk" || exit 1
done
```

Con Android SDK Build Tools nel `PATH`, verificare che debug e QA abbiano la stessa impronta SHA-256
Android Debug. Nel job ufficiale separato usare il medesimo comando `assembleFullRelease` senza flag QA,
con le quattro variabili protette, e confrontare il certificato con l’impronta ufficiale attesa, ottenuta
indipendentemente. Non pubblicare se la build fallisce o se l’impronta non coincide.

## Test

```bash
KESTREL_RUN_SIGNING_GRADLE_TESTS=1 python -B -m unittest -v scripts.tests.test_signing_config
```

I test Gradle richiedono JDK con `keytool` e `jarsigner`, `ANDROID_HOME` con Build Tools e un checkout senza `local.properties` o `local.dev.properties`.
La suite usa una directory di build temporanea per `:app`, rimuove le variabili di firma e Sentry
ereditate dai processi Gradle e genera un keystore sintetico temporaneo. Verifica risorse e guardie,
configurazione QA, consenso Sentry e certificato degli APK e AAB finali di entrambi i flavor.
Richiede dipendenze in cache, spazio per quattro build e può durare diversi minuti. Non pubblicare
gli artefatti di test.
