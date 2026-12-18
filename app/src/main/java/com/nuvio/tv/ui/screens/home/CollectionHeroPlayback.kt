package com.nuvio.tv.ui.screens.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class CollectionHeroPlayback {
    private var suppressedKey by mutableStateOf<String?>(null)

    fun onPolicyChanged(key: String?, allowed: Boolean) {
        if (!allowed && key != null) suppress(key)
    }

    fun suppress(key: String) {
        suppressedKey = key
    }

    fun canPlay(
        key: String?,
        allowed: Boolean,
    ): Boolean = allowed && key != null && key != suppressedKey
}
