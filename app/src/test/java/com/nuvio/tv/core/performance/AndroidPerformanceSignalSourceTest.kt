package com.nuvio.tv.core.performance

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.ApplicationInfo
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidPerformanceSignalSourceTest {
    private val mib = 1024L * 1024L
    private val gib = 1024L * mib

    private fun contextWithMemoryInfo(
        totalMem: Long,
        availMem: Long = 0L,
        lowMemory: Boolean = false,
    ): Pair<Context, ActivityManager> {
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        val activityManager = mockk<ActivityManager>(relaxed = true)
        every { context.getSystemService(Context.ACTIVITY_SERVICE) } returns activityManager
        every { activityManager.getMemoryInfo(any()) } answers {
            firstArg<ActivityManager.MemoryInfo>().apply {
                this.totalMem = totalMem
                this.availMem = availMem
                this.lowMemory = lowMemory
            }
        }
        return context to activityManager
    }

    @Test
    fun `UI_HIDDEN trim is ignored while pressure levels are forwarded`() {
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        val listener = mockk<PerformanceSignalListener>(relaxed = true)
        val source = AndroidPerformanceSignalSource(context)

        source.register(listener)
        source.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        verify(exactly = 0) { listener.onMemoryPressure(any()) }

        source.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        verify(exactly = 1) { listener.onMemoryPressure(MemoryPressure.MODERATE) }

        source.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        verify(exactly = 1) { listener.onMemoryPressure(MemoryPressure.CRITICAL) }

        source.onLowMemory()
        verify(exactly = 2) { listener.onMemoryPressure(MemoryPressure.CRITICAL) }

        source.unregister()
        source.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        verify(exactly = 2) { listener.onMemoryPressure(MemoryPressure.CRITICAL) }
    }

    @Test
    fun `register and unregister are idempotent`() {
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        val listener = mockk<PerformanceSignalListener>(relaxed = true)
        val source = AndroidPerformanceSignalSource(context)

        source.register(listener)
        source.register(listener)
        verify(exactly = 1) { context.registerComponentCallbacks(source) }

        source.unregister()
        source.unregister()
        verify(exactly = 1) { context.unregisterComponentCallbacks(source) }
    }

    @Test
    fun `readDeviceFacts prefers largeMemoryClass when large heap is enabled`() {
        val (context, activityManager) = contextWithMemoryInfo(totalMem = 4L * gib, availMem = 2L * gib)
        every { context.applicationInfo } returns
            ApplicationInfo().apply { flags = ApplicationInfo.FLAG_LARGE_HEAP }
        every { activityManager.isLowRamDevice } returns false
        every { activityManager.memoryClass } returns 256
        every { activityManager.largeMemoryClass } returns 512

        val facts = AndroidPerformanceSignalSource(context).readDeviceFacts()

        assertEquals(4L * gib, facts.totalRamBytes)
        assertEquals(512L * mib, facts.memoryClassBytes)
        assertEquals(false, facts.isLowRamDevice)
        assertTrue(facts.abis.isEmpty())
    }

    @Test
    fun `readDeviceFacts uses memoryClass when large heap is disabled`() {
        val (context, activityManager) = contextWithMemoryInfo(totalMem = 2L * gib)
        every { context.applicationInfo } returns ApplicationInfo().apply { flags = 0 }
        every { activityManager.isLowRamDevice } returns true
        every { activityManager.memoryClass } returns 256
        every { activityManager.largeMemoryClass } returns 512

        val facts = AndroidPerformanceSignalSource(context).readDeviceFacts()

        assertEquals(2L * gib, facts.totalRamBytes)
        assertEquals(256L * mib, facts.memoryClassBytes)
        assertEquals(true, facts.isLowRamDevice)
    }

    @Test
    fun `readDeviceFacts falls back conservatively when activity manager is missing`() {
        val context = mockk<Context>(relaxed = true)
        every { context.getSystemService(Context.ACTIVITY_SERVICE) } returns null

        val facts = AndroidPerformanceSignalSource(context).readDeviceFacts()

        assertTrue(facts.totalRamBytes >= 0L)
        assertEquals(0L, facts.memoryClassBytes)
        assertNull(facts.isLowRamDevice)
        assertTrue(facts.abis.isEmpty())
    }

    @Test
    fun `readMemorySnapshot maps total available and low memory`() {
        val (context, _) =
            contextWithMemoryInfo(
                totalMem = 2L * gib,
                availMem = 300L * mib,
                lowMemory = true,
            )

        val snapshot = AndroidPerformanceSignalSource(context).readMemorySnapshot()

        assertEquals(2L * gib, snapshot.totalRamBytes)
        assertEquals(300L * mib, snapshot.availableRamBytes)
        assertTrue(snapshot.lowMemory)
    }

    @Test
    fun `readMemorySnapshot omits nonpositive available memory`() {
        val (context, _) = contextWithMemoryInfo(totalMem = 2L * gib, availMem = 0L)

        val snapshot = AndroidPerformanceSignalSource(context).readMemorySnapshot()

        assertEquals(2L * gib, snapshot.totalRamBytes)
        assertNull(snapshot.availableRamBytes)
        assertFalse(snapshot.lowMemory)
    }

    @Test
    fun `readMemorySnapshot returns conservative snapshot when memory info fails`() {
        val context = mockk<Context>(relaxed = true)
        val activityManager = mockk<ActivityManager>(relaxed = true)
        every { context.getSystemService(Context.ACTIVITY_SERVICE) } returns activityManager
        every { activityManager.getMemoryInfo(any()) } throws IllegalStateException("unavailable")

        val snapshot = AndroidPerformanceSignalSource(context).readMemorySnapshot()

        assertTrue(snapshot.totalRamBytes >= 0L)
        assertNull(snapshot.availableRamBytes)
        assertFalse(snapshot.lowMemory)
    }

    @Test
    fun `readMemorySnapshot falls back conservatively when activity manager is missing`() {
        val context = mockk<Context>(relaxed = true)
        every { context.getSystemService(Context.ACTIVITY_SERVICE) } returns null

        val snapshot = AndroidPerformanceSignalSource(context).readMemorySnapshot()

        assertTrue(snapshot.totalRamBytes >= 0L)
        assertNull(snapshot.availableRamBytes)
        assertFalse(snapshot.lowMemory)
    }
}
