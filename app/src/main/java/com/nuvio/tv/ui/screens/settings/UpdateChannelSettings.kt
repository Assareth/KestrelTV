package com.nuvio.tv.ui.screens.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.R
import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.updater.UpdateViewModel

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun UpdateChannelSettings(
    initialFocusRequester: FocusRequester?,
    modifier: Modifier = Modifier
) {
    if (!AppFeaturePolicy.inAppUpdatesEnabled) return
    val context = LocalContext.current
    val viewModel: UpdateViewModel = hiltViewModel(context as ComponentActivity)
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val currentVersionValue = stringResource(
        R.string.about_current_version_value,
        BuildConfig.VERSION_NAME,
        BuildConfig.VERSION_CODE
    )
    val availableUpdateTag = extractUpdateTag(state.update)
    val checkSubtitle = when {
        state.isChecking -> stringResource(R.string.update_checking)
        state.isUpdateAvailable && !availableUpdateTag.isNullOrBlank() -> stringResource(
            R.string.about_check_updates_available,
            availableUpdateTag
        )
        state.isUpdateAvailable -> stringResource(R.string.update_available)
        else -> stringResource(R.string.about_check_updates_subtitle)
    }

    val firstFocusableModifier = modifier.then(
        if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester)
        else Modifier
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)
    ) {
        Text(
            text = if (NuvioTheme.settingsUiStyle == SettingsUiStyle.CLASSIC) {
                stringResource(R.string.about_updates_section)
            } else {
                stringResource(R.string.about_updates_section).uppercase()
            },
            style = if (NuvioTheme.settingsUiStyle == SettingsUiStyle.CLASSIC) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.labelMedium
            },
            letterSpacing = if (NuvioTheme.settingsUiStyle == SettingsUiStyle.CLASSIC) 0.sp else 1.2.sp,
            color = if (NuvioTheme.settingsUiStyle == SettingsUiStyle.CLASSIC) {
                NuvioTheme.colors.TextPrimary
            } else {
                NuvioTheme.colors.TextTertiary
            },
            modifier = Modifier.padding(
                start = NuvioTheme.spacing.sm,
                top = NuvioTheme.spacing.xs,
                bottom = NuvioTheme.spacing.xxs
            )
        )

        SettingsActionRow(
            title = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
            subtitle = null,
            value = currentVersionValue,
            trailingIcon = Icons.Default.Info,
            enabled = false,
            onClick = {}
        )

        SettingsToggleRow(
            title = stringResource(R.string.about_update_startup_check_title),
            subtitle = stringResource(R.string.about_update_startup_check_subtitle),
            checked = state.updateBannerEnabled,
            onToggle = {
                viewModel.setUpdateBannerEnabled(!state.updateBannerEnabled)
            },
            modifier = firstFocusableModifier
        )

        SettingsActionRow(
            title = stringResource(R.string.about_check_updates),
            subtitle = checkSubtitle,
            value = availableUpdateTag?.takeIf { state.isUpdateAvailable && !state.isChecking },
            valueColor = NuvioTheme.colors.Secondary,
            trailingIcon = Icons.Default.Refresh,
            enabled = !state.isChecking,
            onClick = {
                viewModel.checkForUpdates(force = true, showNoUpdateFeedback = true)
            }
        )
    }
}

private fun extractUpdateTag(update: Any?): String? {
    if (update == null) return null
    return runCatching {
        update.javaClass.getMethod("getTag").invoke(update) as? String
    }.getOrNull()
}
