package com.nuvio.tv.updater

import android.app.job.JobScheduler
import android.content.Context
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.MainDispatcherRule
import com.nuvio.tv.updater.model.AppUpdate
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateViewModelIsolationTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val scheduler = mockk<JobScheduler>(relaxed = true)
    private val context =
        mockk<Context>(relaxed = true) {
            every { getSystemService(Context.JOB_SCHEDULER_SERVICE) } returns scheduler
            every { getString(any()) } returns "msg"
        }
    private val repository = mockk<UpdateRepository>(relaxed = true)
    private val preferences = mockk<UpdatePreferences>(relaxed = true)
    private val downloadStore = mockk<UpdateDownloadStore>(relaxed = true)

    private val unauthorizedAuth =
        UpdateChannelAuthorization(
            owner = "NuvioMedia",
            repo = "NuvioTV",
            channelAuthorized = true,
            signerSha256 = "e".repeat(64),
            isDebugBuild = false,
            featureEnabled = true,
        )

    private val authorizedAuth =
        UpdateChannelAuthorization(
            owner = "Assareth",
            repo = "KestrelTV",
            channelAuthorized = true,
            signerSha256 = "",
            isDebugBuild = true,
            featureEnabled = true,
        )

    private fun stubPreferences(
        bannerEnabled: Boolean = true,
        channel: UpdateChannel = UpdateChannel.STABLE,
        lastCheckAtMs: Long = 0L,
    ) {
        every { preferences.updateBannerEnabled } returns flowOf(bannerEnabled)
        every { preferences.autoInstallEnabled } returns flowOf(false)
        every { preferences.autoInstallNoticeEnabled } returns flowOf(true)
        every { preferences.lastCheckAtMs } returns flowOf(lastCheckAtMs)
        every { preferences.ignoredTag } returns flowOf(null)
        every { preferences.autoInstalledTag } returns flowOf(null)
        every { preferences.downloadedUpdate } returns flowOf(null)
        coEvery { preferences.getOrInitializeUpdateChannel() } returns channel
    }

    private val createdViewModels = mutableListOf<UpdateViewModel>()

    @After
    fun tearDown() {
        createdViewModels.forEach { it.viewModelScope.cancel() }
        createdViewModels.clear()
    }

    private fun createViewModel(auth: UpdateChannelAuthorization = unauthorizedAuth) =
        UpdateViewModel(
            context = context,
            updateRepository = repository,
            updatePreferences = preferences,
            downloadStore = downloadStore,
            updateChannelAuthorization = auth,
        ).also(createdViewModels::add)

    @Test
    fun `unauthorized startup cancels jobs clears cache and never checks for updates`() =
        runTest {
            val viewModel = createViewModel(unauthorizedAuth)
            runCurrent()

            assertFalse(viewModel.uiState.value.updatesEnabled)
            coVerify(exactly = 1) { downloadStore.clear() }
            coVerify(exactly = 0) { repository.getLatestUpdate(any()) }
            coVerify(exactly = 0) { preferences.getOrInitializeUpdateChannel() }
            verify(atLeast = 1) { scheduler.cancel(10_020) }
            verify(atLeast = 1) { scheduler.cancel(10_021) }
            verify(atLeast = 1) { scheduler.cancel(10_022) }
            verify(exactly = 0) { scheduler.schedule(any()) }
        }

    @Test
    fun `unauthorized manual actions neither check download install nor touch preferences`() =
        runTest {
            val viewModel = createViewModel(unauthorizedAuth)
            runCurrent()

            viewModel.checkForUpdates(force = true, showNoUpdateFeedback = true)
            viewModel.setUpdateBannerEnabled(true)
            viewModel.setUpdateChannel(UpdateChannel.BETA)
            viewModel.setAutoInstallEnabled(true)
            viewModel.setAutoInstallNoticeEnabled(true)
            viewModel.downloadUpdate()
            viewModel.installUpdateOrRequestPermission()
            viewModel.openUnknownSourcesSettings()
            runCurrent()

            assertFalse(viewModel.uiState.value.updatesEnabled)
            coVerify(exactly = 0) { repository.getLatestUpdate(any()) }
            coVerify(exactly = 0) { preferences.getOrInitializeUpdateChannel() }
            coVerify(exactly = 0) { preferences.setUpdateChannel(any()) }
            coVerify(exactly = 0) { preferences.setUpdateBannerEnabled(any()) }
            coVerify(exactly = 0) { preferences.setAutoInstallEnabled(any()) }
            coVerify(exactly = 0) { preferences.setAutoInstallNoticeEnabled(any()) }
            coVerify(exactly = 0) { downloadStore.clearIfInstalled() }
            coVerify(exactly = 0) { downloadStore.download(any(), any()) }
            verify(exactly = 0) { context.startActivity(any()) }
            verify(exactly = 0) { scheduler.schedule(any()) }
        }

    @Test
    fun `authorized startup skips check when lastCheckAtMs is within 12 hour cache`() =
        runTest {
            val recentCheck = System.currentTimeMillis() - (UpdateViewModel.AUTO_CHECK_CACHE_MS / 2)
            stubPreferences(lastCheckAtMs = recentCheck)

            val viewModel = createViewModel(authorizedAuth)
            runCurrent()

            assertTrue(viewModel.uiState.value.updatesEnabled)
            coVerify(exactly = 0) { repository.getLatestUpdate(any()) }
            verify(atLeast = 1) { scheduler.cancel(10_020) }
            verify(atLeast = 1) { scheduler.cancel(10_021) }
            verify(atLeast = 1) { scheduler.cancel(10_022) }
            verify(exactly = 0) { scheduler.schedule(any()) }
        }

    @Test
    fun `authorized startup checks when lastCheckAtMs is stale or zero`() =
        runTest {
            val staleCheck = System.currentTimeMillis() - UpdateViewModel.AUTO_CHECK_CACHE_MS - 1_000L
            val update = AppUpdate(
                tag = BuildConfig.VERSION_NAME,
                title = BuildConfig.VERSION_NAME,
                notes = "",
                releaseUrl = null,
                assetName = "KestrelTV.apk",
                assetUrl = "https://github.com/Assareth/KestrelTV/releases/download/${BuildConfig.VERSION_NAME}/KestrelTV.apk",
                assetSizeBytes = 100L,
                versionCode = BuildConfig.VERSION_CODE.toLong() + 1L,
            )
            stubPreferences(lastCheckAtMs = staleCheck)
            coEvery { repository.getLatestUpdate(UpdateChannel.STABLE) } returns Result.success(update)
            coEvery { downloadStore.downloadedFileFor(update) } returns null

            val viewModel = createViewModel(authorizedAuth)
            runCurrent()

            coVerify(exactly = 1) { repository.getLatestUpdate(UpdateChannel.STABLE) }
            assertTrue(viewModel.uiState.value.isUpdateAvailable)
            assertEquals(update, viewModel.uiState.value.update)
            verify(exactly = 0) { scheduler.schedule(any()) }
        }

    @Test
    fun `manual forced check bypasses 12 hour cache and compares versionCode and versionName`() =
        runTest {
            val recentCheck = System.currentTimeMillis() - 1_000L
            val notNewerByCode = AppUpdate(
                tag = "99.0.0",
                title = "99.0.0",
                notes = "",
                releaseUrl = null,
                assetName = "KestrelTV.apk",
                assetUrl = "https://github.com/Assareth/KestrelTV/releases/download/99.0.0/KestrelTV.apk",
                assetSizeBytes = 100L,
                versionCode = BuildConfig.VERSION_CODE.toLong(),
            )
            stubPreferences(bannerEnabled = false, lastCheckAtMs = recentCheck)
            coEvery { repository.getLatestUpdate(UpdateChannel.STABLE) } returns Result.success(notNewerByCode)

            val viewModel = createViewModel(authorizedAuth)
            runCurrent()
            coVerify(exactly = 0) { repository.getLatestUpdate(any()) }

            viewModel.checkForUpdates(force = true, showNoUpdateFeedback = true)
            runCurrent()

            coVerify(exactly = 1) { repository.getLatestUpdate(UpdateChannel.STABLE) }
            assertFalse(viewModel.uiState.value.isUpdateAvailable)
            assertNull(viewModel.uiState.value.update)
            verify(exactly = 0) { scheduler.schedule(any()) }
        }

    @Test
    fun `authorized preference changes never schedule UpdateJobService`() =
        runTest {
            stubPreferences(bannerEnabled = true, lastCheckAtMs = System.currentTimeMillis())
            coEvery { repository.getLatestUpdate(any()) } returns
                Result.failure(NoEligibleUpdateException(UpdateChannel.STABLE))
            val viewModel = createViewModel(authorizedAuth)
            runCurrent()

            viewModel.setUpdateBannerEnabled(false)
            viewModel.setAutoInstallEnabled(true)
            viewModel.setUpdateChannel(UpdateChannel.BETA)
            runCurrent()

            verify(atLeast = 1) { scheduler.cancel(10_020) }
            verify(atLeast = 1) { scheduler.cancel(10_021) }
            verify(atLeast = 1) { scheduler.cancel(10_022) }
            verify(exactly = 0) { scheduler.schedule(any()) }
        }

    @Test
    fun `cancelDownload resets downloading state and cleans part files`() =
        runTest {
            val update = AppUpdate(
                tag = BuildConfig.VERSION_NAME,
                title = BuildConfig.VERSION_NAME,
                notes = "",
                releaseUrl = null,
                assetName = "KestrelTV.apk",
                assetUrl = "https://github.com/Assareth/KestrelTV/releases/download/${BuildConfig.VERSION_NAME}/KestrelTV.apk",
                assetSizeBytes = 100L,
                versionCode = BuildConfig.VERSION_CODE.toLong() + 1L,
            )
            stubPreferences(lastCheckAtMs = 0L)
            coEvery { repository.getLatestUpdate(UpdateChannel.STABLE) } returns Result.success(update)
            coEvery { downloadStore.downloadedFileFor(update) } returns null
            val neverEnding = CompletableDeferred<Result<File>>()
            coEvery { downloadStore.download(update, any()) } coAnswers { neverEnding.await() }

            val viewModel = createViewModel(authorizedAuth)
            runCurrent()

            viewModel.downloadUpdate()
            runCurrent()
            assertTrue(viewModel.uiState.value.isDownloading)

            viewModel.cancelDownload()
            runCurrent()

            assertFalse(viewModel.uiState.value.isDownloading)
            assertNull(viewModel.uiState.value.downloadProgress)
            coVerify(timeout = 2000, atLeast = 1) { downloadStore.clearPartFiles() }
        }
}
