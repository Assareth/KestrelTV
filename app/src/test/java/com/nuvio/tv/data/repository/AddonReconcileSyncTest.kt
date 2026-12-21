package com.nuvio.tv.data.repository

import android.content.Context
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.sync.AddonSyncService
import com.nuvio.tv.data.local.AddonPreferences
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.data.remote.dto.AddonManifestDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class AddonReconcileSyncTest {

    @Test
    fun `reconcileWithRemoteAddonUrls allows primary profile write and replaces case-sensitive url`() = runTest {
        val localUrls = MutableStateFlow(listOf("https://addon.example/abcd"))
        val preferences = mockk<AddonPreferences> {
            every { installedAddonUrls } returns localUrls
            every { userSetNames } returns flowOf(emptyMap())
            every { addonEnabledStates } returns flowOf(emptyMap())
            coEvery { setAddonOrder(any(), any()) } returns true
        }
        val api = mockk<AddonApi>()
        coEvery { api.getManifest(any()) } returns Response.success(
            AddonManifestDto(id = "test-addon", name = "Test Addon", version = "1.0.0")
        )

        val repository = AddonRepositoryImpl(
            api = api,
            preferences = preferences,
            addonSyncService = mockk<AddonSyncService>(relaxed = true),
            authManager = mockk<AuthManager>(relaxed = true),
            context = mockk<Context>(relaxed = true),
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            clock = { 1_000L }
        )

        repository.reconcileWithRemoteAddonUrls(
            remoteUrls = listOf("https://addon.example/AbCd"),
            removeMissingLocal = true
        )

        coVerify(exactly = 1) {
            preferences.setAddonOrder(
                urls = listOf("https://addon.example/AbCd"),
                allowPrimaryProfileWrite = true
            )
        }
    }

    @Test
    fun `refreshEnabledAddonManifests fetches even when cache is fresh`() = runTest {
        val addonUrl = "https://addon.example"
        val calls = AtomicInteger()
        val preferences = mockk<AddonPreferences> {
            every { installedAddonUrls } returns flowOf(listOf(addonUrl))
            every { userSetNames } returns flowOf(emptyMap())
            every { addonEnabledStates } returns flowOf(mapOf(addonUrl to true))
        }
        val api = mockk<AddonApi>()
        coEvery { api.getManifest(any()) } coAnswers {
            val count = calls.incrementAndGet()
            Response.success(
                AddonManifestDto(id = "test-addon", name = "Test Addon", version = "1.0.$count")
            )
        }

        val repository = AddonRepositoryImpl(
            api = api,
            preferences = preferences,
            addonSyncService = mockk<AddonSyncService>(relaxed = true),
            authManager = mockk<AuthManager>(relaxed = true),
            context = mockk<Context>(relaxed = true),
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            clock = { 1_000L }
        )

        // Warm the cache on the initial flow emission.
        repository.getInstalledAddons().first { list -> list.singleOrNull()?.version == "1.0.1" }
        val beforeRefresh = calls.get()
        assertEquals(1, beforeRefresh)

        // Clock did not advance at all, so the cache is still completely fresh.
        repository.refreshEnabledAddonManifests()

        assertEquals(beforeRefresh + 1, calls.get())
    }
}
