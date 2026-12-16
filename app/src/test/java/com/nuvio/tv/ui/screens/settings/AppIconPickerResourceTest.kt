package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.R
import com.nuvio.tv.domain.model.AppIconOption
import org.junit.Assert.assertEquals
import org.junit.Test

class AppIconPickerResourceTest {
    @Test
    fun `icon picker previews resolve dedicated raster drawables`() {
        val expected =
            mapOf(
                AppIconOption.ORIGINAL to R.drawable.ic_launcher_raster,
                AppIconOption.ARCTIC_BLUE to R.drawable.ic_launcher_raster_arctic_blue,
                AppIconOption.EMERALD to R.drawable.ic_launcher_raster_emerald,
                AppIconOption.ROSE_GOLD to R.drawable.ic_launcher_raster_rose_gold,
                AppIconOption.COPPER to R.drawable.ic_launcher_raster_copper,
                AppIconOption.GRAPHITE to R.drawable.ic_launcher_raster_graphite,
            )

        assertEquals(expected, AppIconOption.entries.associateWith { it.iconResource })
    }
}
