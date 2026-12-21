package com.nuvio.tv.updater

import android.content.Context
import com.nuvio.tv.updater.model.AppUpdate
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDownloadStoreIsolationTest {
    private val tempFilesDir: File = Files.createTempDirectory("kestrel-store-test").toFile()
    private val updatesDir: File get() = File(tempFilesDir, "updates")

    private val context = mockk<Context>(relaxed = true) {
        every { filesDir } returns tempFilesDir
    }
    private val preferences = mockk<UpdatePreferences>(relaxed = true) {
        every { downloadedUpdate } returns flowOf(null)
    }
    private val downloader = mockk<ApkDownloader>(relaxed = true)

    private val authorizedAuth = UpdateChannelAuthorization(
        owner = "Assareth",
        repo = "KestrelTV",
        channelAuthorized = true,
        signerSha256 = "c".repeat(64),
        isDebugBuild = false,
        featureEnabled = true,
    )
    private val unauthorizedAuth = UpdateChannelAuthorization(
        owner = "NuvioMedia",
        repo = "NuvioTV",
        channelAuthorized = true,
        signerSha256 = "c".repeat(64),
        isDebugBuild = false,
        featureEnabled = true,
    )

    private val update = AppUpdate(
        tag = "99.0.0",
        title = "99.0.0",
        notes = "",
        releaseUrl = null,
        assetName = "KestrelTV.apk",
        assetUrl = "https://github.com/Assareth/KestrelTV/releases/download/99.0.0/KestrelTV.apk",
        assetSizeBytes = 5L,
        versionCode = 9999L,
        expectedSha256 = "a".repeat(64),
    )

    @After
    fun tearDown() {
        tempFilesDir.deleteRecursively()
    }

    @Test
    fun `unauthorized store neither reuses cached apk nor downloads`() =
        runTest {
            val store = UpdateDownloadStore(context, preferences, downloader, unauthorizedAuth)

            assertNull(store.downloadedFileFor(update))
            assertNull(store.pendingInstall())

            val result = store.download(update)

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is NoAuthorizedUpdateChannelException)
            coVerify(exactly = 0) { downloader.download(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `clear deletes updates directory and resets downloaded preference`() =
        runTest {
            updatesDir.mkdirs()
            val apk = File(updatesDir, "KestrelTV.apk").apply { writeText("12345") }
            val store = UpdateDownloadStore(context, preferences, downloader, authorizedAuth)

            store.clear()

            assertFalse(apk.exists())
            assertFalse(updatesDir.exists())
            coVerify(exactly = 1) { preferences.setDownloadedUpdate(null, null) }
        }

    @Test
    fun `download verifies apk and persists when valid`() =
        runTest {
            updatesDir.mkdirs()
            val dest = File(updatesDir, "KestrelTV.apk")
            coEvery {
                downloader.download(
                    url = update.assetUrl,
                    destinationFile = dest,
                    expectedSizeBytes = update.assetSizeBytes,
                    expectedSha256 = update.expectedSha256,
                    onProgress = any()
                )
            } coAnswers {
                dest.writeText("12345")
                Result.success(dest)
            }

            var verifiedFile: File? = null
            var verifiedSha: String? = null
            val store = UpdateDownloadStore(context, preferences, downloader, authorizedAuth).apply {
                apkVerifier = { file, sha ->
                    verifiedFile = file
                    verifiedSha = sha
                    ApkVerificationResult.Valid
                }
            }

            val result = store.download(update)

            assertTrue(result.isSuccess)
            assertEquals(dest, result.getOrThrow())
            assertEquals(dest, verifiedFile)
            assertEquals(update.expectedSha256, verifiedSha)
            coVerify(exactly = 1) { preferences.setDownloadedUpdate(update.tag, dest.absolutePath) }
        }

    @Test
    fun `download deletes apk and fails with InvalidApkException when verification fails`() =
        runTest {
            val reasons = listOf(
                "APK package name mismatch",
                "APK version code (1000) is not newer than installed (1081)",
                "APK signer does not match installed app signer",
            )
            reasons.forEach { reason ->
                updatesDir.mkdirs()
                val dest = File(updatesDir, "KestrelTV.apk")
                val localPrefs = mockk<UpdatePreferences>(relaxed = true) {
                    every { downloadedUpdate } returns flowOf(null)
                }
                coEvery {
                    downloader.download(any(), any(), any(), any(), any())
                } coAnswers {
                    dest.writeText("12345")
                    Result.success(dest)
                }

                val store = UpdateDownloadStore(context, localPrefs, downloader, authorizedAuth).apply {
                    apkVerifier = { _, _ -> ApkVerificationResult.Invalid(reason) }
                }

                val result = store.download(update)

                assertTrue(result.isFailure)
                assertTrue(result.exceptionOrNull() is InvalidApkException)
                assertEquals(reason, result.exceptionOrNull()?.message)
                assertFalse("expected invalid apk to be deleted for $reason", dest.exists())
                coVerify(exactly = 0) { localPrefs.setDownloadedUpdate(any(), any()) }
            }
        }

    @Test
    fun `downloadedFileFor verifies cached apk and deletes it on failure`() =
        runTest {
            updatesDir.mkdirs()
            val cached = File(updatesDir, "KestrelTV.apk").apply { writeText("12345") }
            val localPrefs = mockk<UpdatePreferences>(relaxed = true) {
                every { downloadedUpdate } returns flowOf(update.tag to cached.absolutePath)
            }
            val store = UpdateDownloadStore(context, localPrefs, downloader, authorizedAuth).apply {
                apkVerifier = { _, _ -> ApkVerificationResult.Invalid("wrong signer") }
            }

            assertNull(store.downloadedFileFor(update))
            assertFalse(cached.exists())
            coVerify(exactly = 1) { localPrefs.setDownloadedUpdate(null, null) }
        }

    @Test
    fun `pendingInstall verifies cached apk and returns tag and file only when valid`() =
        runTest {
            updatesDir.mkdirs()
            val cached = File(updatesDir, "KestrelTV.apk").apply { writeText("12345") }
            val localPrefs = mockk<UpdatePreferences>(relaxed = true) {
                every { downloadedUpdate } returns flowOf("99.0.0" to cached.absolutePath)
            }

            val validStore = UpdateDownloadStore(context, localPrefs, downloader, authorizedAuth).apply {
                apkVerifier = { _, _ -> ApkVerificationResult.Valid }
            }
            val pending = validStore.pendingInstall()
            assertEquals("99.0.0", pending?.first)
            assertEquals(cached, pending?.second)
            assertTrue(cached.exists())

            val invalidStore = UpdateDownloadStore(context, localPrefs, downloader, authorizedAuth).apply {
                apkVerifier = { _, _ -> ApkVerificationResult.Invalid("downgrade versionCode") }
            }
            assertNull(invalidStore.pendingInstall())
            assertFalse(cached.exists())
            coVerify(exactly = 1) { localPrefs.setDownloadedUpdate(null, null) }
        }

    @Test
    fun `clearPartFiles removes only part files and preserves completed apks`() {
        updatesDir.mkdirs()
        val partA = File(updatesDir, "KestrelTV.apk.part").apply { writeText("partial") }
        val partB = File(updatesDir, "other.part").apply { writeText("partial") }
        val apk = File(updatesDir, "KestrelTV.apk").apply { writeText("complete") }
        val store = UpdateDownloadStore(context, preferences, downloader, authorizedAuth)

        store.clearPartFiles()

        assertFalse(partA.exists())
        assertFalse(partB.exists())
        assertTrue(apk.exists())
    }
}
