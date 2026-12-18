package com.nuvio.tv.ui.screens.collection

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.performance.PerformancePolicy
import com.nuvio.tv.data.trailer.TrailerPlaybackSource
import com.nuvio.tv.data.trailer.TrailerService
import com.nuvio.tv.domain.model.MetaPreview
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FolderDetailViewModelTest {
    @Test fun classicRefocusReplacesPendingLookupWithoutLosingItsLoadingGate() = runTest {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        var calls = 0
        val service = mockk<TrailerService>()
        coEvery { service.getTrailerPlaybackSource("A", null, null, "movie") } coAnswers {
            when (++calls) {
                1 -> {
                    // Simulate a slow extractor that returns even after cancellation.
                    withContext(NonCancellable) { first.await() }
                    TrailerPlaybackSource("obsolete")
                }
                2 -> {
                    second.await()
                    TrailerPlaybackSource("current", "audio")
                }
                else -> error("Duplicate request")
            }
        }
        val a = mockk<MetaPreview> {
            every { id } returns "a"
            every { name } returns "A"
            every { apiType } returns "movie"
            every { releaseInfo } returns null
            every { trailerYtIds } returns emptyList()
        }
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val vm = viewModel(service)
            try {
                runCurrent()
                // Drive the bound Classic focus callback without starting unrelated IO enrichment.
                val focus = FolderDetailViewModel::class.java.getDeclaredField("previewFocus")
                    .apply { isAccessible = true }.get(vm) as FolderPreviewFocus
                focus.focusClassic("a", true, a)
                advanceTimeBy(180)
                assertEquals(0, calls)
                runCurrent()
                assertEquals(1, calls)
                focus.focusClassic("b", true, null)
                focus.focusClassic("a", true, a)
                advanceTimeBy(180)
                assertEquals(1, calls)
                runCurrent()
                assertEquals(2, calls)

                first.complete(Unit)
                runCurrent()
                assertTrue(vm.trailerPreviewUrls.value.isEmpty())
                vm.requestTrailerPreview("a", "A", null, "movie")
                advanceUntilIdle()
                assertEquals(2, calls)
                second.complete(Unit)
                runCurrent()
                assertEquals(mapOf("a" to "current"), vm.trailerPreviewUrls.value)
                assertEquals(mapOf("a" to "audio"), vm.trailerPreviewAudioUrls.value)
            } finally {
                first.complete(Unit)
                vm.viewModelScope.cancel()
                runCurrent()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun viewModel(service: TrailerService): FolderDetailViewModel {
        val policy = mockk<PerformancePolicy>(relaxed = true) {
            every { trailer.autoTrailerAllowed } returns true
        }
        return FolderDetailViewModel(
            appContext = mockk(), savedStateHandle = SavedStateHandle(),
            collectionsDataStore = mockk { every { collections } returns flowOf(emptyList()) },
            addonRepository = mockk(), catalogRepository = mockk(),
            layoutPreferenceDataStore = mockk { every { focusedPosterBackdropTrailerEnabled } returns flowOf(true) },
            watchProgressRepository = mockk { every { observeWatchedMovieIds() } returns emptyFlow() },
            watchedSeriesStateHolder = mockk { every { fullyWatchedSeriesIds } returns MutableStateFlow(emptySet()) },
            tmdbService = mockk { coEvery { ensureTmdbId("a", "movie") } returns null },
            tmdbMetadataService = mockk(), tmdbSettingsDataStore = mockk(), mdbListRepository = mockk(),
            mdbListSettingsDataStore = mockk { every { settings } returns emptyFlow() },
            metaRepository = mockk(), trailerService = service,
            performanceRuntime = mockk { every { effectivePolicy } returns MutableStateFlow(policy) },
            tmdbCollectionSourceResolver = mockk(), traktPublicListSourceResolver = mockk(),
            posterOptions = mockk(relaxUnitFun = true),
        )
    }
}
