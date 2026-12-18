package com.nuvio.tv.core.optimization

import android.content.Context
import com.nuvio.tv.core.auth.hasConfiguredBackend
import com.nuvio.tv.data.local.MemberCatalogStorage
import com.nuvio.tv.data.remote.supabase.AvatarRepository
import com.nuvio.tv.data.remote.supabase.ProfileBackgroundRepository
import com.nuvio.tv.domain.model.ServerCapabilities
import com.nuvio.tv.domain.model.ServerConfiguration
import com.nuvio.tv.ui.theme.NuvioFocus
import com.nuvio.tv.ui.theme.NuvioMotion
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KestrelOptimizationTest {
    private fun config(
        backendUrl: String,
        publishableKey: String
    ) = ServerConfiguration(
        backendUrl = backendUrl,
        publishableKey = publishableKey,
        capabilities = ServerCapabilities(
            emailPasswordAuth = false,
            tvLogin = true,
            watchParty = false
        ),
        isCustom = false
    )

    @Test
    fun `hasConfiguredBackend requires valid url and non-blank publishable key`() {
        assertFalse(config(backendUrl = "", publishableKey = "anon-key").hasConfiguredBackend())
        assertFalse(config(backendUrl = "not-a-url", publishableKey = "anon-key").hasConfiguredBackend())
        assertFalse(config(backendUrl = "https://example.supabase.co", publishableKey = "   ").hasConfiguredBackend())
        assertTrue(config(backendUrl = "https://example.supabase.co", publishableKey = "anon-key").hasConfiguredBackend())
    }

    @Test
    fun `avatar repository returns empty without touching postgrest when backend is unconfigured`() = runTest {
        val strictPostgrest = mockk<Postgrest>()
        val strictStorage = mockk<Storage>()
        val storage = mockk<MemberCatalogStorage>(relaxed = true)
        val context = mockk<Context>(relaxed = true)
        val repository = AvatarRepository(
            postgrest = strictPostgrest,
            storage = strictStorage,
            serverConfiguration = config(backendUrl = "", publishableKey = ""),
            memberCatalogStorage = storage,
            context = context
        )

        val items = repository.getAvatarCatalog(hasMemberAccess = true)
        assertTrue(items.isEmpty())
    }

    @Test
    fun `profile background repository skips remote rpc when backend is unconfigured`() {
        val strictPostgrest = mockk<Postgrest>()
        val strictStorage = mockk<Storage>()
        val storage = mockk<MemberCatalogStorage>(relaxed = true)
        val context = mockk<Context>(relaxed = true)
        val repository = ProfileBackgroundRepository(
            postgrest = strictPostgrest,
            storage = strictStorage,
            serverConfiguration = config(backendUrl = "", publishableKey = ""),
            memberCatalogStorage = storage,
            context = context
        )

        repository.ensureLoaded()
        assertTrue(repository.catalog.value.isEmpty())
    }

    @Test
    fun `motion and focus tokens disable decorative animation delays and scaling`() {
        val durations = NuvioMotion.tokens.durations
        assertEquals(0, durations.instant)
        assertEquals(0, durations.quick)
        assertEquals(0, durations.fast)
        assertEquals(0, durations.medium)
        assertEquals(0, durations.slow)
        assertEquals(0, durations.overlay)
        assertEquals(0, durations.sidebarLabelIn)
        assertEquals(0, durations.sidebarLabelOut)
        assertEquals(0, durations.sidebarPanelIn)
        assertEquals(0, durations.sidebarPanelOut)
        assertEquals(0, durations.sidebarBloomOut)
        assertEquals(0, durations.sidebarEnter)
        assertEquals(0, durations.sidebarExit)
        assertEquals(0, durations.hero)
        assertEquals(0, durations.shimmer)

        assertEquals(1f, NuvioMotion.tokens.focusScale)
        assertEquals(1f, NuvioMotion.tokens.selectedScale)
        assertEquals(1f, NuvioMotion.tokens.pressedScale)
        assertEquals(1f, NuvioMotion.tokens.reducedMotionScale)
        assertEquals(1f, NuvioFocus.tokens.scale)
        assertEquals(1f, NuvioFocus.tokens.subtleScale)
        assertEquals(1f, NuvioFocus.tokens.pressedScale)
        assertEquals(1f, NuvioFocus.tokens.disabledScale)
    }
}
