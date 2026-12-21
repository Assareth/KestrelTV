package com.nuvio.tv.updater

import io.mockk.mockk
import io.mockk.verify
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.buffer
import okio.source
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkDownloaderIsolationTest {
    private val tempDir: File = Files.createTempDirectory("kestrel-downloader-test").toFile()

    private val authorizedAuth = UpdateChannelAuthorization(
        owner = "Assareth",
        repo = "KestrelTV",
        channelAuthorized = true,
        signerSha256 = "d".repeat(64),
        isDebugBuild = false,
        featureEnabled = true,
    )

    private val validUrl = "https://github.com/Assareth/KestrelTV/releases/download/1.2.0/KestrelTV.apk"

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `unauthorized downloader performs no network call and leaves files untouched`() =
        runTest {
            val client = mockk<OkHttpClient>()
            val downloader = ApkDownloader(
                okHttpClient = client,
                updateChannelAuthorization = UpdateChannelAuthorization(
                    owner = "NuvioMedia",
                    repo = "NuvioTV",
                    channelAuthorized = true,
                    signerSha256 = "d".repeat(64),
                    isDebugBuild = false,
                    featureEnabled = true,
                ),
            )
            val destination = File(tempDir, "KestrelTV.apk")
            destination.writeText("existing")

            val result = downloader.download(
                url = validUrl,
                destinationFile = destination,
                onProgress = { _, _ -> },
            )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is NoAuthorizedUpdateChannelException)
            assertTrue(destination.exists())
            assertEquals("existing", destination.readText())
            verify(exactly = 0) { client.newCall(any()) }
        }

    @Test
    fun `disallowed URL host is rejected before any network call`() =
        runTest {
            val client = mockk<OkHttpClient>()
            val downloader = ApkDownloader(
                okHttpClient = client,
                updateChannelAuthorization = authorizedAuth,
                availableBytesProvider = { Long.MAX_VALUE },
            )
            val destination = File(tempDir, "KestrelTV.apk")

            val result = downloader.download(
                url = "https://evil.example.com/KestrelTV.apk",
                destinationFile = destination,
                onProgress = { _, _ -> },
            )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is SecurityException)
            verify(exactly = 0) { client.newCall(any()) }
        }

    @Test
    fun `streams download with progress verifies sha256 and writes atomically`() =
        runTest {
            val payload = ByteArray(20_000) { (it % 251).toByte() }
            val expectedHash = sha256Hex(payload)
            val client = clientReturning(payload)
            val downloader = ApkDownloader(
                okHttpClient = client,
                updateChannelAuthorization = authorizedAuth,
                availableBytesProvider = { Long.MAX_VALUE },
            )
            val destination = File(tempDir, "KestrelTV.apk")
            val partFile = File(tempDir, "KestrelTV.apk.part")
            val progressEvents = mutableListOf<Pair<Long, Long?>>()

            val result = downloader.download(
                url = validUrl,
                destinationFile = destination,
                expectedSizeBytes = payload.size.toLong(),
                expectedSha256 = expectedHash,
                onProgress = { downloaded, total -> progressEvents.add(downloaded to total) },
            )

            assertTrue(result.isSuccess)
            assertArrayEquals(payload, destination.readBytes())
            assertFalse(partFile.exists())
            assertTrue(progressEvents.isNotEmpty())
            assertEquals(payload.size.toLong(), progressEvents.last().first)
            assertEquals(payload.size.toLong(), progressEvents.last().second)
        }

    @Test
    fun `sha256 mismatch fails and cleans up part file`() =
        runTest {
            val payload = "hello kestrel".toByteArray()
            val client = clientReturning(payload)
            val downloader = ApkDownloader(
                okHttpClient = client,
                updateChannelAuthorization = authorizedAuth,
                availableBytesProvider = { Long.MAX_VALUE },
            )
            val destination = File(tempDir, "KestrelTV.apk")
            val partFile = File(tempDir, "KestrelTV.apk.part")

            val result = downloader.download(
                url = validUrl,
                destinationFile = destination,
                expectedSizeBytes = payload.size.toLong(),
                expectedSha256 = "0".repeat(64),
                onProgress = { _, _ -> },
            )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is SecurityException)
            assertFalse(destination.exists())
            assertFalse(partFile.exists())
        }

    @Test
    fun `insufficient storage throws InsufficientStorageException without writing files`() =
        runTest {
            val client = mockk<OkHttpClient>()
            val downloader = ApkDownloader(
                okHttpClient = client,
                updateChannelAuthorization = authorizedAuth,
                availableBytesProvider = { 1024L },
            )
            val destination = File(tempDir, "KestrelTV.apk")

            val result = downloader.download(
                url = validUrl,
                destinationFile = destination,
                expectedSizeBytes = 10_000L,
                onProgress = { _, _ -> },
            )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is InsufficientStorageException)
            assertFalse(destination.exists())
            verify(exactly = 0) { client.newCall(any()) }
        }

    @Test
    fun `http 500 offline io error and interrupted stream fail and clean part file`() =
        runTest {
            val downloader = ApkDownloader(
                okHttpClient = OkHttpClient.Builder()
                    .followRedirects(false)
                    .addInterceptor { chain ->
                        Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(500)
                            .message("Server Error")
                            .body("boom".toResponseBody(null))
                            .build()
                    }
                    .build(),
                updateChannelAuthorization = authorizedAuth,
                availableBytesProvider = { Long.MAX_VALUE },
            )
            val destination = File(tempDir, "KestrelTV.apk")
            val partFile = File(tempDir, "KestrelTV.apk.part")

            val httpResult = downloader.download(validUrl, destination) { _, _ -> }
            assertTrue(httpResult.isFailure)
            assertFalse(partFile.exists())

            val offlineDownloader = ApkDownloader(
                okHttpClient = OkHttpClient.Builder()
                    .followRedirects(false)
                    .addInterceptor { throw IOException("No network") }
                    .build(),
                updateChannelAuthorization = authorizedAuth,
                availableBytesProvider = { Long.MAX_VALUE },
            )
            val offlineResult = offlineDownloader.download(validUrl, destination) { _, _ -> }
            assertTrue(offlineResult.isFailure)
            assertFalse(partFile.exists())

            val interruptedDownloader = ApkDownloader(
                okHttpClient = OkHttpClient.Builder()
                    .followRedirects(false)
                    .addInterceptor { chain ->
                        val failingBody = object : ResponseBody() {
                            override fun contentType(): MediaType? = null
                            override fun contentLength(): Long = 1024L
                            override fun source(): BufferedSource = object : okio.Source {
                                private var sentChunk = false
                                override fun read(sink: Buffer, byteCount: Long): Long {
                                    if (!sentChunk) {
                                        sentChunk = true
                                        val bytes = ByteArray(64) { 1 }
                                        sink.write(bytes)
                                        return bytes.size.toLong()
                                    }
                                    throw IOException("Connection reset")
                                }
                                override fun timeout() = okio.Timeout.NONE
                                override fun close() = Unit
                            }.buffer()
                        }
                        Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(failingBody)
                            .build()
                    }
                    .build(),
                updateChannelAuthorization = authorizedAuth,
                availableBytesProvider = { Long.MAX_VALUE },
            )
            val interruptedResult = interruptedDownloader.download(validUrl, destination) { _, _ -> }
            assertTrue(interruptedResult.isFailure)
            assertTrue(interruptedResult.exceptionOrNull() is IOException)
            assertFalse(destination.exists())
            assertFalse(partFile.exists())
        }

    @Test
    fun `cancelling coroutine cleans part file and rethrows CancellationException`() =
        runTest {
            val payload = ByteArray(32_768) { 7 }
            val downloader = ApkDownloader(
                okHttpClient = clientReturning(payload),
                updateChannelAuthorization = authorizedAuth,
                availableBytesProvider = { Long.MAX_VALUE },
            )
            val destination = File(tempDir, "KestrelTV.apk")
            val partFile = File(tempDir, "KestrelTV.apk.part")
            var thrown: Throwable? = null
            var job: Job? = null

            job = launch {
                try {
                    downloader.download(
                        url = validUrl,
                        destinationFile = destination,
                        expectedSizeBytes = payload.size.toLong(),
                        onProgress = { _, _ -> job?.cancel() },
                    )
                } catch (e: CancellationException) {
                    thrown = e
                    throw e
                }
            }
            job.join()

            assertTrue(thrown is CancellationException)
            assertFalse(destination.exists())
            assertFalse(partFile.exists())
        }

    private fun clientReturning(bytes: ByteArray): OkHttpClient =
        OkHttpClient.Builder()
            .followRedirects(false)
            .addInterceptor { chain ->
                val body = object : ResponseBody() {
                    override fun contentType(): MediaType? = null
                    override fun contentLength(): Long = bytes.size.toLong()
                    override fun source(): BufferedSource = bytes.inputStream().source().buffer()
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body)
                    .build()
            }
            .build()

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
