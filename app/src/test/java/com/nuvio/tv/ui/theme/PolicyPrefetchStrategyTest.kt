package com.nuvio.tv.ui.theme

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.runtime.mutableStateOf
import io.mockk.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalFoundationApi::class)
class PolicyPrefetchStrategyTest {
    @Test fun independentRowsReadLiveBudgetAtCurrentIndex() {
        val budget = mutableStateOf(2)
        val first = policyPrefetchStrategy(budget)
        val second = policyPrefetchStrategy(budget)
        assertNotSame(first, second)
        val scope = mockk<NestedPrefetchScope>(relaxed = true)
        with(first) { scope.onNestedPrefetch(7) }
        budget.value = 1
        with(second) { scope.onNestedPrefetch(4) }
        budget.value = 0
        with(first) { scope.onNestedPrefetch(7) }
        verifySequence {
            scope.schedulePrecomposition(7)
            scope.schedulePrecomposition(8)
            scope.schedulePrecomposition(4)
        }
    }
}
