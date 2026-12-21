package com.nuvio.tv.data.local

import android.content.Context
import com.nuvio.tv.core.profile.ProfileManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ContinueWatchingEnrichmentCacheTest {

    private lateinit var tempDir: File
    private lateinit var cacheDir: File
    private lateinit var cache: ContinueWatchingEnrichmentCache

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("cw_enrichment_cache_test").toFile()
        cacheDir = File(tempDir, "cw_enrichment").apply { mkdirs() }
        val context = mockk<Context>(relaxed = true) {
            every { filesDir } returns tempDir
        }
        val profileManager = mockk<ProfileManager>(relaxed = true) {
            every { activeProfileId } returns MutableStateFlow(1)
        }
        cache = ContinueWatchingEnrichmentCache(context, profileManager)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `drops legacy obfuscated next-up and in-progress cache entries missing contentId`() = runTest {
        File(cacheDir, "nextup_1.json").writeText("""[{"a":"tt1234567","b":"movie"}]""")
        File(cacheDir, "inprogress_1.json").writeText("""[{"a":"tt1234567","b":"movie"}]""")

        assertTrue(cache.getNextUpSnapshot().isEmpty())
        assertTrue(cache.getInProgressSnapshot().isEmpty())
    }

    @Test
    fun `replaces null genres with emptyList when deserializing valid entries`() = runTest {
        File(cacheDir, "nextup_1.json").writeText(
            """[{"contentId":"tt1234567","contentType":"series","name":"Show","videoId":"tt1234567:1:1","season":1,"episode":1,"lastWatched":100,"sortTimestamp":100}]"""
        )
        File(cacheDir, "inprogress_1.json").writeText(
            """[{"contentId":"tt7654321","contentType":"movie","name":"Movie","videoId":"tt7654321","position":10,"duration":100,"lastWatched":200}]"""
        )

        val nextUp = cache.getNextUpSnapshot()
        val inProgress = cache.getInProgressSnapshot()

        assertEquals(1, nextUp.size)
        assertEquals("tt1234567", nextUp.single().contentId)
        assertEquals(emptyList<String>(), nextUp.single().genres)

        assertEquals(1, inProgress.size)
        assertEquals("tt7654321", inProgress.single().contentId)
        assertEquals(emptyList<String>(), inProgress.single().genres)
    }
}
