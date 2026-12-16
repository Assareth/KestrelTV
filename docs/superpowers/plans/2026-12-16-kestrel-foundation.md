# KestrelTV Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** rendere riproducibile e verde la baseline di test, separare identità e aggiornamenti del fork KestrelTV e applicare il branding TV ufficiale senza toccare namespace interno, Media3 o i servizi locali.

**Architecture:** si parte da `NuvioTV` `1.1.1` (`4cb3e34`). I test fixture e Trakt vengono resi deterministici e indipendenti da credenziali; l'identità pubblica cambia solo a livello di `applicationId`, scheme e link, mantenendo `com.nuvio.tv` come namespace/JNI; l'updater diventa fail-closed tramite policy e autorizzazione Hilt; il branding deriva dal glifo/palette KestrelMobile con asset deterministici e attribuzione Kestrel + upstream Nuvio TV. Nessuna modifica a `PerformanceEngine`, player, buffer o default di memoria.

**Tech Stack:** Kotlin, Jetpack Compose TV Material 3, Hilt, Media3 `1.8.0` con AAR locali, Gradle `8.13`, Python 3/Pillow per gli asset, JUnit4/MockK, Python `unittest`.

**Spec:** `docs/ARCHITECTURE.md`

## Global Constraints

- Base bloccata: `4cb3e3492a1e17a911702e74926bedecd593edea` (`1.1.1`, `versionName 1.1.1`, `versionCode 1081`); nessun merge/fetch di `dev` o beta; nessun push/pubblicazione.
- Licenza GPL-3.0 preservata (`LICENSE`); attribuzione upstream Nuvio TV e fork Kestrel TV visibili; nessun segreto o dato personale nel repo.
- Namespace interno preservato: `namespace = "com.nuvio.tv"`, package Kotlin `com.nuvio.tv.*`, classi launcher/JNI e nomi AAR invariati.
- `applicationId = "app.kestrel.tv"`; build debug con suffisso `.debug`; flavor `playstore` senza ID Nuvio; benchmark conserva `.debug`.
- Scheme deep link `kestrel-tv`; `stremio` solo per installazione addon; `nuvio://` rifiutato; inviti party `kestrel-tv://party/...`.
- Updater solo `ErsiZyka/KestrelTV`, fail-closed di default (`UPDATE_CHANNEL_AUTHORIZED=false`); nessuna chiamata GitHub, download o install senza autorizzazione; permessi/feature update solo in `full`; playstore disabilitato.
- Nessun servizio privato upstream o chiave mobile; nessun default su backend/URL legali Nuvio; modalità locale funzionante senza account/configurazione.
- Branding da KestrelMobile adattato TV: nome `Kestrel TV`, palette charcoal `#0B0C0E`, coral `#FF5A5F`, light coral `#FFB4B8`, testo `#F4F4F5`, glifo/wordmark/icone/banner/splash; niente font di sistema Windows; font bundled con licenza OFL.
- Media3 `1.8.0`, Compose TV Material 3, `minSdk 24`, `compileSdk/targetSdk 36` invariati; nessun cambio `largeHeap`/buffer/PerformanceEngine in questo piano.
- `docs/` e `scripts/*` sono in `.gitignore`: aggiungere esplicitamente i file documentali con `git add -f` o whitelistare `scripts/branding/` come indicato.
- Esecuzione: TDD (test/asserzione fallita prima dell'implementazione), nessun nuovo skip/`@Ignore`, un commit per task (o per path quando richiesto), nessuna modifica a `NuvioTV`, `KestrelTV-baseline` o altri checkout.

## Review Focus

- **Credenziali assenti in build**: con `local.properties` assente o senza `TRAKT_CLIENT_ID`/`TRAKT_CLIENT_SECRET`, `TraktAuthServiceTest` deve passare e il test negativo deve confermare zero chiamate a `refreshToken` (Task 2).
- **Aggiornamenti non autorizzati o repo upstream**: con `UPDATE_CHANNEL_AUTHORIZED=false`, owner/repo `NuvioMedia/NuvioTV` o override errati, non deve avvenire alcuna chiamata a `GitHubReleaseApi`, download, scheduling o install (Task 4).
- **Vecchi deep link e inviti party**: `nuvio://...` deve essere rifiutato, `kestrel-tv://...` accettato, `stremio://` addon ancora valido; gli inviti custom devono usare `kestrel-tv` (Task 3).
- **Fixture loopback chiusa senza leggere la richiesta**: il server di `testHttpError404` deve drenare la richiesta GET prima del 404; 10 esecuzioni ripetute devono essere deterministiche (Task 1).
- **Branding parziale o incoerente**: nome/attribuzioni/colore e dimensioni di tutte le varianti icona/banner/wordmark/splash devono essere coerenti e verificati da test Python/JVM; nessuna variante o risorsa usata dal codice deve mancare (Task 5).

---

## File Structure

- **Test fixture**: `app/src/test/java/androidx/media3/datasource/LocalhostZeroCopyDataSourceTest.kt` (solo test; nessun AAR).
- **Trakt**: `app/src/main/java/com/nuvio/tv/data/repository/TraktCredentials.kt` (nuovo), `app/src/main/java/com/nuvio/tv/core/di/TraktCredentialsModule.kt` (nuovo), `TraktAuthService.kt` (modifica), test `TraktAuthServiceTest.kt` e `TraktPublicListSourceResolverTest.kt`.
- **Identità**: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `DeepLinkParser.kt`, `PartyModels.kt`, `PartyRepository.kt`, `baselineprofile/.../NuvioUi.kt`, `DeepLinkParserTest.kt`.
- **Updater**: `UpdateChannelPolicy.kt` (nuovo, main), `UpdateChannelAuthorization.kt` e `UpdateChannelModule.kt` (nuovi, full), `UpdateRepository.kt`, `UpdateViewModel.kt`, `UpdateJobService.kt`, `app/build.gradle.kts`, test `UpdateChannelPolicyTest.kt` e `UpdateRepositoryIsolationTest.kt`.
- **Branding**: `scripts/branding/generate_tv_brand_assets.py`, font/OFL, `scripts/tests/test_branding_assets.py`, `.gitignore`, `strings.xml`, `colors.xml`, `LicensesAttributionsScreen.kt`, `ThemeColors.kt`, default tema (`ThemeAccess.kt`, `Theme.kt`, `MainActivity.kt`, `ThemeSettingsViewModel.kt`, `ProfileSelectionViewModel.kt`), `ThemeAccessTest.kt`, `KestrelPaletteTest.kt`, asset PNG e `README.md`.

---

### Task 1: Riparare la fixture HTTP 404 (test-only, TDD)

**Files:**
- Modify: `app/src/test/java/androidx/media3/datasource/LocalhostZeroCopyDataSourceTest.kt:187-227`
- Test: `LocalhostZeroCopyDataSourceTest.testHttpError404` (stesso file)
- Non modificare: `app/libs/lib-datasource-release.aar` (contiene già `ba710a269`), sorgenti di produzione.

**Interfaces:**
- Consumes: `LocalhostZeroCopyDataSource.open(DataSpec)`, `ServerSocket`, `DataSpec`.
- Produces: fixture server che consuma l'header HTTP fino alla riga vuota prima di scrivere la risposta; nessuna API di produzione nuova.

- [ ] **Step 1: Riprodurre il rosso in modo deterministico**

In `testHttpError404`, nel thread server, subito dopo `val client = serverSocket.accept()` e prima di `val out = client.getOutputStream()`, aggiungi temporaneamente:

```kotlin
client.setSoLinger(true, 0) // riproduzione: close con richiesta non letta
```

- [ ] **Step 2: Eseguire il test e verificare il fallimento**

Run: `./gradlew :app:testFullDebugUnitTest --tests 'androidx.media3.datasource.LocalhostZeroCopyDataSourceTest.testHttpError404' --rerun-tasks --console=plain`

Expected: **FAIL** con `AssertionError: unexpected exception type thrown` (`expected:<...InvalidResponseCodeException>` ma `HttpDataSourceException`/`IOException` di connessione interrotta/reset). Se il test passa, ripetere il comando: la riproduzione deve osservare il rosso prima del fix.

- [ ] **Step 3: Implementare il drain della richiesta nella fixture**

Nel thread server, dopo `accept()`, leggi la richiesta HTTP fino alla riga vuota **prima** di creare l'output, e rimuovi `setSoLinger(true, 0)`:

```kotlin
val client = serverSocket.accept()
val reader = client.getInputStream().bufferedReader()
while (true) {
    val line = reader.readLine()
    if (line.isNullOrEmpty()) break
}
val out = client.getOutputStream()
out.write(responseHeaders.toByteArray())
out.flush()
client.close()
```

Mantieni invariati status/header 404, `assertThrows(HttpDataSource.InvalidResponseCodeException::class.java)` e il `finally` con chiusura. Nessuna modifica all'AAR o al codice di produzione.

- [ ] **Step 4: Verificare il verde ripetuto**

Run:

```bash
for i in $(seq 1 10); do
  ./gradlew :app:testFullDebugUnitTest --tests 'androidx.media3.datasource.LocalhostZeroCopyDataSourceTest' --rerun-tasks --console=plain || exit 1
done
```

Expected: **BUILD SUCCESSFUL** in tutte le 10 iterazioni; la classe riporta 4 test, 0 failure; `testHttpError404` passa senza skip.

- [ ] **Step 5: Commit**

```bash
git add app/src/test/java/androidx/media3/datasource/LocalhostZeroCopyDataSourceTest.kt
git commit -m "test(player): drain loopback request in HTTP 404 fixture"
```

---

### Task 2: Credenziali Trakt iniettabili (TDD, senza skip né segreti)

**Files:**
- Create: `app/src/main/java/com/nuvio/tv/data/repository/TraktCredentials.kt`
- Create: `app/src/main/java/com/nuvio/tv/core/di/TraktCredentialsModule.kt`
- Modify: `app/src/main/java/com/nuvio/tv/data/repository/TraktAuthService.kt:38-43,116-122,160,215-216,278-279,313-314`
- Modify: `app/src/test/java/com/nuvio/tv/data/repository/TraktAuthServiceTest.kt:17-43`
- Modify: `app/src/test/java/com/nuvio/tv/core/trakt/TraktPublicListSourceResolverTest.kt:306-311`

**Interfaces:**
- Consumes: `BuildConfig.TRAKT_CLIENT_ID`, `BuildConfig.TRAKT_CLIENT_SECRET`, `BuildConfig.TRAKT_REDIRECT_URI` (già in `app/build.gradle.kts:146-149`).
- Produces: `data class TraktCredentials(val clientId: String, val clientSecret: String, val redirectUri: String)`; costruttore `TraktAuthService(..., credentials: TraktCredentials)`; `TraktAuthService.hasRequiredCredentials()` e `refreshTokenIfNeeded(force: Boolean): Boolean` leggono solo `credentials`.

- [ ] **Step 1: Scrivere i test rossi**

In `TraktAuthServiceTest.kt` aggiorna il costruttore esistente con credenziali di test non segrete:

```kotlin
credentials = TraktCredentials(
    clientId = "test-client-id",
    clientSecret = "test-client-secret",
    redirectUri = "urn:ietf:wg:oauth:2.0:oob"
)
```

Aggiungi il test negativo (stesso file, dentro `TraktAuthServiceTest`):

```kotlin
@Test
fun `missing credentials returns false without calling refresh`() = runTest {
    val traktApi = mockk<TraktApi>()
    val traktAuthDataStore = mockk<TraktAuthDataStore>()
    val authSessionNoticeDataStore = mockk<AuthSessionNoticeDataStore>()
    val service = TraktAuthService(
        context = mockk<Context>(relaxed = true),
        traktApi = traktApi,
        traktAuthDataStore = traktAuthDataStore,
        authSessionNoticeDataStore = authSessionNoticeDataStore,
        credentials = TraktCredentials("", "", "urn:ietf:wg:oauth:2.0:oob")
    )
    assertFalse(service.refreshTokenIfNeeded(force = true))
    coVerify(exactly = 0) { traktApi.refreshToken(any()) }
}
```

Aggiorna anche `TraktPublicListSourceResolverTest.kt:306-311` passando lo stesso `credentials = TraktCredentials("test-client-id", "test-client-secret", "urn:ietf:wg:oauth:2.0:oob")`. Non aggiungere `Assume`, `@Ignore` o skip.

- [ ] **Step 2: Eseguire i test e verificare il rosso**

Run (in un clone senza credenziali Trakt in `local.properties`):

```bash
if grep -Eq '^[[:space:]]*TRAKT_CLIENT_(ID|SECRET)[[:space:]]*=[[:space:]]*.+' local.properties 2>/dev/null; then
  echo "Rimuovere le credenziali Trakt da local.properties prima di questo test"; exit 1
fi
./gradlew :app:testFullDebugUnitTest --tests 'com.nuvio.tv.data.repository.TraktAuthServiceTest' --tests 'com.nuvio.tv.core.trakt.TraktPublicListSourceResolverTest' --rerun-tasks --console=plain
```

Expected: **FAIL in compilazione** (`No value passed for parameter 'credentials'` / `Unresolved reference: TraktCredentials`), perché il contratto non esiste ancora.

- [ ] **Step 3: Implementare il contratto e l'iniezione**

Crea `TraktCredentials.kt`:

```kotlin
package com.nuvio.tv.data.repository

data class TraktCredentials(
    val clientId: String,
    val clientSecret: String,
    val redirectUri: String
)
```

Crea `TraktCredentialsModule.kt`:

```kotlin
package com.nuvio.tv.core.di

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.data.repository.TraktCredentials
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TraktCredentialsModule {
    @Provides
    @Singleton
    fun provideTraktCredentials(): TraktCredentials = TraktCredentials(
        clientId = BuildConfig.TRAKT_CLIENT_ID,
        clientSecret = BuildConfig.TRAKT_CLIENT_SECRET,
        redirectUri = BuildConfig.TRAKT_REDIRECT_URI.ifBlank { "urn:ietf:wg:oauth:2.0:oob" }
    )
}
```

In `TraktAuthService.kt` aggiungi `private val credentials: TraktCredentials` al costruttore `@Inject`; sostituisci tutti i riferimenti `BuildConfig.TRAKT_CLIENT_ID`, `BuildConfig.TRAKT_CLIENT_SECRET` e `BuildConfig.TRAKT_REDIRECT_URI` con `credentials.clientId`, `credentials.clientSecret`, `credentials.redirectUri` (in `traktRedirectUri()`, `hasRequiredCredentials()`, device code/token, refresh, revoke). `hasRequiredCredentials()` diventa:

```kotlin
fun hasRequiredCredentials(): Boolean =
    credentials.clientId.isNotBlank() && credentials.clientSecret.isNotBlank()
```

`refreshTokenIfNeeded` mantiene il guard `if (!hasRequiredCredentials()) return false` e usa `credentials` nella richiesta. Non modificare `app/build.gradle.kts`.

- [ ] **Step 4: Eseguire i test e verificare il verde**

Run:

```bash
./gradlew :app:testFullDebugUnitTest --tests 'com.nuvio.tv.data.repository.TraktAuthServiceTest' --tests 'com.nuvio.tv.core.trakt.TraktPublicListSourceResolverTest' --rerun-tasks --console=plain
```

Expected: **BUILD SUCCESSFUL**; `TraktAuthServiceTest` 2 test verdi (refresh 400 + missing credentials), 0 skip, senza `local.properties` con credenziali Trakt.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/nuvio/tv/data/repository/TraktCredentials.kt \
  app/src/main/java/com/nuvio/tv/core/di/TraktCredentialsModule.kt \
  app/src/main/java/com/nuvio/tv/data/repository/TraktAuthService.kt \
  app/src/test/java/com/nuvio/tv/data/repository/TraktAuthServiceTest.kt \
  app/src/test/java/com/nuvio/tv/core/trakt/TraktPublicListSourceResolverTest.kt
git commit -m "refactor(trakt): inject credentials into TraktAuthService"
```

---

### Task 3: Identità KestrelTV (`applicationId`, scheme, deep link)

**Files:**
- Modify: `app/build.gradle.kts:133-139,185-204,224-301,365-369`
- Modify: `app/src/main/AndroidManifest.xml:95-103`
- Modify: `app/src/main/java/com/nuvio/tv/core/deeplink/DeepLinkParser.kt:12-21`
- Modify: `app/src/main/java/com/nuvio/tv/core/party/PartyModels.kt:181-194`
- Modify: `app/src/main/java/com/nuvio/tv/core/party/PartyRepository.kt:704`
- Modify: `baselineprofile/src/main/java/com/nuvio/tv/baselineprofile/NuvioUi.kt:62-68`
- Test: `app/src/test/java/com/nuvio/tv/core/deeplink/DeepLinkParserTest.kt`

**Interfaces:**
- Consumes: `BuildConfig.APPLICATION_ID` generato da AGP; `DeepLinkParser.parse(url: String): AppDeepLink?`.
- Produces: app ID release `app.kestrel.tv`, debug/benchmark `app.kestrel.tv.debug`, playstore eredita `app.kestrel.tv`; scheme `kestrel-tv`; `stremio` invariato; `nuvio` rifiutato; target baseline profile `app.kestrel.tv`/`app.kestrel.tv.debug`; namespace `com.nuvio.tv` invariato.

- [ ] **Step 1: Scrivere i test rossi di deep link**

In `DeepLinkParserTest.kt` sostituisci gli URL `nuvio://` con `kestrel-tv://` in tutti i casi validi e aggiungi:

```kotlin
@Test
fun legacyNuvioSchemeIsRejected() {
    assertNull(DeepLinkParser.parse("nuvio://meta?type=series&id=tt0944947"))
    assertNull(DeepLinkParser.parse("nuvio://party/abc234"))
}

@Test
fun stremioAddonInstallStillWorks() {
    assertEquals(
        AppDeepLink.AddonInstall("https://free.nebulapro.xyz/sports/i/free/manifest.json"),
        DeepLinkParser.parse("stremio://free.nebulapro.xyz/sports/i/free/manifest.json")
    )
}
```

- [ ] **Step 2: Eseguire il test e verificare il rosso**

Run: `./gradlew :app:testFullDebugUnitTest --tests 'com.nuvio.tv.core.deeplink.DeepLinkParserTest' --rerun-tasks --console=plain`

Expected: **FAIL** sui casi `kestrel-tv://` (il parser accetta solo `nuvio`).

- [ ] **Step 3: Implementare identità e scheme**

In `app/build.gradle.kts`:

```kotlin
// defaultConfig
applicationId = "app.kestrel.tv"

// flavor playstore: rimuovere applicationId = "com.nuvio.app"

// buildTypes.debug: aggiungere
applicationIdSuffix = ".debug"

// rimuovere il blocco androidComponents onVariants(withBuildType("debug"))
// (nessun override com.nuviodebug.com / com.nuvio.appdebug)
```

Mantieni `namespace = "com.nuvio.tv"` e `benchmark.applicationIdSuffix = ".debug"`. In `AndroidManifest.xml:95` sostituisci `android:scheme="nuvio"` con `android:scheme="kestrel-tv"` (lascia `stremio` a `:103`). In `DeepLinkParser.kt:12-21` accetta `kestrel-tv`:

```kotlin
if (scheme != "kestrel-tv") return null
```

In `PartyModels.kt:193` imposta `inviteLink = "kestrel-tv://party/$code"`; in `PartyRepository.kt:704` sostituisci il ramo custom con `"kestrel-tv://party/${info.code}"`. In `NuvioUi.kt:62-68` imposta:

```kotlin
internal const val DEFAULT_TARGET_PACKAGE = "app.kestrel.tv"
internal const val BENCHMARK_TARGET_PACKAGE = "app.kestrel.tv.debug"
```

Non cambiare package Kotlin, classi launcher, nomi JNI/AAR o `AndroidManifest` di `full`/`playstore`.

- [ ] **Step 4: Eseguire test e asserzioni di build**

Run:

```bash
./gradlew :app:testFullDebugUnitTest --tests 'com.nuvio.tv.core.deeplink.DeepLinkParserTest' \
  :app:generateFullDebugBuildConfig :app:generateFullReleaseBuildConfig :app:generatePlaystoreReleaseBuildConfig --console=plain
grep -q 'APPLICATION_ID = "app.kestrel.tv.debug"' app/build/generated/source/buildConfig/full/debug/com/nuvio/tv/BuildConfig.java
grep -q 'APPLICATION_ID = "app.kestrel.tv"' app/build/generated/source/buildConfig/full/release/com/nuvio/tv/BuildConfig.java
grep -q 'APPLICATION_ID = "app.kestrel.tv"' app/build/generated/source/buildConfig/playstore/release/com/nuvio/tv/BuildConfig.java
grep -q 'namespace = "com.nuvio.tv"' app/build.gradle.kts
grep -q 'android:scheme="kestrel-tv"' app/src/main/AndroidManifest.xml
! grep -q 'android:scheme="nuvio"' app/src/main/AndroidManifest.xml
```

Expected: test verdi e tutti i `grep`/`! grep` con exit 0.

- [ ] **Step 5: Commit**

```bash
git add app/build.gradle.kts app/src/main/AndroidManifest.xml \
  app/src/main/java/com/nuvio/tv/core/deeplink/DeepLinkParser.kt \
  app/src/main/java/com/nuvio/tv/core/party/PartyModels.kt \
  app/src/main/java/com/nuvio/tv/core/party/PartyRepository.kt \
  baselineprofile/src/main/java/com/nuvio/tv/baselineprofile/NuvioUi.kt \
  app/src/test/java/com/nuvio/tv/core/deeplink/DeepLinkParserTest.kt
git commit -m "feat(identity): use KestrelTV app id and kestrel-tv scheme"
```

---

### Task 4: Isolamento updater fail-closed

**Files:**
- Create: `app/src/main/java/com/nuvio/tv/updater/UpdateChannelPolicy.kt`
- Create: `app/src/full/java/com/nuvio/tv/updater/UpdateChannelAuthorization.kt`
- Create: `app/src/full/java/com/nuvio/tv/updater/UpdateChannelModule.kt`
- Modify: `app/build.gradle.kts:119-126,179-182` (solo owner/repo/channel; i fallback firma restano al Task 12/fase 9)
- Modify: `app/src/full/java/com/nuvio/tv/updater/UpdateRepository.kt:12-62`
- Modify: `app/src/full/java/com/nuvio/tv/updater/UpdateViewModel.kt:49-82,84-169,240-250,366-376`
- Modify: `app/src/full/java/com/nuvio/tv/updater/UpdateJobService.kt:39-48,82-108,112-150`
- Test: Create `app/src/test/java/com/nuvio/tv/updater/UpdateChannelPolicyTest.kt`
- Test: Create `app/src/testFull/java/com/nuvio/tv/updater/UpdateRepositoryIsolationTest.kt`

**Interfaces:**
- Consumes: `BuildConfig.GITHUB_OWNER`, `BuildConfig.GITHUB_REPO`, `BuildConfig.UPDATE_CHANNEL_AUTHORIZED`; `BuildConfig.IS_DEBUG_BUILD`.
- Produces:
  - `internal object UpdateChannelPolicy { fun isAuthorized(owner: String, repo: String, channelAuthorized: Boolean): Boolean }`
  - `data class UpdateChannelAuthorization(val owner: String, val repo: String, val channelAuthorized: Boolean) { fun isAuthorized(): Boolean }`
  - `internal class NoAuthorizedUpdateChannelException : IllegalStateException(...)`
  - `UpdateRepository @Inject constructor(gitHubReleaseApi: GitHubReleaseApi, updateChannelAuthorization: UpdateChannelAuthorization)`
  - `UpdateRepository.getLatestUpdate(channel): Result<AppUpdate>` fallisce con `NoAuthorizedUpdateChannelException` **prima** di chiamare `GitHubReleaseApi`.
  - `UpdateViewModel @Inject constructor(..., updateChannelAuthorization: UpdateChannelAuthorization)`; `UpdateJobService.UpdateJobEntryPoint.updateChannelAuthorization(): UpdateChannelAuthorization`.

- [ ] **Step 1: Scrivere i test rossi**

Crea `UpdateChannelPolicyTest.kt`:

```kotlin
package com.nuvio.tv.updater

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateChannelPolicyTest {
    @Test fun `channel disabled is never authorized`() {
        assertFalse(UpdateChannelPolicy.isAuthorized("ErsiZyka", "KestrelTV", false))
    }

    @Test fun `upstream repository is rejected even when enabled`() {
        assertFalse(UpdateChannelPolicy.isAuthorized("NuvioMedia", "NuvioTV", true))
        assertFalse(UpdateChannelPolicy.isAuthorized("ErsiZyka", "NuvioTV", true))
    }

    @Test fun `empty owner or repo is rejected`() {
        assertFalse(UpdateChannelPolicy.isAuthorized("", "", true))
        assertFalse(UpdateChannelPolicy.isAuthorized("ErsiZyka", "", true))
    }

    @Test fun `only authorized fork channel is accepted`() {
        assertTrue(UpdateChannelPolicy.isAuthorized("ErsiZyka", "KestrelTV", true))
    }
}
```

Crea `UpdateRepositoryIsolationTest.kt` (in `testFull`, perché `UpdateRepository` è in `src/full`):

```kotlin
package com.nuvio.tv.updater

import com.nuvio.tv.data.remote.api.GitHubReleaseApi
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRepositoryIsolationTest {
    @Test
    fun `unauthorized channel fails before any GitHub API call`() = runTest {
        val api = mockk<GitHubReleaseApi>()
        val authorization = UpdateChannelAuthorization(
            owner = "NuvioMedia",
            repo = "NuvioTV",
            channelAuthorized = true
        )
        val repository = UpdateRepository(api, authorization)

        val result = repository.getLatestUpdate(UpdateChannel.STABLE)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is NoAuthorizedUpdateChannelException)
        coVerify(exactly = 0) { api.getLatestRelease(any(), any()) }
        coVerify(exactly = 0) { api.getReleases(any(), any(), any()) }
    }
}
```

- [ ] **Step 2: Eseguire i test e verificare il rosso**

Run: `./gradlew :app:testFullDebugUnitTest --tests 'com.nuvio.tv.updater.*' --rerun-tasks --console=plain`

Expected: **FAIL in compilazione** (`Unresolved reference: UpdateChannelPolicy`, `UpdateChannelAuthorization`, `NoAuthorizedUpdateChannelException`; costruttore `UpdateRepository` non corrispondente).

- [ ] **Step 3: Implementare policy, autorizzazione e build config**

`UpdateChannelPolicy.kt`:

```kotlin
package com.nuvio.tv.updater

internal object UpdateChannelPolicy {
    const val AUTHORIZED_OWNER = "ErsiZyka"
    const val AUTHORIZED_REPO = "KestrelTV"

    fun isAuthorized(owner: String, repo: String, channelAuthorized: Boolean): Boolean =
        channelAuthorized && owner == AUTHORIZED_OWNER && repo == AUTHORIZED_REPO
}
```

`UpdateChannelAuthorization.kt`:

```kotlin
package com.nuvio.tv.updater

data class UpdateChannelAuthorization(
    val owner: String,
    val repo: String,
    val channelAuthorized: Boolean
) {
    fun isAuthorized(): Boolean =
        UpdateChannelPolicy.isAuthorized(owner, repo, channelAuthorized)
}
```

`UpdateChannelModule.kt`:

```kotlin
package com.nuvio.tv.updater

import com.nuvio.tv.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object UpdateChannelModule {
    @Provides
    @Singleton
    fun provideUpdateChannelAuthorization(): UpdateChannelAuthorization =
        UpdateChannelAuthorization(
            owner = BuildConfig.GITHUB_OWNER,
            repo = BuildConfig.GITHUB_REPO,
            channelAuthorized = BuildConfig.UPDATE_CHANNEL_AUTHORIZED
        )
}
```

In `app/build.gradle.kts`, dopo `devProperties`, definisci:

```kotlin
val kestrelUpdateOwner = resolveProperty(devProperties, localProperties, "KESTREL_UPDATE_OWNER", "ErsiZyka")
val kestrelUpdateRepo = resolveProperty(devProperties, localProperties, "KESTREL_UPDATE_REPO", "KestrelTV")
val kestrelUpdateChannelAuthorized = parseBooleanProperty(
    resolveProperty(devProperties, localProperties, "KESTREL_UPDATE_CHANNEL_AUTHORIZED", "false")
)
```

Sostituisci i campi hardcoded a `app/build.gradle.kts:180-181` con:

```kotlin
buildConfigField("String", "GITHUB_OWNER", buildConfigString(kestrelUpdateOwner))
buildConfigField("String", "GITHUB_REPO", buildConfigString(kestrelUpdateRepo))
buildConfigField("boolean", "UPDATE_CHANNEL_AUTHORIZED", kestrelUpdateChannelAuthorized.toString())
```

- [ ] **Step 4: Applicare i gate fail-closed a repository, ViewModel e JobService**

`UpdateRepository.kt`:

```kotlin
internal class NoAuthorizedUpdateChannelException :
    IllegalStateException("No authorized update channel")

class UpdateRepository @Inject constructor(
    private val gitHubReleaseApi: GitHubReleaseApi,
    private val updateChannelAuthorization: UpdateChannelAuthorization
) {
    suspend fun getLatestUpdate(channel: UpdateChannel): Result<AppUpdate> {
        if (!updateChannelAuthorization.isAuthorized()) {
            return Result.failure(NoAuthorizedUpdateChannelException())
        }
        return runCatching { /* corpo esistente invariato */ }
    }
}
```

`UpdateJobService.kt`: aggiungi `fun updateChannelAuthorization(): UpdateChannelAuthorization` a `UpdateJobService.UpdateJobEntryPoint`; in `checkAndDownload` e `installDownloaded` esci subito se `!entryPoint.updateChannelAuthorization().isAuthorized()`; in `schedulePeriodicCheck`, `scheduleCheckNow`, `scheduleIdleInstall` controlla `UpdateChannelPolicy.isAuthorized(BuildConfig.GITHUB_OWNER, BuildConfig.GITHUB_REPO, BuildConfig.UPDATE_CHANNEL_AUTHORIZED)` prima di pianificare (in `schedulePeriodicCheck` cancella anche il job esistente e ritorna).

`UpdateViewModel.kt`: aggiungi `private val updateChannelAuthorization: UpdateChannelAuthorization` al costruttore `@Inject`; in `init` dopo l'aggiornamento iniziale dello stato, se non autorizzato cancella periodic/idle job e ritorna senza `checkForUpdates`; in `checkForUpdates` esci se non autorizzato; in `syncBackgroundJobs` cancella entrambi i job e ritorna se non autorizzato; in `setUpdateChannel`/`setAutoInstallEnabled`/`downloadUpdate`/`installUpdateOrRequestPermission` non avviare check/download/install se non autorizzato. `UpdateRepository` resta la difesa finale. Non modificare `app/src/playstore` né i permessi manifest.

- [ ] **Step 5: Eseguire test e asserzioni fail-closed**

Run (senza `KESTREL_UPDATE_CHANNEL_AUTHORIZED=true` in `local.properties`):

```bash
./gradlew :app:testFullDebugUnitTest --tests 'com.nuvio.tv.updater.*' \
  :app:generateFullDebugBuildConfig --console=plain
grep -q 'UPDATE_CHANNEL_AUTHORIZED = false' app/build/generated/source/buildConfig/full/debug/com/nuvio/tv/BuildConfig.java
grep -q 'GITHUB_OWNER = "ErsiZyka"' app/build/generated/source/buildConfig/full/debug/com/nuvio/tv/BuildConfig.java
grep -q 'GITHUB_REPO = "KestrelTV"' app/build/generated/source/buildConfig/full/debug/com/nuvio/tv/BuildConfig.java
! grep -q 'NuvioMedia\|NuvioTV' app/src/full/java/com/nuvio/tv/updater/UpdateRepository.kt
```

Expected: test verdi (ReleaseSelector/VersionUtils/UpdateBannerPolicy esistenti + 4 policy + 1 isolation), grep con exit 0.

- [ ] **Step 6: Commit**

```bash
git add app/build.gradle.kts \
  app/src/main/java/com/nuvio/tv/updater/UpdateChannelPolicy.kt \
  app/src/full/java/com/nuvio/tv/updater/UpdateChannelAuthorization.kt \
  app/src/full/java/com/nuvio/tv/updater/UpdateChannelModule.kt \
  app/src/full/java/com/nuvio/tv/updater/UpdateRepository.kt \
  app/src/full/java/com/nuvio/tv/updater/UpdateViewModel.kt \
  app/src/full/java/com/nuvio/tv/updater/UpdateJobService.kt \
  app/src/test/java/com/nuvio/tv/updater/UpdateChannelPolicyTest.kt \
  app/src/testFull/java/com/nuvio/tv/updater/UpdateRepositoryIsolationTest.kt
git commit -m "feat(updater): restrict updates to authorized KestrelTV channel"
```

---

### Task 5: Branding TV ufficiale da KestrelMobile

**Files:**
- Create: `scripts/branding/generate_tv_brand_assets.py`
- Create: `scripts/branding/fonts/JetBrainsSans-Bold.ttf` (copia da KestrelMobile, SHA-256 `d26ef4ff3cd01ec62de24ba824bee0bf95c5aff73e72896f29f38db5a1f16d4b`)
- Create: `scripts/branding/licenses/JetBrainsSans-OFL.txt` (testo SIL Open Font License 1.1)
- Create: `scripts/tests/test_branding_assets.py`
- Modify: `.gitignore` (whitelist `scripts/branding/`)
- Modify: `app/src/main/res/values/strings.xml:2,437,444-445`
- Modify: `app/src/main/res/values/colors.xml:3`
- Modify: `app/src/main/java/com/nuvio/tv/ui/screens/settings/LicensesAttributionsScreen.kt:69,175-182,353-357`
- Modify: `app/src/main/java/com/nuvio/tv/ui/theme/ThemeColors.kt:29-36`
- Modify default tema: `app/src/main/java/com/nuvio/tv/domain/model/ThemeAccess.kt:11-38`, `app/src/main/java/com/nuvio/tv/ui/theme/Theme.kt:44,57`, `app/src/main/java/com/nuvio/tv/MainActivity.kt:245,532,675,694`, `app/src/main/java/com/nuvio/tv/ui/screens/settings/ThemeSettingsViewModel.kt:30,92`, `app/src/main/java/com/nuvio/tv/ui/screens/profile/ProfileSelectionViewModel.kt:125`
- Test: Modify `app/src/test/java/com/nuvio/tv/domain/model/ThemeAccessTest.kt:15,41`; Create `app/src/test/java/com/nuvio/tv/ui/theme/KestrelPaletteTest.kt`
- Modify: `README.md`
- Rigenera: `assets/brand/app_logo_mark.png`, `assets/brand/app_logo_wordmark.png`, `assets/nuviotv.png`, `app/src/main/res/drawable/ic_launcher.png`, `app/src/main/res/drawable/tv_banner.png`, `app/src/main/res/drawable-nodpi/app_logo_mark.png`, `app/src/main/res/drawable-nodpi/app_logo_wordmark*.png`, `app/src/main/res/drawable-nodpi/tv_banner.png`, `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png`, `app/src/main/res/mipmap-xhdpi/banner*.png`

**Interfaces:**
- Consumes: glifo/palette KestrelMobile `scripts/branding/generate_brand_assets.py:15-26`; risorse attuali; `ThemeColors.Crimson`, `AppTheme.CRIMSON`.
- Produces: `scripts/branding/generate_tv_brand_assets.py` eseguibile da root repo (senza font di sistema); `app_name = Kestrel TV`; palette charcoal/coral; righe attribuzione Kestrel TV + Nuvio TV; asset PNG dimensionati; `colors.xml` `#0B0C0E`; default tema `CRIMSON`.

- [ ] **Step 1: Scrivere i test rossi (Python + JVM)**

Crea `scripts/tests/test_branding_assets.py` (solo stdlib, testabile in CI senza Pillow):

```python
import struct
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def png_size(path: Path) -> tuple[int, int]:
    data = path.read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise AssertionError(f"not PNG: {path}")
    return struct.unpack(">II", data[16:24])

class BrandingAssetsTest(unittest.TestCase):
    def test_strings_palette_and_attributions(self):
        strings = (ROOT / "app/src/main/res/values/strings.xml").read_text(encoding="utf-8")
        colors = (ROOT / "app/src/main/res/values/colors.xml").read_text(encoding="utf-8")
        self.assertIn('<string name="app_name">Kestrel TV</string>', strings)
        self.assertIn('name="licenses_attributions_kestrel_title"', strings)
        self.assertIn('name="licenses_attributions_nuvio_title"', strings)
        self.assertIn("#0B0C0E", colors)

    def test_asset_dimensions(self):
        expected = {
            "assets/brand/app_logo_mark.png": (1080, 1080),
            "assets/brand/app_logo_wordmark.png": (1085, 344),
            "app/src/main/res/drawable/ic_launcher.png": (1080, 1080),
            "app/src/main/res/drawable/tv_banner.png": (1280, 720),
            "app/src/main/res/drawable-nodpi/tv_banner.png": (1920, 1080),
            "app/src/main/res/mipmap-mdpi/ic_launcher.png": (48, 48),
            "app/src/main/res/mipmap-hdpi/ic_launcher.png": (72, 72),
            "app/src/main/res/mipmap-xhdpi/ic_launcher.png": (96, 96),
            "app/src/main/res/mipmap-xxhdpi/ic_launcher.png": (144, 144),
            "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png": (192, 192),
            "app/src/main/res/mipmap-xhdpi/banner.png": (320, 180),
        }
        for rel, size in expected.items():
            with self.subTest(rel=rel):
                self.assertEqual(size, png_size(ROOT / rel))
```

Crea `KestrelPaletteTest.kt`:

```kotlin
package com.nuvio.tv.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class KestrelPaletteTest {
    @Test
    fun `crimson uses Kestrel charcoal and coral`() {
        assertEquals(Color(0xFFFF5A5F), ThemeColors.Crimson.secondary)
        assertEquals(Color(0xFFFFB4B8), ThemeColors.Crimson.focusRing)
        assertEquals(Color(0xFF0B0C0E), ThemeColors.Crimson.background)
    }
}
```

Aggiorna `ThemeAccessTest.kt:15,41` in attesa di `AppTheme.CRIMSON` come fallback per utente senza entitlement (invece di `AppTheme.WHITE`).

- [ ] **Step 2: Eseguire i test e verificare il rosso**

Run:

```bash
PYTHONPATH=scripts python -B -m unittest scripts.tests.test_branding_assets -v
./gradlew :app:testFullDebugUnitTest --tests 'com.nuvio.tv.ui.theme.KestrelPaletteTest' --tests 'com.nuvio.tv.domain.model.ThemeAccessTest' --rerun-tasks --console=plain
```

Expected: Python **FAIL** (`app_name` ancora `Nuvio`, manca riga Kestrel, `#0B0C0E` assente); JVM **FAIL** su palette/default tema.

- [ ] **Step 3: Implementare generatore deterministico e asset**

Crea `scripts/branding/generate_tv_brand_assets.py` adattando `KestrelMobile/scripts/branding/generate_brand_assets.py:15-26,68-238`:

- costanti palette: `BG = (11, 12, 14)` (`#0B0C0E`), `TEXT = (244, 244, 245)` (`#F4F4F5`), variant base `("FF5A5F", "FFB4B8")`; varianti esistenti: default, `arctic_blue` (`38BDF8`/`A5D8FF`), `emerald` (`34D399`/`A7F3D0`), `rose_gold` (`F4A6A3`/`FFD6C9`), `copper` (`D98B5F`/`FFD0A8`), `graphite` (`A3AAB5`/`E5E7EB`), `gold` (`F5C451`/`FFE7A3`);
- wordmark con `ImageFont.truetype(str(FONT_PATH), ...)` da `scripts/branding/fonts/JetBrainsSans-Bold.ttf` (errore esplicito se manca; nessun `segseub.ttf`/`segoeuib.ttf`/`seguisb.ttf`/`arialbd.ttf`);
- output: logo mark 1080×1080, wordmark 1085×344, icone 48/72/96/144/192 + `drawable/ic_launcher.png` 1080, banner 320×180 in `mipmap-xhdpi`, `drawable/tv_banner.png` 1280×720, `drawable-nodpi/tv_banner.png` 1920×1080, copie in `assets/brand/`; varianti `ic_launcher_*`/`banner_*`/`app_logo_wordmark_*` coerenti con i file esistenti (incluso `jade`/`gold` dove presenti).

Copia il font da KestrelMobile `composeApp/src/commonMain/composeResources/font/jetbrains_sans_bold.ttf` in `scripts/branding/fonts/JetBrainsSans-Bold.ttf` e aggiungi il testo completo SIL OFL 1.1 in `scripts/branding/licenses/JetBrainsSans-OFL.txt`. Aggiungi in `.gitignore` dopo le eccezioni `scripts/tests/*.py`:

```gitignore
!scripts/branding/
!scripts/branding/**
```

Esegui `python scripts/branding/generate_tv_brand_assets.py` (richiede Pillow nell'ambiente di sviluppo). Verifica che `git status` mostri solo i PNG attesi/risorse modificate.

- [ ] **Step 4: Applicare nome, attribuzioni, palette e tema default**

- `strings.xml`: `app_name` = `Kestrel TV`; `licenses_attributions_subtitle` = `Data providers, service credits, and Android playback licenses used by Kestrel TV.`; aggiungi `licenses_attributions_kestrel_title` = `Kestrel TV` e `licenses_attributions_kestrel_body` = `Kestrel TV is an independent fork of Nuvio TV. Source code and license terms are available in the project repository. Licensed under the GNU General Public License v3.0.`. Mantieni le stringhe `licenses_attributions_nuvio_*` per l'upstream.
- `colors.xml`: `splash_background` = `#0B0C0E`.
- `LicensesAttributionsScreen.kt`: aggiungi `KestrelRepositoryUrl = "https://github.com/ErsiZyka/KestrelTV"`; `appLicenseItem()` restituisce la riga Kestrel TV con URL Kestrel e corpo `licenses_attributions_kestrel_body`; aggiungi `upstreamAppLicenseItem()` con `Nuvio TV`, `licenses_attributions_nuvio_body`, `NuvioRepositoryUrl`, e visualizzala nella sezione APP LICENSE dopo la riga Kestrel (senza spostare `firstFocusRequester` dalla prima riga).
- `ThemeColors.kt`: allinea `Crimson` a `secondary = Color(0xFFFF5A5F)`, `secondaryVariant = Color(0xFFE0484D)`, `focusRing = Color(0xFFFFB4B8)`, `focusBackground = Color(0xFF2A1114)`, `background = Color(0xFF0B0C0E)`, `backgroundElevated = Color(0xFF16161A)`, `backgroundCard = Color(0xFF1F1F24)`, `onSecondary`/`onSecondaryVariant = Color(0xFF0B0C0E)`.
- Default tema: sostituisci `AppTheme.WHITE` con `AppTheme.CRIMSON` nei fallback/default elencati in Files (non toccare i temi supporter né la logica entitlement); in `ThemeAccess.kt` mantieni `standardThemes` con `AppTheme.WHITE` e gli altri temi standard e cambia solo il fallback di `resolveAppTheme` (righe 32 e 37) a `AppTheme.CRIMSON`.
- `README.md`: aggiorna logo/alt/descrizione a Kestrel TV, rimuovi link a release/Play Nuvio e indica la licenza GPLv3 e l'attribuzione upstream Nuvio TV.

- [ ] **Step 5: Eseguire test e verifica**

Run:

```bash
python scripts/branding/generate_tv_brand_assets.py
PYTHONPATH=scripts python -B -m unittest discover -s scripts/tests -v
./gradlew :app:testFullDebugUnitTest --tests 'com.nuvio.tv.ui.theme.KestrelPaletteTest' --tests 'com.nuvio.tv.domain.model.ThemeAccessTest' --rerun-tasks --console=plain
```

Expected: 21 test Python esistenti + nuovi test branding verdi; test JVM palette/ThemeAccess verdi; generatore exit 0.

- [ ] **Step 6: Commit**

```bash
git add .gitignore scripts/branding scripts/tests/test_branding_assets.py \
  app/src/main/res/values/strings.xml app/src/main/res/values/colors.xml \
  app/src/main/java/com/nuvio/tv/ui/screens/settings/LicensesAttributionsScreen.kt \
  app/src/main/java/com/nuvio/tv/ui/theme/ThemeColors.kt \
  app/src/main/java/com/nuvio/tv/domain/model/ThemeAccess.kt \
  app/src/main/java/com/nuvio/tv/ui/theme/Theme.kt app/src/main/java/com/nuvio/tv/MainActivity.kt \
  app/src/main/java/com/nuvio/tv/ui/screens/settings/ThemeSettingsViewModel.kt \
  app/src/main/java/com/nuvio/tv/ui/screens/profile/ProfileSelectionViewModel.kt \
  app/src/test/java/com/nuvio/tv/domain/model/ThemeAccessTest.kt \
  app/src/test/java/com/nuvio/tv/ui/theme/KestrelPaletteTest.kt README.md \
  assets app/src/main/res
git commit -m "feat(branding): apply KestrelTV branding adapted for TV"
```

Nota: `git add app/src/main/res` include solo file tracciati/modificati; controllare `git status --short` prima del commit e non aggiungere artefatti di build.

---

### Task 6: Gate di review finale

**Files:**
- Nessuna modifica di codice; verifica dell'intero branch foundation.

- [ ] **Step 1: Verificare working tree e diff**

Run:

```bash
git status --porcelain
git diff --check
git log --oneline 4cb3e3492a1e17a911702e74926bedecd593edea..HEAD
```

Expected: `git status --porcelain` vuoto, `git diff --check` vuoto, commit dedicati per task.

- [ ] **Step 2: Eseguire suite completa e test Python**

Run:

```bash
./gradlew :app:testFullDebugUnitTest --rerun-tasks --console=plain
PYTHONPATH=scripts python -B -m unittest discover -s scripts/tests -v
```

Expected: **2.554 test** (2.546 baseline + 8 nuovi), **0 failure**, **1 skipped** (AFR live esistente); Python 21 + test branding nuovi verdi.

- [ ] **Step 3: Revisione indipendente (review gate)**

Un reviewer separato verifica:

- nessun segreto, chiave mobile, endpoint/credenziale Nuvio aggiunto; nessun `local.properties` tracciato;
- namespace `com.nuvio.tv`, classi JNI/AAR e Media3 `1.8.0` invariati;
- nessun nuovo skip/`@Ignore`; `LocalhostZeroCopyDataSourceTest` verde in loop; `TraktAuthServiceTest` verde senza credenziali;
- updater fail-closed: nessuna chiamata API/scheduling/install con canale non autorizzato; solo `ErsiZyka/KestrelTV` con `UPDATE_CHANNEL_AUTHORIZED=true`;
- branding Kestrel + attribuzione Nuvio TV, asset/colori coerenti, licenza OFL presente;
- nessun push/pubblicazione; nessuna modifica a `NuvioTV`/`KestrelTV-baseline`.

Solo dopo esito positivo il branch `kestrel/main` è pronto per la Fase 1 della roadmap.
