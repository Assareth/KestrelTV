package com.nuvio.tv.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class KestrelPaletteTest {
    @Test
    fun `crimson uses Kestrel charcoal and coral`() {
        val palette = ThemeColors.Crimson

        assertEquals(Color(0xFFFF5A5F), palette.secondary)
        assertEquals(Color(0xFFE0484D), palette.secondaryVariant)
        assertEquals(Color(0xFFFFB4B8), palette.focusRing)
        assertEquals(Color(0xFF2A1114), palette.focusBackground)
        assertEquals(Color(0xFF0B0C0E), palette.background)
        assertEquals(Color(0xFF16161A), palette.backgroundElevated)
        assertEquals(Color(0xFF1F1F24), palette.backgroundCard)
        assertEquals(Color(0xFF0B0C0E), palette.onSecondary)
        assertEquals(Color(0xFF0B0C0E), palette.onSecondaryVariant)
    }
}
