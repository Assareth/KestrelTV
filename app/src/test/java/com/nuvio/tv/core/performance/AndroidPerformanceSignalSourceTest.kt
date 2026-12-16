package com.nuvio.tv.core.performance

import android.content.ComponentCallbacks2
import android.content.Context
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class AndroidPerformanceSignalSourceTest {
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
}
