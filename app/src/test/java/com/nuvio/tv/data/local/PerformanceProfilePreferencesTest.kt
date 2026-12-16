package com.nuvio.tv.data.local

import android.content.Context
import android.content.SharedPreferences
import com.nuvio.tv.core.performance.PerformanceProfile
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PerformanceProfilePreferencesTest {
    private val storedValues = mutableMapOf<String, String?>()
    private lateinit var preferences: SharedPreferences
    private lateinit var editor: SharedPreferences.Editor
    private lateinit var context: Context

    @Before
    fun setUp() {
        preferences = mockk()
        editor = mockk()
        context = mockk()
        every { context.getSharedPreferences("performance_profile", Context.MODE_PRIVATE) } returns preferences
        every { preferences.getString("selected_profile", null) } answers { storedValues["selected_profile"] }
        every { preferences.edit() } returns editor
        every { editor.putString("selected_profile", any()) } answers {
            storedValues["selected_profile"] = secondArg()
            editor
        }
        every { editor.commit() } returns true
    }

    @Test
    fun `default profile is AUTO`() {
        val store = PerformanceProfilePreferences(context)
        assertEquals(PerformanceProfile.AUTO, store.read())
    }

    @Test
    fun `round trip persists every profile device-wide`() {
        PerformanceProfile.entries.forEach { profile ->
            val writer = PerformanceProfilePreferences(context)
            assertTrue(writer.write(profile))
            val reader = PerformanceProfilePreferences(context)
            assertEquals(profile, reader.read())
        }
    }

    @Test
    fun `invalid or corrupt persisted value falls back to AUTO`() {
        listOf("TURBO", "lite", "", " AUTO ", "null").forEach { raw ->
            storedValues["selected_profile"] = raw
            val store = PerformanceProfilePreferences(context)
            assertEquals("raw=$raw", PerformanceProfile.AUTO, store.read())
        }
    }

    @Test
    fun `synchronous read helper uses the performance profile preferences file`() {
        storedValues["selected_profile"] = PerformanceProfile.LITE.name
        assertEquals(PerformanceProfile.LITE, PerformanceProfilePreferences.read(context))
        verify { context.getSharedPreferences("performance_profile", Context.MODE_PRIVATE) }
    }

    @Test
    fun `write commits synchronously`() {
        val store = PerformanceProfilePreferences(context)
        assertTrue(store.write(PerformanceProfile.BALANCED))
        verify { editor.putString("selected_profile", "BALANCED") }
        verify { editor.commit() }
    }
}
