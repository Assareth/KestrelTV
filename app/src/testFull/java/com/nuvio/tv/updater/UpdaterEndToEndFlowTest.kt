package com.nuvio.tv.updater

import android.app.job.JobScheduler
import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.MainDispatcherRule
import com.nuvio.tv.data.remote.api.GitHubReleaseApi
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

/**
 * Isolated end-to-end updater pipeline test exercising the real flow through [UpdateViewModel]:
 * GitHub API release discovery -> ABI selection -> SHA256SUMS.txt fetch -> streaming HTTP download
 * with progress -> SHA-256 verification -> install handoff -> post-restart cleanup.
 *
 * Uses a real local TCP loopback HTTP/1.1 server (127.0.0.1:0) and an OkHttp interceptor that
 * transparently redirects allowlisted GitHub HTTPS URLs to the test server without modifying
 * production host allowlisting rules.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdaterEndToEndFlowTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private lateinit var tempDir: File
    private lateinit var serverSocket: ServerSocket
    private val serverExecutor = Executors.newCachedThreadPool()
    private lateinit var serverBaseUrl: String
    private lateinit var armv7Payload: ByteArray
    private lateinit var armv7Sha256: String
    private lateinit var universalPayload: ByteArray
    private lateinit var universalSha256: String
    private lateinit var checksumsBody: String

    @Volatile
    private var serverRunning = false

    @Volatile
    private var serveCorruptedApk = false

    private val createdViewModels = mutableListOf<UpdateViewModel>()

    private val auth = UpdateChannelAuthorization(
        owner = "Assareth",
        repo = "KestrelTV",
        channelAuthorized = true,
        signerSha256 = "a031ce713f34d7268e5fc8bfb59fb469de0b4d23657ed18311cdf8e2c9d10149",
        isDebugBuild = true,
        featureEnabled = true
    )

    private lateinit var context: Context
    private lateinit var preferences: UpdatePreferences
    private lateinit var downloadedUpdateFlow: MutableStateFlow<Pair<String, String>?>
    private lateinit var lastCheckFlow: MutableStateFlow<Long>
    private lateinit var ignoredTagFlow: MutableStateFlow<String?>

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("kestrel-updater-e2e").toFile()

        // ~96 KB payload so streaming download produces multiple progress updates.
        armv7Payload = ByteArray(96 * 1024) { idx -> (idx * 31 + 7).toByte() }
        armv7Sha256 = sha256Hex(armv7Payload)
        universalPayload = ByteArray(160 * 1024) { idx -> (idx * 17 + 3).toByte() }
        universalSha256 = sha256Hex(universalPayload)

        checksumsBody = buildString {
            appendLine("$armv7Sha256  KestrelTV-armeabi-v7a.apk")
            appendLine("$universalSha256  KestrelTV.apk")
        }

        serveCorruptedApk = false
        startLocalHttpServer()

        mockkObject(ApkInstaller)
        every { ApkInstaller.canRequestPackageInstalls(any()) } returns false
        every { ApkInstaller.install(any(), any(), any(), any()) } returns Unit

        val packageManager = mockk<PackageManager>(relaxed = true) {
            every { canRequestPackageInstalls() } returns false
        }
        val scheduler = mockk<JobScheduler>(relaxed = true)
        context = mockk(relaxed = true) {
            every { filesDir } returns tempDir
            every { getSystemService(Context.JOB_SCHEDULER_SERVICE) } returns scheduler
            every { getPackageManager() } returns packageManager
            every { getString(any()) } returns "msg"
        }

        downloadedUpdateFlow = MutableStateFlow(null)
        lastCheckFlow = MutableStateFlow(System.currentTimeMillis())
        ignoredTagFlow = MutableStateFlow(null)

        preferences = mockk(relaxed = true) {
            every { updateBannerEnabled } returns MutableStateFlow(true)
            every { autoInstallEnabled } returns MutableStateFlow(false)
            every { autoInstallNoticeEnabled } returns MutableStateFlow(true)
            every { lastCheckAtMs } returns lastCheckFlow
            every { ignoredTag } returns ignoredTagFlow
            every { autoInstalledTag } returns MutableStateFlow(null)
            every { downloadedUpdate } returns downloadedUpdateFlow
        }
        coEvery { preferences.getOrInitializeUpdateChannel() } returns UpdateChannel.STABLE
        coEvery { preferences.setLastCheckAtMs(any()) } coAnswers {
            lastCheckFlow.value = firstArg()
        }
        coEvery { preferences.setDownloadedUpdate(any(), any()) } coAnswers {
            val tag = firstArg<String?>()
            val path = secondArg<String?>()
            downloadedUpdateFlow.value = if (tag != null && path != null) tag to path else null
        }
        coEvery { preferences.setIgnoredTag(any()) } coAnswers {
            ignoredTagFlow.value = firstArg()
        }
    }

    @After
    fun tearDown() {
        createdViewModels.forEach { it.viewModelScope.cancel() }
        createdViewModels.clear()
        unmockkObject(ApkInstaller)
        serverRunning = false
        runCatching { serverSocket.close() }
        serverExecutor.shutdownNow()
        tempDir.deleteRecursively()
    }

    private fun startLocalHttpServer() {
        serverSocket = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
        serverBaseUrl = "http://127.0.0.1:${serverSocket.localPort}"
        serverRunning = true
        serverExecutor.submit {
            while (serverRunning) {
                val client = try {
                    serverSocket.accept()
                } catch (_: SocketException) {
                    break
                }
                serverExecutor.submit {
                    client.use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1))
                        val requestLine = reader.readLine() ?: return@use
                        // Drain headers
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val path = requestLine.split(" ").getOrNull(1)?.substringBefore("?") ?: "/"
                        val out = socket.getOutputStream()
                        when (path) {
                            "/repos/Assareth/KestrelTV/releases/latest" -> {
                                val json = """
                                    {
                                      "tag_name": "99.0.0",
                                      "name": "KestrelTV 99.0.0",
                                      "body": "E2E test changelog\nversionCode: ${BuildConfig.VERSION_CODE + 10}",
                                      "html_url": "https://github.com/Assareth/KestrelTV/releases/tag/99.0.0",
                                      "draft": false,
                                      "prerelease": false,
                                      "assets": [
                                        {
                                          "name": "KestrelTV.apk",
                                          "browser_download_url": "https://github.com/Assareth/KestrelTV/releases/download/99.0.0/KestrelTV.apk",
                                          "size": ${universalPayload.size}
                                        },
                                        {
                                          "name": "KestrelTV-armeabi-v7a.apk",
                                          "browser_download_url": "https://github.com/Assareth/KestrelTV/releases/download/99.0.0/KestrelTV-armeabi-v7a.apk",
                                          "size": ${armv7Payload.size}
                                        },
                                        {
                                          "name": "SHA256SUMS.txt",
                                          "browser_download_url": "https://github.com/Assareth/KestrelTV/releases/download/99.0.0/SHA256SUMS.txt",
                                          "size": ${checksumsBody.toByteArray(Charsets.UTF_8).size}
                                        }
                                      ]
                                    }
                                """.trimIndent().toByteArray(Charsets.UTF_8)
                                writeResponse(out, 200, "application/json", json, chunkedStream = false)
                            }
                            "/Assareth/KestrelTV/releases/download/99.0.0/KestrelTV-armeabi-v7a.apk" -> {
                                val bytes = if (serveCorruptedApk) {
                                    armv7Payload.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 0xFF).toByte() }
                                } else {
                                    armv7Payload
                                }
                                writeResponse(out, 200, "application/vnd.android.package-archive", bytes, chunkedStream = true)
                            }
                            "/Assareth/KestrelTV/releases/download/99.0.0/SHA256SUMS.txt" -> {
                                writeResponse(out, 200, "text/plain", checksumsBody.toByteArray(Charsets.UTF_8), chunkedStream = false)
                            }
                            else -> {
                                writeResponse(out, 404, "text/plain", "Not Found".toByteArray(Charsets.UTF_8), chunkedStream = false)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun writeResponse(
        out: java.io.OutputStream,
        status: Int,
        contentType: String,
        body: ByteArray,
        chunkedStream: Boolean
    ) {
        val reason = if (status == 200) "OK" else "Not Found"
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        if (chunkedStream) {
            val chunkSize = 8 * 1024
            var offset = 0
            while (offset < body.size) {
                val len = minOf(chunkSize, body.size - offset)
                out.write(body, offset, len)
                out.flush()
                offset += len
            }
        } else {
            out.write(body)
            out.flush()
        }
    }

    private fun buildLocalBridgeClient(): OkHttpClient =
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val req = chain.request()
                val rewrittenUrl = "$serverBaseUrl${req.url.encodedPath}"
                chain.proceed(req.newBuilder().url(rewrittenUrl).build())
            }
            .build()

    private fun buildHarness(): Pair<UpdateViewModel, UpdateDownloadStore> {
        val localClient = buildLocalBridgeClient()
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val api = Retrofit.Builder()
            .baseUrl("$serverBaseUrl/")
            .client(localClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubReleaseApi::class.java)

        val repository = UpdateRepository(
            gitHubReleaseApi = api,
            updateChannelAuthorization = auth,
            okHttpClient = localClient
        ).apply {
            supportedAbisProvider = { listOf("armeabi-v7a") }
        }

        val downloader = ApkDownloader(
            okHttpClient = localClient,
            updateChannelAuthorization = auth,
            availableBytesProvider = { 500L * 1024L * 1024L }
        )

        val downloadStore = UpdateDownloadStore(
            context = context,
            updatePreferences = preferences,
            apkDownloader = downloader,
            updateChannelAuthorization = auth
        ).apply {
            // Byte payload is synthetic; checksum verification is already enforced by ApkDownloader.
            apkVerifier = { file, expectedSha ->
                if (expectedSha != null && !sha256Hex(file.readBytes()).equals(expectedSha, ignoreCase = true)) {
                    ApkVerificationResult.Invalid("SHA-256 mismatch")
                } else {
                    ApkVerificationResult.Valid
                }
            }
        }

        val viewModel = UpdateViewModel(
            context = context,
            updateRepository = repository,
            updatePreferences = preferences,
            downloadStore = downloadStore,
            updateChannelAuthorization = auth
        ).also(createdViewModels::add)

        return viewModel to downloadStore
    }

    @Test
    fun `full e2e flow selects armeabi-v7a apk streams progress verifies sha256 hands off install and cleans up`() =
        runTest {
            val (viewModel, downloadStore) = buildHarness()
            runCurrent()

            // 1. Trigger manual check from UI state (bypasses 12h cache).
            viewModel.checkForUpdates(force = true, showNoUpdateFeedback = true)
            awaitCondition {
                mainDispatcher.dispatcher.scheduler.runCurrent()
                !viewModel.uiState.value.isChecking && viewModel.uiState.value.isUpdateAvailable
            }

            val detected = viewModel.uiState.value.update
            assertNotNull(detected)
            assertEquals("99.0.0", detected?.tag)
            assertEquals("KestrelTV-armeabi-v7a.apk", detected?.assetName)
            assertEquals(armv7Payload.size.toLong(), detected?.assetSizeBytes)
            assertEquals((BuildConfig.VERSION_CODE + 10).toLong(), detected?.versionCode)
            assertEquals(armv7Sha256, detected?.expectedSha256)
            assertTrue(detected?.notes?.contains("E2E test changelog") == true)
            assertTrue(viewModel.uiState.value.showBanner)

            // 2. Capture progress updates emitted during real streaming HTTP download.
            val observedProgress = CopyOnWriteArrayList<Float>()
            val observerThread = Thread {
                var last = -1f
                while (!Thread.currentThread().isInterrupted) {
                    val p = viewModel.uiState.value.downloadProgress
                    if (p != null && p != last) {
                        observedProgress.add(p)
                        last = p
                    }
                    Thread.yield()
                }
            }.apply { start() }

            viewModel.downloadUpdate()
            awaitCondition {
                mainDispatcher.dispatcher.scheduler.runCurrent()
                !viewModel.uiState.value.isDownloading && viewModel.uiState.value.downloadedApkPath != null
            }
            observerThread.interrupt()
            observerThread.join(1000)

            val downloadedPath = viewModel.uiState.value.downloadedApkPath
            assertNotNull(downloadedPath)
            val downloadedFile = File(downloadedPath!!)
            assertTrue(downloadedFile.exists())
            assertEquals(armv7Payload.size.toLong(), downloadedFile.length())
            assertEquals(armv7Sha256, sha256Hex(downloadedFile.readBytes()))
            assertEquals("99.0.0" to downloadedFile.absolutePath, downloadedUpdateFlow.value)
            assertTrue(
                "Expected at least one progress sample (observed=$observedProgress)",
                observedProgress.isNotEmpty()
            )
            // 3. Install handoff checks unknown-sources permission and surfaces dialog when missing.
            assertTrue(viewModel.uiState.value.showUnknownSourcesDialog)
            assertNull(viewModel.uiState.value.errorMessage)
            verify(exactly = 0) { ApkInstaller.install(any(), any(), any(), any()) }

            // 3b. Once permission is granted, retrying install invokes PackageInstaller handoff.
            every { ApkInstaller.canRequestPackageInstalls(any()) } returns true
            viewModel.installUpdateOrRequestPermission()
            awaitCondition { !viewModel.uiState.value.showUnknownSourcesDialog }
            verify(timeout = 2000, exactly = 1) {
                ApkInstaller.install(context, downloadedFile, background = false, withDexMetadata = true)
            }

            // 4. Simulate post-restart cleanup when the version is already installed.
            downloadedUpdateFlow.value = BuildConfig.VERSION_NAME to downloadedFile.absolutePath
            downloadStore.clearIfInstalled()
            assertFalse(downloadedFile.exists())
            assertNull(downloadedUpdateFlow.value)
        }

    @Test
    fun `full e2e flow rejects corrupted apk deletes partial file and never hands off install`() =
        runTest {
            serveCorruptedApk = true
            val (viewModel, downloadStore) = buildHarness()
            runCurrent()

            viewModel.checkForUpdates(force = true, showNoUpdateFeedback = true)
            awaitCondition {
                mainDispatcher.dispatcher.scheduler.runCurrent()
                !viewModel.uiState.value.isChecking && viewModel.uiState.value.isUpdateAvailable
            }

            viewModel.downloadUpdate()
            awaitCondition {
                mainDispatcher.dispatcher.scheduler.runCurrent()
                !viewModel.uiState.value.isDownloading && viewModel.uiState.value.errorMessage != null
            }

            val state = viewModel.uiState.value
            assertNull(state.downloadedApkPath)
            assertFalse(state.showUnknownSourcesDialog)
            assertTrue(state.showBanner)
            assertNotNull(state.errorMessage)
            assertNull(downloadedUpdateFlow.value)
            verify(exactly = 0) { ApkInstaller.install(any(), any(), any(), any()) }
            val leftover = downloadStore.updatesDir.listFiles().orEmpty()
            assertTrue("Expected no leftover APK/part files, found: ${leftover.map { it.name }}", leftover.isEmpty())
        }

    private fun awaitCondition(timeoutMs: Long = 10_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(10)
        }
        assertTrue("Timed out waiting for condition after ${timeoutMs}ms", predicate())
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
