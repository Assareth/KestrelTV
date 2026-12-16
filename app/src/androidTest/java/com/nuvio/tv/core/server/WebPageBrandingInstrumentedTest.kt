package com.nuvio.tv.core.server

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.tv.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WebPageBrandingInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun localWebPagesUseKestrelTVBranding() {
        val appName = context.getString(R.string.app_name)
        val pages =
            mapOf(
                "addons" to AddonWebPage.getHtml(context),
                "repositories" to RepositoryWebPage.getHtml(context),
                "debrid" to DebridFormatterWebPage.html(context),
                "customPoster" to CustomPosterWebPage.html(context),
                "streamBadge" to StreamBadgeWebPage.html(context),
            )

        pages.forEach { (name, html) ->
            assertTrue(name, html.contains(appName))
            assertFalse(name, html.contains("NuvioTV"))
            if (name != "customPoster") {
                assertTrue(name, html.contains("alt=\"$appName\""))
            }
        }
        assertEquals("KestrelTV", appName)
    }
}
