package com.nuvio.tv.updater

import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class ApkDownloaderIsolationTest {
    @Test
    fun `unauthorized downloader performs no network call and leaves files untouched`() =
        runTest {
            val client = mockk<OkHttpClient>()
            val downloader =
                ApkDownloader(
                    okHttpClient = client,
                    updateChannelAuthorization =
                        UpdateChannelAuthorization(
                            owner = "NuvioMedia",
                            repo = "NuvioTV",
                            channelAuthorized = true,
                            signerSha256 = "d".repeat(64),
                            isDebugBuild = false,
                            featureEnabled = true,
                        ),
                )
            val destination = Files.createTempFile("kestrel-update", ".apk").toFile()
            try {
                destination.writeText("existing")
                val result =
                    downloader.download(
                        url = "https://github.com/ErsiZyka/KestrelTV/releases/download/1.2.0/app-universal.apk",
                        destinationFile = destination,
                        onProgress = { _, _ -> },
                    )

                assertTrue(result.isFailure)
                assertTrue(result.exceptionOrNull() is NoAuthorizedUpdateChannelException)
                assertTrue(destination.exists())
                assertEquals("existing", destination.readText())
                verify(exactly = 0) { client.newCall(any()) }
            } finally {
                destination.delete()
            }
        }
}
