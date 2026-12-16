@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.performance.PerformanceProfile
import com.nuvio.tv.core.performance.PerformanceTier
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.NuvioTheme

internal object PerformanceProfileTestTags {
    const val ROW = "performance_profile_row"
    const val DIALOG_STATUS = "performance_profile_dialog_status"
    const val DIALOG_SELECTED = "performance_profile_dialog_selected"
    const val DIALOG_APPLIED = "performance_profile_dialog_applied"
    const val DIALOG_TEMPORARY = "performance_profile_dialog_temporary"
    const val DIALOG_DEVICE_LIMIT = "performance_profile_dialog_device_limit"
    const val DIALOG_SAVE_ERROR = "performance_profile_dialog_save_error"
    const val SAVE_ERROR = "performance_profile_save_error"

    fun option(profile: PerformanceProfile): String = "performance_profile_option_${profile.name}"
}

@Composable
internal fun PerformanceProfileSetting(
    modifier: Modifier = Modifier,
    viewModel: PerformanceProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PerformanceProfileSettingContent(
        state = state,
        onProfileSelected = viewModel::selectProfile,
        modifier = modifier,
    )
}

@Composable
internal fun PerformanceProfileSettingContent(
    state: PerformanceProfileUiState,
    onProfileSelected: (PerformanceProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    var restoreRowFocus by remember { mutableStateOf(false) }
    val rowFocusRequester = remember { FocusRequester() }
    val selectedLabel = stringResource(state.selectedProfile.labelRes())
    val appliedLabel = stringResource(state.effectiveTier.labelRes())
    val subtitle =
        when {
            state.temporaryReduction -> stringResource(R.string.performance_profile_temporary_reduction, appliedLabel)
            state.deviceLimited -> stringResource(R.string.performance_profile_device_limit, appliedLabel)
            else -> stringResource(R.string.performance_profile_applied_value, appliedLabel)
        }

    LaunchedEffect(showDialog) {
        if (!showDialog && restoreRowFocus) {
            restoreRowFocus = false
            rowFocusRequester.requestFocusAfterFrames()
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SettingsActionRow(
            title = stringResource(R.string.performance_profile_title),
            subtitle = subtitle,
            value = selectedLabel,
            onClick = { showDialog = true },
            modifier =
                Modifier
                    .focusRequester(rowFocusRequester)
                    .testTag(PerformanceProfileTestTags.ROW),
        )
        if (state.saveFailed) {
            Text(
                text = stringResource(R.string.performance_profile_save_error),
                style = MaterialTheme.typography.bodySmall,
                color = NuvioTheme.colors.Error,
                modifier =
                    Modifier
                        .padding(start = 18.dp, top = NuvioTheme.spacing.xs)
                        .testTag(PerformanceProfileTestTags.SAVE_ERROR),
            )
        }
    }

    if (showDialog) {
        PerformanceProfileDialog(
            state = state,
            onOptionSelected = { profile ->
                onProfileSelected(profile)
                restoreRowFocus = true
                showDialog = false
            },
            onDismiss = {
                restoreRowFocus = true
                showDialog = false
            },
        )
    }
}

@Composable
private fun PerformanceProfileDialog(
    state: PerformanceProfileUiState,
    onOptionSelected: (PerformanceProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val options =
        listOf(
            SettingsPickerOption(
                value = PerformanceProfile.AUTO,
                title = stringResource(PerformanceProfile.AUTO.labelRes()),
                description = stringResource(PerformanceProfile.AUTO.descriptionRes()),
                testTag = PerformanceProfileTestTags.option(PerformanceProfile.AUTO),
            ),
            SettingsPickerOption(
                value = PerformanceProfile.ULTRA_LITE,
                title = stringResource(PerformanceProfile.ULTRA_LITE.labelRes()),
                description = stringResource(PerformanceProfile.ULTRA_LITE.descriptionRes()),
                testTag = PerformanceProfileTestTags.option(PerformanceProfile.ULTRA_LITE),
            ),
            SettingsPickerOption(
                value = PerformanceProfile.LITE,
                title = stringResource(PerformanceProfile.LITE.labelRes()),
                description = stringResource(PerformanceProfile.LITE.descriptionRes()),
                testTag = PerformanceProfileTestTags.option(PerformanceProfile.LITE),
            ),
            SettingsPickerOption(
                value = PerformanceProfile.BALANCED,
                title = stringResource(PerformanceProfile.BALANCED.labelRes()),
                description = stringResource(PerformanceProfile.BALANCED.descriptionRes()),
                testTag = PerformanceProfileTestTags.option(PerformanceProfile.BALANCED),
            ),
            SettingsPickerOption(
                value = PerformanceProfile.PERFORMANCE,
                title = stringResource(PerformanceProfile.PERFORMANCE.labelRes()),
                description = stringResource(PerformanceProfile.PERFORMANCE.descriptionRes()),
                testTag = PerformanceProfileTestTags.option(PerformanceProfile.PERFORMANCE),
            ),
        )
    val selectedLabel = stringResource(state.selectedProfile.labelRes())
    val appliedLabel = stringResource(state.effectiveTier.labelRes())
    SettingsSingleChoiceDialog(
        title = stringResource(R.string.performance_profile_title),
        subtitle = stringResource(R.string.performance_profile_subtitle),
        options = options,
        selectedValue = state.selectedProfile,
        onOptionSelected = onOptionSelected,
        onDismiss = onDismiss,
        width = 520.dp,
        maxHeight = 320.dp,
        headerContent = {
            PerformanceProfileStatusHeader(
                state = state,
                selectedLabel = selectedLabel,
                appliedLabel = appliedLabel,
            )
        },
    )
}

@Composable
private fun PerformanceProfileStatusHeader(
    state: PerformanceProfileUiState,
    selectedLabel: String,
    appliedLabel: String,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(PerformanceProfileTestTags.DIALOG_STATUS),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.performance_profile_selected_value, selectedLabel),
            style = MaterialTheme.typography.bodyMedium,
            color = NuvioTheme.colors.TextPrimary,
            modifier = Modifier.testTag(PerformanceProfileTestTags.DIALOG_SELECTED),
        )
        Text(
            text = stringResource(R.string.performance_profile_applied_value, appliedLabel),
            style = MaterialTheme.typography.bodyMedium,
            color = NuvioTheme.colors.TextPrimary,
            modifier = Modifier.testTag(PerformanceProfileTestTags.DIALOG_APPLIED),
        )
        if (state.temporaryReduction) {
            Text(
                text = stringResource(R.string.performance_profile_temporary_reduction_detail),
                style = MaterialTheme.typography.bodySmall,
                color = NuvioTheme.colors.Primary,
                modifier = Modifier.testTag(PerformanceProfileTestTags.DIALOG_TEMPORARY),
            )
        } else if (state.deviceLimited) {
            Text(
                text = stringResource(R.string.performance_profile_device_limit, appliedLabel),
                style = MaterialTheme.typography.bodySmall,
                color = NuvioTheme.colors.TextSecondary,
                modifier = Modifier.testTag(PerformanceProfileTestTags.DIALOG_DEVICE_LIMIT),
            )
        }
        if (state.saveFailed) {
            Text(
                text = stringResource(R.string.performance_profile_save_error),
                style = MaterialTheme.typography.bodySmall,
                color = NuvioTheme.colors.Error,
                modifier = Modifier.testTag(PerformanceProfileTestTags.DIALOG_SAVE_ERROR),
            )
        }
    }
}

