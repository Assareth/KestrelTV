package com.nuvio.tv.updater

import android.app.job.JobScheduler
import android.content.Context
import com.nuvio.tv.MainDispatcherRule
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class UpdateViewModelIsolationTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val scheduler = mockk<JobScheduler>(relaxed = true)
    private val context =
        mockk<Context>(relaxed = true) {
            every { getSystemService(Context.JOB_SCHEDULER_SERVICE) } returns scheduler
        }
    private val repository = mockk<UpdateRepository>(relaxed = true)
    private val preferences = mockk<UpdatePreferences>(relaxed = true)
    private val downloadStore = mockk<UpdateDownloadStore>(relaxed = true)
    private val authorization =
        UpdateChannelAuthorization(
            owner = "NuvioMedia",
            repo = "NuvioTV",
            channelAuthorized = true,
            signerSha256 = "e".repeat(64),
            isDebugBuild = false,
            featureEnabled = true,
        )

    private fun createViewModel() =
        UpdateViewModel(
            context = context,
            updateRepository = repository,
            updatePreferences = preferences,
            downloadStore = downloadStore,
            updateChannelAuthorization = authorization,
        )

    @Test
    fun `unauthorized startup cancels jobs clears cache and never checks for updates`() =
        runTest {
            val viewModel = createViewModel()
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
            val viewModel = createViewModel()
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
}
