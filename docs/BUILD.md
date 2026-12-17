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

## Verifica locale (Bash, dipendenze già in cache)

Usare un ambiente senza segreti di produzione, configurazione locale o credenziali Sentry. I comandi di
release escludono l’upload dei mapping; la telemetria del plugin è disattivata.

```bash
unset CI_USE_DEBUG_SIGNING KESTREL_RELEASE_STORE_FILE KESTREL_RELEASE_KEY_ALIAS \
  KESTREL_RELEASE_KEY_PASSWORD KESTREL_RELEASE_STORE_PASSWORD
./gradlew --offline :app:assembleFullDebug
# Controllo negativo: deve fallire indicando le quattro variabili mancanti.
./gradlew --offline :app:assembleFullRelease -x :app:uploadSentryProguardMappingsFullRelease
# QA, non distribuire.
CI_USE_DEBUG_SIGNING=true ./gradlew --offline :app:assembleFullRelease -x :app:uploadSentryProguardMappingsFullRelease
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

I test Gradle richiedono JDK con `keytool` e un checkout senza `local.properties` o `local.dev.properties`.
Usano solo dati sintetici e verificano la configurazione, non firmano una release ufficiale.
