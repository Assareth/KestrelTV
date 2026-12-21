package com.nuvio.tv.core.performance

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.ApplicationInfo
import com.nuvio.tv.data.local.PerformanceProfilePreferences
import com.nuvio.tv.ui.screens.player.NuvioExoPlayerPerformanceHelper
import com.nuvio.tv.ui.screens.settings.MemoryBudget
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PerformanceRuntimeTest {
    private val mib = 1024L * 1024L
    private val gib = 1024L * mib
    private val legacy = 268_435_456L
    private val half = 134_217_728L
    private val lite = 174_483_046L

    private val facts =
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

    private lateinit var preferences: PerformanceProfilePreferences
    private var persistedProfile = PerformanceProfile.AUTO
    private lateinit var signalSource: FakeSignalSource
    private lateinit var applier: FakeApplier
    private lateinit var clock: FakeClock
    private lateinit var scheduler: FakeScheduler
    private lateinit var runtime: PerformanceRuntime

    @Before
    fun setUp() {
        preferences = mockk()
        every { preferences.read() } answers { persistedProfile }
        every { preferences.write(any()) } answers {
            persistedProfile = firstArg()
            true
        }
        signalSource =
            FakeSignalSource(
                facts = facts,
                snapshot = MemorySnapshot(totalRamBytes = facts.totalRamBytes, availableRamBytes = facts.totalRamBytes / 2L),
            )
        applier = FakeApplier()
        clock = FakeClock()
        scheduler = FakeScheduler(clock)
        runtime =
            PerformanceRuntime(
                preferences = preferences,
                signalSource = signalSource,
                imageCacheApplier = applier,
                clock = clock,
                scheduler = scheduler,
            )
    }

    @Test
    fun `budget and runtime share one physical read then sample pressure after registration`() {
        val context = mockk<Context>(relaxed = true)
        val manager = mockk<ActivityManager>(relaxed = true)
        every { context.applicationContext } returns context
        every { context.getSystemService(Context.ACTIVITY_SERVICE) } returns manager
        val events = mutableListOf<String>()
        every { context.registerComponentCallbacks(any()) } answers { events += "register" }
        every { manager.getMemoryInfo(any()) } answers {
            events += "read"
            val info = firstArg<ActivityManager.MemoryInfo>()
            info.totalMem = 3L * gib + 123L
            info.lowMemory = "register" in events
        }
        persistedProfile = PerformanceProfile.LITE
        val snapshot = MemoryBudget::class.java.getDeclaredField("snapshot").apply { isAccessible = true }
        val previous = snapshot.get(MemoryBudget)
        NuvioExoPlayerPerformanceHelper.clearCache()
        try {
            MemoryBudget.init(context)
            val source = AndroidPerformanceSignalSource(context)
            val startup = PerformanceRuntime(preferences, source, applier, clock, scheduler)
            assertEquals(PerformanceProfile.LITE, startup.selectedProfile.value)
            startup.start()
            assertEquals(MemoryPressure.CRITICAL, startup.effectivePolicy.value.memoryPressure)
            assertEquals(listOf("read", "register", "read"), events)
            assertEquals(3L * gib + 123L, source.readDeviceFacts().totalRamBytes)
            assertEquals(3, events.size)
        } finally {
            snapshot.set(MemoryBudget, previous)
            NuvioExoPlayerPerformanceHelper.clearCache()
        }
    }

    @Test
    fun `initial policy applies persisted profile and applies no pressure`() {
        assertEquals(PerformanceProfile.AUTO, runtime.selectedProfile.value)
        assertEquals(PerformanceTier.PERFORMANCE, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(legacy, runtime.effectivePolicy.value.image.maxBytes)
        assertEquals(legacy, applier.applied.single().maxBytes)
        assertTrue(scheduler.activeJobs().isEmpty())
    }

    @Test
    fun `persisted explicit profile is loaded at construction`() {
        persistedProfile = PerformanceProfile.LITE
        val reloaded = buildRuntime()
        assertEquals(PerformanceProfile.LITE, reloaded.selectedProfile.value)
        assertEquals(lite, reloaded.effectivePolicy.value.image.maxBytes)
        assertEquals(lite, applier.applied.last().maxBytes)
    }

    @Test
    fun `start is idempotent and registers the component callback once`() {
        runtime.start()
        runtime.start()
        assertEquals(1, signalSource.registerCount)
        assertTrue(scheduler.activeJobs().isEmpty())
    }

    @Test
    fun `critical pressure applies immediately and schedules one recovery job`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.CRITICAL)

        assertEquals(MemoryPressure.CRITICAL, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(PerformanceTier.ULTRA_LITE, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(half, runtime.effectivePolicy.value.image.maxBytes)
        assertEquals(half, applier.applied.last().maxBytes)
        val jobs = scheduler.activeJobs()
        assertEquals(1, jobs.size)
        assertEquals(61_000L, jobs.single().dueAtMs)
    }

    @Test
    fun `moderate pressure waits for one deadline confirmation`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.MODERATE)

        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(legacy, runtime.effectivePolicy.value.image.maxBytes)
        val pendingJobs = scheduler.activeJobs()
        assertEquals(1, pendingJobs.size)
        assertEquals(4_000L, pendingJobs.single().dueAtMs)

        clock.now = 4_000L
        scheduler.fireDue()

        assertEquals(MemoryPressure.MODERATE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(PerformanceTier.LITE, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(lite, runtime.effectivePolicy.value.image.maxBytes)
        assertEquals(lite, applier.applied.last().maxBytes)
        val recoveryJobs = scheduler.activeJobs()
        assertEquals(1, recoveryJobs.size)
        assertEquals(61_000L, recoveryJobs.single().dueAtMs)
    }

    @Test
    fun `opposite observation cancels a pending confirmation and its job`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.LOW)
        assertEquals(1, scheduler.activeJobs().size)

        clock.now = 1_500L
        signalSource.emit(MemoryPressure.NONE)

        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(legacy, runtime.effectivePolicy.value.image.maxBytes)
        assertTrue(scheduler.activeJobs().isEmpty())
    }

    @Test
    fun `upgraded pending pressure keeps runtime pending through the old deadline`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.LOW)
        assertEquals(4_000L, scheduler.activeJobs().single().dueAtMs)

        clock.now = 3_900L
        signalSource.emit(MemoryPressure.MODERATE)
        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(1, scheduler.activeJobs().size)
        assertEquals(6_900L, scheduler.activeJobs().single().dueAtMs)

        clock.now = 4_000L
        scheduler.fireDue()
        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(6_900L, scheduler.activeJobs().single().dueAtMs)

        clock.now = 6_900L
        scheduler.fireDue()
        assertEquals(MemoryPressure.MODERATE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(PerformanceTier.LITE, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(lite, runtime.effectivePolicy.value.image.maxBytes)
        assertEquals(lite, applier.applied.last().maxBytes)
        assertEquals(63_900L, scheduler.activeJobs().single().dueAtMs)

        clock.now = 63_900L
        scheduler.fireDue()
        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(legacy, runtime.effectivePolicy.value.image.maxBytes)
        assertTrue(scheduler.activeJobs().isEmpty())
    }

    @Test
    fun `recovery deadline requires confirmation before promoting higher available RAM pressure`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.LOW)

        clock.now = 4_000L
        scheduler.fireDue()
        assertEquals(MemoryPressure.LOW, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(PerformanceTier.BALANCED, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(61_000L, scheduler.activeJobs().single().dueAtMs)

        signalSource.snapshot =
            MemorySnapshot(
                totalRamBytes = facts.totalRamBytes,
                availableRamBytes = facts.totalRamBytes * 7L / 100L,
            )
        clock.now = 61_000L
        scheduler.fireDue()

        assertEquals(MemoryPressure.LOW, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(PerformanceTier.BALANCED, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(1, scheduler.activeJobs().size)
        assertEquals(64_000L, scheduler.activeJobs().single().dueAtMs)

        clock.now = 64_000L
        scheduler.fireDue()
        assertEquals(MemoryPressure.MODERATE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(PerformanceTier.LITE, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(lite, runtime.effectivePolicy.value.image.maxBytes)
        assertEquals(lite, applier.applied.last().maxBytes)
        assertEquals(121_000L, scheduler.activeJobs().single().dueAtMs)

        signalSource.snapshot =
            MemorySnapshot(
                totalRamBytes = facts.totalRamBytes,
                availableRamBytes = facts.totalRamBytes / 2L,
            )
        clock.now = 121_000L
        scheduler.fireDue()
        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(legacy, runtime.effectivePolicy.value.image.maxBytes)
        assertTrue(scheduler.activeJobs().isEmpty())
    }

    @Test
    fun `recovery deadline with unavailable memory snapshot recovers without a deadline`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.CRITICAL)
        assertEquals(61_000L, scheduler.activeJobs().single().dueAtMs)

        signalSource.snapshot = MemorySnapshot(totalRamBytes = 0L, availableRamBytes = null)
        clock.now = 61_000L
        scheduler.fireDue()

        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(legacy, runtime.effectivePolicy.value.image.maxBytes)
        assertTrue(scheduler.activeJobs().isEmpty())
    }

    @Test
    fun `UI_HIDDEN from Android signal source leaves runtime stable and schedules no deadline`() {
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        every { context.applicationInfo } returns mockk<ApplicationInfo>(relaxed = true)
        val activityManager = mockk<ActivityManager>(relaxed = true)
        every { context.getSystemService(Context.ACTIVITY_SERVICE) } returns activityManager
        every { activityManager.getMemoryInfo(any()) } answers {
            val info = firstArg<ActivityManager.MemoryInfo>()
            info.totalMem = facts.totalRamBytes
            info.availMem = facts.totalRamBytes / 2L
            info.lowMemory = false
        }
        every { activityManager.isLowRamDevice } returns false
        every { activityManager.memoryClass } returns 1024
        every { activityManager.largeMemoryClass } returns 1024
        val androidSource = AndroidPerformanceSignalSource(context)
        val androidFacts = androidSource.readDeviceFacts()
        val expectedImage = PerformanceEngine().initial(androidFacts, PerformanceProfile.AUTO).policy.image
        val androidRuntime =
            PerformanceRuntime(
                preferences = preferences,
                signalSource = androidSource,
                imageCacheApplier = applier,
                clock = clock,
                scheduler = scheduler,
            )

        androidRuntime.start()
        androidSource.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)

        assertEquals(MemoryPressure.NONE, androidRuntime.effectivePolicy.value.memoryPressure)
        assertEquals(expectedImage.legacyCeilingBytes, androidRuntime.effectivePolicy.value.image.legacyCeilingBytes)
        assertEquals(expectedImage.maxBytes, androidRuntime.effectivePolicy.value.image.maxBytes)
        assertTrue(scheduler.activeJobs().isEmpty())

        clock.now = 1_000L
        androidSource.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        assertEquals(MemoryPressure.NONE, androidRuntime.effectivePolicy.value.memoryPressure)
        assertEquals(expectedImage.maxBytes, androidRuntime.effectivePolicy.value.image.maxBytes)
        assertEquals(1, scheduler.activeJobs().size)
        assertEquals(4_000L, scheduler.activeJobs().single().dueAtMs)
    }

    @Test
    fun `recovery at monotonic deadline restores legacy ceiling with no polling job`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.CRITICAL)
        assertEquals(1, scheduler.activeJobs().size)

        clock.now = 61_000L
        scheduler.fireDue()

        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(PerformanceTier.PERFORMANCE, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(legacy, runtime.effectivePolicy.value.image.maxBytes)
        assertEquals(legacy, applier.applied.last().maxBytes)
        assertTrue(scheduler.activeJobs().isEmpty())
    }

    @Test
    fun `recovery is postponed while available RAM snapshot is still low`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.CRITICAL)
        signalSource.snapshot =
            MemorySnapshot(
                totalRamBytes = facts.totalRamBytes,
                availableRamBytes = facts.totalRamBytes / 100L,
            )

        clock.now = 61_000L
        scheduler.fireDue()

        assertEquals(MemoryPressure.CRITICAL, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(half, runtime.effectivePolicy.value.image.maxBytes)
        val jobs = scheduler.activeJobs()
        assertEquals(1, jobs.size)
        assertEquals(121_000L, jobs.single().dueAtMs)

        signalSource.snapshot =
            MemorySnapshot(
                totalRamBytes = facts.totalRamBytes,
                availableRamBytes = facts.totalRamBytes / 2L,
            )
        clock.now = 121_000L
        scheduler.fireDue()
        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(legacy, runtime.effectivePolicy.value.image.maxBytes)
        assertTrue(scheduler.activeJobs().isEmpty())
    }

    @Test
    fun `profile override persists immediately and cancels a pending candidate`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.LOW)
        assertEquals(1, scheduler.activeJobs().size)

        clock.now = 1_500L
        val persisted = runtime.selectProfile(PerformanceProfile.LITE)

        assertTrue(persisted)
        assertEquals(PerformanceProfile.LITE, persistedProfile)
        assertEquals(PerformanceProfile.LITE, runtime.selectedProfile.value)
        assertEquals(PerformanceTier.LITE, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(lite, runtime.effectivePolicy.value.image.maxBytes)
        assertEquals(lite, applier.applied.last().maxBytes)
        assertTrue(scheduler.activeJobs().isEmpty())
    }

    @Test
    fun `override during active pressure separates requested from effective until recovery`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.CRITICAL)

        clock.now = 1_500L
        runtime.selectProfile(PerformanceProfile.PERFORMANCE)
        assertEquals(PerformanceProfile.PERFORMANCE, runtime.selectedProfile.value)
        assertEquals(PerformanceTier.ULTRA_LITE, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(half, runtime.effectivePolicy.value.image.maxBytes)
        assertEquals(1, scheduler.activeJobs().size)

        clock.now = 61_000L
        scheduler.fireDue()
        assertEquals(PerformanceTier.PERFORMANCE, runtime.effectivePolicy.value.effectiveTier)
        assertEquals(legacy, runtime.effectivePolicy.value.image.maxBytes)
    }

    @Test
    fun `advanced signal setters update only the advanced flow`() {
        runtime.start()
        val policyBefore = runtime.effectivePolicy.value
        val appliedBefore = applier.applied.size

        runtime.setThermalPressure(ThermalPressure.SEVERE)
        runtime.setNetworkPressure(NetworkPressure.OFFLINE)
        runtime.setFramePressure(FramePressure.SEVERE)
        runtime.setDecoderFacts(DecoderFacts(codecCount = 5, hardwareAccelerated = true))

        assertEquals(
            AdvancedSignals(
                thermal = ThermalPressure.SEVERE,
                network = NetworkPressure.OFFLINE,
                frame = FramePressure.SEVERE,
                decoder = DecoderFacts(codecCount = 5, hardwareAccelerated = true),
            ),
            runtime.advancedSignals.value,
        )
        assertEquals(policyBefore, runtime.effectivePolicy.value)
        assertEquals(appliedBefore, applier.applied.size)
    }

    @Test
    fun `effects and trailer follow the effective tier across profile and pressure transitions`() {
        runtime.start()
        clock.now = 1_000L
        assertTrue(runtime.effectivePolicy.value.effects.blurAllowed)
        assertTrue(runtime.effectivePolicy.value.trailer.autoTrailerAllowed)
        runtime.selectProfile(PerformanceProfile.ULTRA_LITE)
        assertEquals(EffectLevel.OFF, runtime.effectivePolicy.value.effects.level)
        assertFalse(runtime.effectivePolicy.value.effects.blurAllowed)
        assertFalse(runtime.effectivePolicy.value.trailer.autoTrailerAllowed)
        signalSource.emit(MemoryPressure.CRITICAL)
        assertEquals(EffectLevel.OFF, runtime.effectivePolicy.value.effects.level)
        assertFalse(runtime.effectivePolicy.value.trailer.autoTrailerAllowed)
    }

    @Test
    fun `start observes low available RAM from the initial snapshot`() {
        signalSource.snapshot =
            MemorySnapshot(
                totalRamBytes = facts.totalRamBytes,
                availableRamBytes = facts.totalRamBytes / 100L,
            )
        runtime.start()
        assertEquals(MemoryPressure.CRITICAL, runtime.effectivePolicy.value.memoryPressure)
        assertEquals(half, runtime.effectivePolicy.value.image.maxBytes)
        assertEquals(1, scheduler.activeJobs().size)
    }

    @Test
    fun `close cancels the deadline unregisters and ignores late callbacks`() {
        runtime.start()
        clock.now = 1_000L
        signalSource.emit(MemoryPressure.CRITICAL)
        val listener = signalSource.listener
        val appliedBefore = applier.applied.size
        assertTrue(scheduler.activeJobs().isNotEmpty())

        runtime.close()

        assertEquals(1, signalSource.unregisterCount)
        assertTrue(scheduler.activeJobs().isEmpty())
        assertFalse(signalSource.listener != null)
        listener?.onMemoryPressure(MemoryPressure.CRITICAL)
        assertEquals(appliedBefore, applier.applied.size)
    }

    private fun buildRuntime(): PerformanceRuntime =
        PerformanceRuntime(
            preferences = preferences,
            signalSource = signalSource,
            imageCacheApplier = applier,
            clock = clock,
            scheduler = scheduler,
        )

    internal class FakeSignalSource(
        var facts: DeviceFacts,
        var snapshot: MemorySnapshot,
    ) : PerformanceSignalSource {
        var listener: PerformanceSignalListener? = null
        var registerCount = 0
        var unregisterCount = 0

        override fun readDeviceFacts(): DeviceFacts = facts

        override fun readMemorySnapshot(): MemorySnapshot = snapshot

        override fun register(listener: PerformanceSignalListener) {
            registerCount++
            this.listener = listener
        }

        override fun unregister() {
            unregisterCount++
            listener = null
        }

        fun emit(pressure: MemoryPressure) {
            listener?.onMemoryPressure(pressure)
        }
    }

    internal class FakeApplier : PerformanceImageCacheApplier {
        val applied = mutableListOf<ImageBudget>()

        override fun apply(budget: ImageBudget) {
            applied += budget
        }
    }

    internal class FakeClock(
        var now: Long = 0L,
    ) : PerformanceClock {
        override fun nowMs(): Long = now
    }

    internal class FakeScheduler(
        private val clock: FakeClock,
    ) : PerformanceDeadlineScheduler {
        inner class Job(
            val dueAtMs: Long,
            val action: () -> Unit,
        ) : PerformanceScheduled {
            var cancelled = false
            var ran = false

            override fun cancel() {
                cancelled = true
            }
        }

        private val jobs = mutableListOf<Job>()

        override fun schedule(
            delayMs: Long,
            action: () -> Unit,
        ): PerformanceScheduled {
            val job = Job(clock.nowMs() + delayMs, action)
            jobs += job
            return job
        }

        fun activeJobs(): List<Job> = jobs.filter { !it.cancelled && !it.ran }

        fun fireDue() {
            while (true) {
                val job = activeJobs().filter { it.dueAtMs <= clock.nowMs() }.minByOrNull { it.dueAtMs } ?: break
                job.ran = true
                job.action()
            }
        }
    }
}
