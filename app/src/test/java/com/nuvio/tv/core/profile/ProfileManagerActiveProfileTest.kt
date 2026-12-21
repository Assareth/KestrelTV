package com.nuvio.tv.core.profile

import android.content.Context
import com.nuvio.tv.data.local.ProfileDataStore
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.domain.model.UserProfile
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProfileManagerActiveProfileTest {

    @Test
    fun `setActiveProfile suspends until activeProfileId reflects new profile`() = runBlocking {
        val activeFlow = MutableStateFlow(1)
        val profilesFlow = MutableStateFlow(
            listOf(
                UserProfile(id = 1, name = "Profile 1", avatarColorHex = "#1E88E5"),
                UserProfile(id = 2, name = "Profile 2", avatarColorHex = "#E53935")
            )
        )
        val profileDataStore = mockk<ProfileDataStore>(relaxed = true) {
            every { profilesList } returns profilesFlow
            every { activeProfileId } returns activeFlow
            every { hasEverSelectedProfile } returns flowOf(true)
            every { rememberLastProfileEnabled } returns flowOf(false)
            every { confirmExitEnabled } returns flowOf(false)
            every { startupSplashEnabled } returns flowOf(true)
        }
        // Simulate DataStore write returning before the Flow collector has emitted the new ID.
        coEvery { profileDataStore.setActiveProfile(2) } returns Unit

        val manager = ProfileManager(
            profileDataStore = profileDataStore,
            factory = mockk<ProfileDataStoreFactory>(relaxed = true),
            credentialStores = emptySet(),
            context = mockk<Context>(relaxed = true)
        )
        manager.profiles.first { it.size == 2 }

        val selectJob = async { manager.setActiveProfile(2) }
        delay(50)
        assertFalse("setActiveProfile should wait for activeProfileId to emit 2", selectJob.isCompleted)

        activeFlow.value = 2
        withTimeout(2_000) { selectJob.await() }
        assertEquals(2, manager.activeProfileId.value)
    }
}
