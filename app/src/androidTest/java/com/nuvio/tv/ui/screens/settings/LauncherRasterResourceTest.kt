package com.nuvio.tv.ui.screens.settings

import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.AppIconOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherRasterResourceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun iconPickerOptionsResolveToDecodableBitmapResources() {
        AppIconOption.entries.forEach { option ->
            val drawable = context.getDrawable(option.iconResource)
            assertNotNull(option.name, drawable)
            assertTrue(option.name, drawable is BitmapDrawable)
            val bitmap = BitmapFactory.decodeResource(context.resources, option.iconResource)
            assertNotNull(option.name, bitmap)
            assertEquals(option.name, 192, bitmap.width)
            assertEquals(option.name, 192, bitmap.height)
        }
    }

    @Test
    fun channelLogoResourceDecodesWithoutAdaptiveIconWrapper() {
        val drawable = context.getDrawable(R.drawable.ic_launcher_raster)
        assertNotNull(drawable)
        assertTrue(drawable is BitmapDrawable)
        val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_raster)
        assertNotNull(bitmap)
        assertEquals(192, bitmap.width)
        assertEquals(192, bitmap.height)
    }

    @Test
    fun launcherMipmapsRemainAdaptiveOnApi26Plus() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val launcherIcons =
            listOf(
                R.mipmap.ic_launcher,
                R.mipmap.ic_launcher_arctic_blue,
                R.mipmap.ic_launcher_emerald,
                R.mipmap.ic_launcher_rose_gold,
                R.mipmap.ic_launcher_copper,
                R.mipmap.ic_launcher_graphite,
            )
        launcherIcons.forEach { iconRes ->
            val drawable = context.getDrawable(iconRes)
            assertNotNull(drawable)
            assertFalse(drawable is BitmapDrawable)
            assertEquals("AdaptiveIconDrawable", drawable!!.javaClass.simpleName)
        }
    }
}
