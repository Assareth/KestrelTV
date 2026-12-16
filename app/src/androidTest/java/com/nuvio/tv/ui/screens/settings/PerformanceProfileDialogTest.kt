package com.nuvio.tv.ui.screens.settings

import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.tv.R
import com.nuvio.tv.core.performance.MemoryPressure
import com.nuvio.tv.core.performance.PerformanceProfile
import com.nuvio.tv.core.performance.PerformanceTier
import com.nuvio.tv.ui.theme.NuvioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PerformanceProfileDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test
    fun rowShowsSelectedProfileAndAppliedLevelSeparately() {
        setContent(
            PerformanceProfileUiState(
                selectedProfile = PerformanceProfile.AUTO,
                effectiveTier = PerformanceTier.BALANCED,
                deviceTier = PerformanceTier.BALANCED,
            ),
        )

        composeRule.onNodeWithText(context.getString(R.string.performance_profile_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.performance_profile_auto)).assertIsDisplayed()
        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.performance_profile_applied_value,
                    context.getString(R.string.performance_profile_balanced),
                ),
            ).assertIsDisplayed()
    }

    @Test
    fun temporaryReductionIsExplainedOnlyWhenActuallyActive() {
        setContent(
            PerformanceProfileUiState(
                selectedProfile = PerformanceProfile.BALANCED,
                effectiveTier = PerformanceTier.LITE,
                deviceTier = PerformanceTier.BALANCED,
                memoryPressure = MemoryPressure.MODERATE,
                temporaryReduction = true,
            ),
        )

        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.performance_profile_temporary_reduction,
                    context.getString(R.string.performance_profile_lite),
                ),
            ).assertIsDisplayed()

        openDialog()
        composeRule.onNodeWithTag(PerformanceProfileTestTags.DIALOG_TEMPORARY).assertIsDisplayed()
    }

    @Test
    fun nonActivePressureDoesNotShowTemporaryExplanation() {
        setContent(
            PerformanceProfileUiState(
                selectedProfile = PerformanceProfile.BALANCED,
                effectiveTier = PerformanceTier.BALANCED,
                deviceTier = PerformanceTier.BALANCED,
                memoryPressure = MemoryPressure.NONE,
                temporaryReduction = false,
            ),
        )

        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.performance_profile_temporary_reduction,
                    context.getString(R.string.performance_profile_lite),
                ),
            ).assertDoesNotExist()
        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.performance_profile_applied_value,
                    context.getString(R.string.performance_profile_balanced),
                ),
            ).assertIsDisplayed()

        openDialog()
        composeRule.onNodeWithTag(PerformanceProfileTestTags.DIALOG_TEMPORARY).assertDoesNotExist()
    }

    @Test
    fun dialogFocusesCurrentChoiceAndBackDismissesWithoutChangingSelection() {
        val selections = mutableListOf<PerformanceProfile>()
        setContent(
            state =
                PerformanceProfileUiState(
                    selectedProfile = PerformanceProfile.BALANCED,
                    effectiveTier = PerformanceTier.BALANCED,
                    deviceTier = PerformanceTier.PERFORMANCE,
                ),
            onProfileSelected = { selections += it },
        )

        openDialog()
        composeRule
            .onNodeWithTag(PerformanceProfileTestTags.option(PerformanceProfile.BALANCED))
            .assertIsFocused()
            .assertIsDisplayed()
        composeRule
            .onNodeWithTag(PerformanceProfileTestTags.DIALOG_SELECTED)
            .assertTextEquals(
                context.getString(
                    R.string.performance_profile_selected_value,
                    context.getString(R.string.performance_profile_balanced),
                ),
            )
        composeRule
            .onNodeWithTag(PerformanceProfileTestTags.DIALOG_APPLIED)
            .assertTextEquals(
                context.getString(
                    R.string.performance_profile_applied_value,
                    context.getString(R.string.performance_profile_balanced),
                ),
            )

        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(PerformanceProfileTestTags.option(PerformanceProfile.BALANCED))
            .assertDoesNotExist()
        composeRule.onNodeWithTag(PerformanceProfileTestTags.ROW).assertIsFocused()
        composeRule.runOnIdle { assertTrue(selections.isEmpty()) }
    }

    @Test
    fun centerAppliesFocusedChoiceAndReturnsFocusToTheRow() {
        val selections = mutableListOf<PerformanceProfile>()
        setContent(
            state =
                PerformanceProfileUiState(
                    selectedProfile = PerformanceProfile.AUTO,
                    effectiveTier = PerformanceTier.PERFORMANCE,
                    deviceTier = PerformanceTier.PERFORMANCE,
                ),
            onProfileSelected = { selections += it },
        )

        openDialog()
        composeRule.onNodeWithTag(PerformanceProfileTestTags.option(PerformanceProfile.AUTO)).assertIsFocused()

        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule
            .onNodeWithTag(PerformanceProfileTestTags.option(PerformanceProfile.ULTRA_LITE))
            .assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(PerformanceProfileTestTags.option(PerformanceProfile.ULTRA_LITE))
            .assertDoesNotExist()
        composeRule.onNodeWithTag(PerformanceProfileTestTags.ROW).assertIsFocused()
        composeRule.runOnIdle {
            assertEquals(listOf(PerformanceProfile.ULTRA_LITE), selections)
        }
    }

    @Test
    fun saveErrorIsShownAfterFailedPersistence() {
        setContent(
            PerformanceProfileUiState(
                selectedProfile = PerformanceProfile.LITE,
                effectiveTier = PerformanceTier.LITE,
                deviceTier = PerformanceTier.PERFORMANCE,
                saveFailed = true,
            ),
        )

        composeRule.onNodeWithTag(PerformanceProfileTestTags.SAVE_ERROR).assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.performance_profile_save_error))
            .assertIsDisplayed()
    }

    private fun openDialog() {
        val row = composeRule.onNodeWithTag(PerformanceProfileTestTags.ROW).assertIsDisplayed()
        row.performSemanticsAction(SemanticsActions.RequestFocus)
        row.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
    }

    private fun setContent(
        state: PerformanceProfileUiState,
        onProfileSelected: (PerformanceProfile) -> Unit = {},
    ) {
        composeRule.setContent {
            NuvioTheme {
                PerformanceProfileSettingContent(
                    state = state,
                    onProfileSelected = onProfileSelected,
                )
            }
        }
    }
}