@StringRes
internal fun PerformanceProfile.labelRes(): Int =
    when (this) {
        PerformanceProfile.AUTO -> R.string.performance_profile_auto
        PerformanceProfile.ULTRA_LITE -> R.string.performance_profile_ultra_lite
        PerformanceProfile.LITE -> R.string.performance_profile_lite
        PerformanceProfile.BALANCED -> R.string.performance_profile_balanced
        PerformanceProfile.PERFORMANCE -> R.string.performance_profile_performance
    }

@StringRes
internal fun PerformanceProfile.descriptionRes(): Int =
    when (this) {
        PerformanceProfile.AUTO -> R.string.performance_profile_auto_description
        PerformanceProfile.ULTRA_LITE -> R.string.performance_profile_ultra_lite_description
        PerformanceProfile.LITE -> R.string.performance_profile_lite_description
        PerformanceProfile.BALANCED -> R.string.performance_profile_balanced_description
        PerformanceProfile.PERFORMANCE -> R.string.performance_profile_performance_description
    }

@StringRes
internal fun PerformanceTier.labelRes(): Int =
    when (this) {
        PerformanceTier.ULTRA_LITE -> R.string.performance_profile_ultra_lite
        PerformanceTier.LITE -> R.string.performance_profile_lite
        PerformanceTier.BALANCED -> R.string.performance_profile_balanced
        PerformanceTier.PERFORMANCE -> R.string.performance_profile_performance
    }
