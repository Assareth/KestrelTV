package com.nuvio.tv.ui.screens.home

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.tv.LocalContentFocusRequester
import com.nuvio.tv.LocalOpenSidebar
import com.nuvio.tv.LocalSidebarExpanded
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.NuvioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeEmptyFocusTest {
    @get:Rule
    val composeRule = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val openSidebarLabel get() = context.getString(R.string.cd_expand_sidebar)

    @Test
    fun emptyHomeFocusesVisibleOpenSidebarActionAndInvokesSidebar() {
        var openRequests = 0
        composeRule.setContent {
            NuvioTheme {
                val contentFocusRequester = remember { FocusRequester() }
                CompositionLocalProvider(
                    LocalContentFocusRequester provides contentFocusRequester,
                    LocalOpenSidebar provides { openRequests++ },
                    LocalSidebarExpanded provides false,
                ) {
                    HomeEmptyMessage(message = "No catalog addons installed")
                }
            }
        }

        composeRule
            .onNodeWithText(openSidebarLabel)
            .assertIsDisplayed()
            .assertIsFocused()
            .performKeyInput { pressKey(Key.DirectionCenter) }

        composeRule.runOnIdle { assertEquals(1, openRequests) }
    }

    @Test
    fun emptyHomeLeavesSidebarFocusAloneAndRestoresItsActionAfterCollapse() {
        var sidebarExpanded by mutableStateOf(false)
        var sidebarProxyRequester: FocusRequester? = null
        composeRule.setContent {
            NuvioTheme {
                val contentFocusRequester = remember { FocusRequester() }
                val proxyRequester = remember { FocusRequester() }
                sidebarProxyRequester = proxyRequester
                CompositionLocalProvider(
                    LocalContentFocusRequester provides contentFocusRequester,
                    LocalOpenSidebar provides {},
                    LocalSidebarExpanded provides sidebarExpanded,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        HomeEmptyMessage(message = "No catalog addons installed")
                        Box(
                            modifier =
                                Modifier
                                    .size(10.dp)
                                    .testTag("sidebar-focus-proxy")
                                    .focusRequester(proxyRequester)
                                    .focusable(),
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText(openSidebarLabel).assertIsFocused()

        composeRule.runOnIdle {
            sidebarExpanded = true
            sidebarProxyRequester?.requestFocus()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sidebar-focus-proxy").assertIsFocused()

        composeRule.runOnIdle { sidebarExpanded = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(openSidebarLabel).assertIsFocused()
    }

    @Test
    fun emptyHomeWaitsForLoadingToFinishBeforeRequestingFocus() {
        var focusEnabled by mutableStateOf(false)
        var loadingProxyRequester: FocusRequester? = null
        composeRule.setContent {
            NuvioTheme {
                val contentFocusRequester = remember { FocusRequester() }
                val proxyRequester = remember { FocusRequester() }
                loadingProxyRequester = proxyRequester
                CompositionLocalProvider(
                    LocalContentFocusRequester provides contentFocusRequester,
                    LocalOpenSidebar provides {},
                    LocalSidebarExpanded provides false,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        HomeEmptyMessage(
                            message = "No catalog addons installed",
                            focusEnabled = focusEnabled,
                        )
                        Box(
                            modifier =
                                Modifier
                                    .size(10.dp)
                                    .testTag("loading-focus-proxy")
                                    .focusRequester(proxyRequester)
                                    .focusable(),
                        )
                    }
                }
            }
        }

        composeRule.runOnIdle { loadingProxyRequester?.requestFocus() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("loading-focus-proxy").assertIsFocused()
        composeRule.onNodeWithText(openSidebarLabel).assertIsNotFocused()

        composeRule.runOnIdle { focusEnabled = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(openSidebarLabel).assertIsFocused()
    }

    @Test
    fun errorHomeFocusesRetryAndInvokesRetry() {
        var retries = 0
        composeRule.setContent {
            NuvioTheme {
                val contentFocusRequester = remember { FocusRequester() }
                CompositionLocalProvider(
                    LocalContentFocusRequester provides contentFocusRequester,
                    LocalSidebarExpanded provides false,
                ) {
                    HomeEmptyErrorState(
                        message = "Something went wrong",
                        onRetry = { retries++ },
                    )
                }
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.action_retry))
            .assertIsDisplayed()
            .assertIsFocused()
            .performKeyInput { pressKey(Key.DirectionCenter) }

        composeRule.runOnIdle { assertEquals(1, retries) }
    }
}
