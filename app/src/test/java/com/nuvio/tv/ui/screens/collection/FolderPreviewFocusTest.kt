package com.nuvio.tv.ui.screens.collection

import com.nuvio.tv.domain.model.MetaPreview
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Test

class FolderPreviewFocusTest {
    @Test fun deniedFocusDisarmsPendingEnrichmentBeforeCancellationEffect() {
        val preview = FolderPreviewFocus { _, _ -> error("unexpected request") }
        preview.focusClassic("a", true, null)
        preview.focusClassic("a", false, null)
        preview.focusClassic("a", true, null)
        assertNull(preview.activeId)
    }

    @Test fun recoveryWaitsForFocusAndReusesEnrichedTrailer() {
        val cache = listOf("a", "b").associateWith { key ->
            mockk<MetaPreview> {
                every { id } returns key
                every { trailerYtIds } returns listOf("yt-$key")
            }
        }
        val requests = mutableListOf<String?>()
        val preview = FolderPreviewFocus { _, fallback -> requests.add(fallback) }
        preview.focusClassic("a", true, cache["a"])
        val originalVersion = preview.version
        preview.cancel()
        assertNull(preview.activeId)
        preview.focusClassic("a", false, cache["a"])
        preview.focusClassic("a", true, cache["a"])
        assertEquals(listOf("yt-a"), requests)
        preview.focusClassic("b", true, cache["b"])
        assertEquals(listOf("yt-a", "yt-b"), requests)
        assertEquals("b", preview.activeId)
        preview.focusClassic("a", true, cache["a"])
        assertNotEquals(originalVersion, preview.version)
        preview.focusClassic("c", true, null)
        assertEquals("c", preview.activeId)
        assertEquals(listOf("yt-a", "yt-b", "yt-a"), requests)
    }
}
