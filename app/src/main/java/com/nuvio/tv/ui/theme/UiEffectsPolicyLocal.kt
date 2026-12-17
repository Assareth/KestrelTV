package com.nuvio.tv.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.nuvio.tv.core.performance.UiEffectsPolicy

val LocalUiEffectsPolicy = staticCompositionLocalOf { UiEffectsPolicy.Unrestricted }
