package com.nuvio.tv.ui.util

import com.nuvio.tv.core.performance.SpoilerMaskMode
import org.junit.Assert.*
import org.junit.Test

class SpoilerImageRequestTest {
    @Test fun opaqueSkipsRequestFactoryAndBlur() {
        assertNull(spoilerImageRequest(SpoilerMaskMode.OPAQUE) { error("unexpected image") })
        assertEquals(true, spoilerImageRequest(SpoilerMaskMode.BLUR) { it })
        assertEquals(false, spoilerImageRequest(SpoilerMaskMode.NONE) { it })
    }
}
