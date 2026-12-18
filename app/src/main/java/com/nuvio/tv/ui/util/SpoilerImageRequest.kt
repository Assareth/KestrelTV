package com.nuvio.tv.ui.util

import com.nuvio.tv.core.performance.SpoilerMaskMode

internal inline fun <T : Any> spoilerImageRequest(
    mask: SpoilerMaskMode,
    build: (blur: Boolean) -> T,
): T? = if (mask == SpoilerMaskMode.OPAQUE) null else build(mask == SpoilerMaskMode.BLUR)
