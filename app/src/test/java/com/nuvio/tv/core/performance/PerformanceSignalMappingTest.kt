package com.nuvio.tv.core.performance

import android.content.ComponentCallbacks2
import org.junit.Assert.assertEquals
import org.junit.Test

class PerformanceSignalMappingTest {
    @Test
    fun `UI_HIDDEN is not pressure`() {
        assertEquals(
            MemoryPressure.NONE,
            MemoryPressureMapper.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN),
        )
        assertEquals(MemoryPressure.NONE, MemoryPressureMapper.fromTrimLevel(20))
    }

    @Test
    fun `running trim levels map monotonically`() {
        assertEquals(MemoryPressure.NONE, MemoryPressureMapper.fromTrimLevel(0))
        assertEquals(
            MemoryPressure.LOW,
            MemoryPressureMapper.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE),
        )
        assertEquals(
            MemoryPressure.MODERATE,
            MemoryPressureMapper.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW),
        )
        assertEquals(
            MemoryPressure.CRITICAL,
            MemoryPressureMapper.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL),
        )
    }

    @Test
    fun `background trim levels map conservatively`() {
        assertEquals(
            MemoryPressure.LOW,
            MemoryPressureMapper.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND),
        )
        assertEquals(
            MemoryPressure.MODERATE,
            MemoryPressureMapper.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_MODERATE),
        )
        assertEquals(
            MemoryPressure.CRITICAL,
            MemoryPressureMapper.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_COMPLETE),
        )
    }

    @Test
    fun `unknown trim levels fall back conservatively`() {
        assertEquals(MemoryPressure.NONE, MemoryPressureMapper.fromTrimLevel(-1))
        assertEquals(MemoryPressure.MODERATE, MemoryPressureMapper.fromTrimLevel(999))
        assertEquals(MemoryPressure.CRITICAL, MemoryPressureMapper.fromLowMemory())
    }
}
