package com.nuvio.tv.ui.theme

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.nuvio.tv.core.performance.UiEffectsPolicy

// Cached row states outlive their composition. Keep the budget live without resetting scroll/focus.
internal val LocalNestedPrefetchCount = staticCompositionLocalOf<State<Int>> {
    mutableStateOf(UiEffectsPolicy.Unrestricted.nestedPrefetchItemCount)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberPolicyPrefetchStrategy(): LazyListPrefetchStrategy {
    val count = LocalNestedPrefetchCount.current
    return remember(count) { policyPrefetchStrategy(count) }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun policyPrefetchStrategy(count: State<Int>): LazyListPrefetchStrategy {
    val standard = LazyListPrefetchStrategy()
    return object : LazyListPrefetchStrategy {
        override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) {
            if (count.value > 0) with(standard) { onScroll(delta, layoutInfo) }
        }

        override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) {
            if (count.value > 0) with(standard) { onVisibleItemsUpdated(layoutInfo) }
        }

        override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) {
            repeat(count.value) { schedulePrecomposition(firstVisibleItemIndex + it) }
        }
    }
}
