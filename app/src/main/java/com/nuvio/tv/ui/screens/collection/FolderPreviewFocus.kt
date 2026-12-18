package com.nuvio.tv.ui.screens.collection

import com.nuvio.tv.domain.model.MetaPreview

internal class FolderPreviewFocus(private val request: (MetaPreview, String?) -> Unit) {
    private var classicFocusedId: String? = null
    var activeId: String? = null
        private set
    var version = 0L
        private set

    fun cancel() {
        // Retain focus across policy recovery; recomposition is not a new interaction.
        activeId = null
        version++
    }

    fun activate(id: String) {
        if (activeId != id) {
            activeId = id
            version++
        }
    }

    fun focusClassic(id: String, allowed: Boolean, enriched: MetaPreview?) {
        if (allowed && classicFocusedId == id) return
        classicFocusedId = id
        if (!allowed) {
            cancel()
            return
        }
        activate(id)
        if (enriched != null) request(enriched, enriched.trailerYtIds.firstOrNull())
    }
}
