package com.nuvio.tv.core.server

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPageBrandingTest {
    @Test
    fun `debrid formatter fallback uses KestrelTV without protocol changes`() {
        val html = DebridFormatterWebPage.html(null)

        assertTrue(html.contains("<title>KestrelTV - "))
        assertTrue(html.contains("alt=\"KestrelTV\""))
        assertFalse(html.contains("NuvioTV"))
    }

    @Test
    fun `stream badge fallback uses KestrelTV without protocol changes`() {
        val html = StreamBadgeWebPage.html(null)

        assertTrue(html.contains("<title>KestrelTV - "))
        assertTrue(html.contains("alt=\"KestrelTV\""))
        assertFalse(html.contains("NuvioTV"))
    }

    @Test
    fun `custom poster fallback uses KestrelTV without protocol changes`() {
        val html = CustomPosterWebPage.html(null)

        assertTrue(html.contains("<title>KestrelTV - "))
        assertFalse(html.contains("NuvioTV"))
    }
}
