package com.nuvio.tv.updater

import android.content.Context
import com.nuvio.tv.updater.model.AppUpdate
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDownloadStoreIsolationTest {
    private val context = mockk<Context>(relaxed = true)
    private val preferences = mockk<UpdatePreferences>(relaxed = true)
    private val downloader = mockk<ApkDownloader>(relaxed = true)
    private val authorization =
        UpdateChannelAuthorization(
            owner = "NuvioMedia",
            repo = "NuvioTV",
            channelAuthorized = true,
            signerSha256 = "c".repeat(64),
            isDebugBuild = false,
            featureEnabled = true,
        )
    private val store = UpdateDownloadStore(context, preferences, downloader, authorization)
    private val update =
        AppUpdate(
            tag = "1.2.0",
            title = "1.2.0",
            notes = "",
            releaseUrl = null,
            assetName = "app-universal.apk",
            assetUrl = "https://github.com/ErsiZyka/KestrelTV/releases/download/1.2.0/app-universal.apk",
            assetSizeBytes = 10L,
        )

    @Test
    fun `unauthorized store neither reuses cached apk nor downloads`() =
        runTest {
            assertNull(store.downloadedFileFor(update))
            assertNull(store.pendingInstall())

            val result = store.download(update)

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is NoAuthorizedUpdateChannelException)
            coVerify(exactly = 0) { downloader.download(any(), any(), any()) }
        }
}
