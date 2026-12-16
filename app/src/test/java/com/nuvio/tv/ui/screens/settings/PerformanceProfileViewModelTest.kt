package com.nuvio.tv.ui.screens.settings

import androidx.lifecycle.viewModelScope
import com.nuvio.tv.MainDispatcherRule
import com.nuvio.tv.core.performance.DeviceFacts
import com.nuvio.tv.core.performance.DisplayFacts
import com.nuvio.tv.core.performance.MemoryPressure
import com.nuvio.tv.core.performance.PerformancePolicy
import com.nuvio.tv.core.performance.PerformancePolicyTable
import com.nuvio.tv.core.performance.PerformanceProfile
import com.nuvio.tv.core.performance.PerformanceRuntime
import com.nuvio.tv.core.performance.PerformanceTier
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class PerformanceProfileViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val mib = 1024L * 1024L
    private val gib = 1024L * mib
    private val highFacts =
        DeviceFacts(
            totalRamBytes = 4L * gib,
            heapLimitBytes = 1024L * mib,
            memoryClassBytes = 1024L * mib,
            isLowRamDevice = false,
            cpuCores = 8,
            sdkInt = 30,
            abis = listOf("arm64-v8a"),
            display = DisplayFacts(3840, 2160, 320),
        )

    @Test
    fun `initial state reflects selected profile and applied tier separately`() =
        runTest {
            val selected = MutableStateFlow(PerformanceProfile.AUTO)
            val effective = MutableStateFlow(policyFor(PerformanceProfile.AUTO, MemoryPressure.NONE))
            val runtime = runtime(selected, effective) { true }
            val viewModel = PerformanceProfileViewModel(runtime, RecordingDispatcher(StandardTestDispatcher(testScheduler)))
            runCurrent()

            assertEquals(PerformanceProfile.AUTO, viewModel.uiState.value.selectedProfile)
            assertEquals(PerformanceTier.PERFORMANCE, viewModel.uiState.value.effectiveTier)
            assertFalse(viewModel.uiState.value.temporaryReduction)
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun `runtime policy updates expose temporary reduction without duplicating policy`() =
        runTest {
            val selected = MutableStateFlow(PerformanceProfile.PERFORMANCE)
            val effective = MutableStateFlow(policyFor(PerformanceProfile.PERFORMANCE, MemoryPressure.NONE))
            val runtime = runtime(selected, effective) { true }
            val viewModel = PerformanceProfileViewModel(runtime, RecordingDispatcher(StandardTestDispatcher(testScheduler)))
            runCurrent()

            effective.value = policyFor(PerformanceProfile.PERFORMANCE, MemoryPressure.CRITICAL)
            runCurrent()

            assertEquals(PerformanceProfile.PERFORMANCE, viewModel.uiState.value.selectedProfile)
            assertEquals(PerformanceTier.ULTRA_LITE, viewModel.uiState.value.effectiveTier)
            assertEquals(MemoryPressure.CRITICAL, viewModel.uiState.value.memoryPressure)
            assertTrue(viewModel.uiState.value.temporaryReduction)
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun `selection persists through the io dispatcher and leaves no residual job`() =
        runTest {
            val selected = MutableStateFlow(PerformanceProfile.AUTO)
            val effective = MutableStateFlow(policyFor(PerformanceProfile.AUTO, MemoryPressure.NONE))
            val calls = mutableListOf<PerformanceProfile>()
            val runtime =
                runtime(selected, effective) { profile ->
                    calls += profile
                    selected.value = profile
                    effective.value = policyFor(profile, MemoryPressure.NONE)
                    true
                }
            val ioDispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
            val viewModel = PerformanceProfileViewModel(runtime, ioDispatcher)
            runCurrent()
            val baselineChildren =
                viewModel.viewModelScope.coroutineContext[Job]!!
                    .children
                    .count()

            viewModel.selectProfile(PerformanceProfile.LITE)
            assertTrue("persistence must not run inline on the caller", calls.isEmpty())
            advanceUntilIdle()

            assertEquals(listOf(PerformanceProfile.LITE), calls)
            assertTrue("persistence must be dispatched off main", ioDispatcher.dispatches > 0)
            assertEquals(PerformanceProfile.LITE, viewModel.uiState.value.selectedProfile)
            assertEquals(PerformanceTier.LITE, viewModel.uiState.value.effectiveTier)
            assertFalse(viewModel.uiState.value.saveFailed)
            assertEquals(
                baselineChildren,
                viewModel.viewModelScope.coroutineContext[Job]!!
                    .children
                    .count(),
            )
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun `failed persistence exposes save error and retry clears it`() =
        runTest {
            val selected = MutableStateFlow(PerformanceProfile.AUTO)
            val effective = MutableStateFlow(policyFor(PerformanceProfile.AUTO, MemoryPressure.NONE))
            var succeeds = false
            val calls = mutableListOf<PerformanceProfile>()
            val runtime =
                runtime(selected, effective) { profile ->
                    calls += profile
                    selected.value = profile
                    effective.value = policyFor(profile, MemoryPressure.NONE)
                    succeeds
                }
            val viewModel = PerformanceProfileViewModel(runtime, RecordingDispatcher(StandardTestDispatcher(testScheduler)))
            runCurrent()

            viewModel.selectProfile(PerformanceProfile.BALANCED)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.saveFailed)
            assertEquals(PerformanceProfile.BALANCED, viewModel.uiState.value.selectedProfile)
            assertEquals(PerformanceTier.BALANCED, viewModel.uiState.value.effectiveTier)

            succeeds = true
            viewModel.selectProfile(PerformanceProfile.BALANCED)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.saveFailed)
            assertEquals(2, calls.size)
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun `rapid selections are serialized in submission order`() =
        runTest {
            val selected = MutableStateFlow(PerformanceProfile.AUTO)
            val effective = MutableStateFlow(policyFor(PerformanceProfile.AUTO, MemoryPressure.NONE))
            val pool = Executors.newFixedThreadPool(2)
            val ioDispatcher = pool.asCoroutineDispatcher()
            val firstEntered = CountDownLatch(1)
            val releaseFirst = CountDownLatch(1)
            val secondEntered = CountDownLatch(1)
            val calls = mutableListOf<PerformanceProfile>()
            var active = 0
            var maxActive = 0
            val runtime =
                mockk<PerformanceRuntime> {
                    every { selectedProfile } returns selected
                    every { effectivePolicy } returns effective
                    every { selectProfile(any()) } answers {
                        val profile = firstArg<PerformanceProfile>()
                        synchronized(calls) {
                            calls += profile
                            active++
                            if (active > maxActive) maxActive = active
                        }
                        if (profile == PerformanceProfile.LITE) {
                            firstEntered.countDown()
                            releaseFirst.await(5, TimeUnit.SECONDS)
                        } else {
                            secondEntered.countDown()
                        }
                        synchronized(calls) { active-- }
                        selected.value = profile
                        effective.value = policyFor(profile, MemoryPressure.NONE)
                        true
                    }
                }
            val viewModel = PerformanceProfileViewModel(runtime, ioDispatcher)
            runCurrent()

            viewModel.selectProfile(PerformanceProfile.LITE)
            viewModel.selectProfile(PerformanceProfile.BALANCED)
            runCurrent()
            assertTrue(firstEntered.await(5, TimeUnit.SECONDS))
            assertFalse(
                "second selection must wait for the first write to finish",
                secondEntered.await(200, TimeUnit.MILLISECONDS),
            )
            assertEquals(listOf(PerformanceProfile.LITE), synchronized(calls) { calls.toList() })
            releaseFirst.countDown()

            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (synchronized(calls) { calls.size } < 2 && System.nanoTime() < deadline) {
                runCurrent()
                Thread.sleep(10)
            }
            runCurrent()

            assertEquals(listOf(PerformanceProfile.LITE, PerformanceProfile.BALANCED), synchronized(calls) { calls.toList() })
            assertEquals(1, maxActive)
            assertEquals(0, active)
            assertEquals(PerformanceProfile.BALANCED, selected.value)
            ioDispatcher.close()
            pool.shutdownNow()
            viewModel.viewModelScope.cancel()
        }

    private fun runtime(
        selected: MutableStateFlow<PerformanceProfile>,
        effective: MutableStateFlow<PerformancePolicy>,
        onSelect: (PerformanceProfile) -> Boolean,
    ): PerformanceRuntime =
        mockk {
            every { selectedProfile } returns selected
            every { effectivePolicy } returns effective
            every { selectProfile(any()) } answers { onSelect(firstArg()) }
        }

    private fun policyFor(
        requested: PerformanceProfile,
        pressure: MemoryPressure,
    ): PerformancePolicy =
        PerformancePolicyTable.buildPolicy(
            facts = highFacts,
            requestedProfile = requested,
            deviceTier = PerformancePolicyTable.deviceTier(highFacts),
            pressure = pressure,
        )

    private class RecordingDispatcher(
        private val delegate: CoroutineDispatcher,
    ) : CoroutineDispatcher() {
        var dispatches = 0
            private set

        override fun dispatch(
            context: kotlin.coroutines.CoroutineContext,
            block: Runnable,
        ) {
            dispatches++
            delegate.dispatch(context, block)
        }
    }
}
