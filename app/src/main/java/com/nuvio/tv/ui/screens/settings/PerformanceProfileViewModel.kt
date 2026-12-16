package com.nuvio.tv.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.di.PerformanceProfileIoDispatcher
import com.nuvio.tv.core.performance.MemoryPressure
import com.nuvio.tv.core.performance.PerformancePolicy
import com.nuvio.tv.core.performance.PerformanceProfile
import com.nuvio.tv.core.performance.PerformanceRuntime
import com.nuvio.tv.core.performance.PerformanceTier
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PerformanceProfileUiState(
    val selectedProfile: PerformanceProfile = PerformanceProfile.AUTO,
    val effectiveTier: PerformanceTier = PerformanceTier.ULTRA_LITE,
    val deviceTier: PerformanceTier = PerformanceTier.ULTRA_LITE,
    val memoryPressure: MemoryPressure = MemoryPressure.NONE,
    val temporaryReduction: Boolean = false,
    val deviceLimited: Boolean = false,
    val saveFailed: Boolean = false,
)

// Display-only classification: applied tier and budget always come from PerformancePolicy.
internal fun performanceProfileUiState(
    selectedProfile: PerformanceProfile,
    policy: PerformancePolicy,
    saveFailed: Boolean = false,
): PerformanceProfileUiState {
    val requestedTier = selectedProfile.toTierOrNull()
    val tierWithoutPressure = requestedTier?.let { PerformanceTier.lower(it, policy.deviceTier) } ?: policy.deviceTier
    val temporaryReduction =
        policy.memoryPressure != MemoryPressure.NONE &&
            policy.effectiveTier.ordinal < tierWithoutPressure.ordinal
    val deviceLimited =
        requestedTier != null &&
            requestedTier.ordinal > policy.deviceTier.ordinal &&
            !temporaryReduction
    return PerformanceProfileUiState(
        selectedProfile = selectedProfile,
        effectiveTier = policy.effectiveTier,
        deviceTier = policy.deviceTier,
        memoryPressure = policy.memoryPressure,
        temporaryReduction = temporaryReduction,
        deviceLimited = deviceLimited,
        saveFailed = saveFailed,
    )
}

@HiltViewModel
class PerformanceProfileViewModel
    @Inject
    constructor(
        private val runtime: PerformanceRuntime,
        @param:PerformanceProfileIoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val _uiState =
            MutableStateFlow(
                performanceProfileUiState(
                    selectedProfile = runtime.selectedProfile.value,
                    policy = runtime.effectivePolicy.value,
                ),
            )
        val uiState: StateFlow<PerformanceProfileUiState> = _uiState.asStateFlow()

        private val saveFailed = MutableStateFlow(false)
        private val selectionMutex = Mutex()

        init {
            viewModelScope.launch {
                combine(runtime.selectedProfile, runtime.effectivePolicy, saveFailed) { selected, policy, failed ->
                    performanceProfileUiState(
                        selectedProfile = selected,
                        policy = policy,
                        saveFailed = failed,
                    )
                }.collect { state -> _uiState.value = state }
            }
        }

        fun selectProfile(profile: PerformanceProfile) {
            if (saveFailed.value) saveFailed.value = false
            viewModelScope.launch {
                selectionMutex.withLock {
                    val persisted =
                        withContext(ioDispatcher) {
                            runtime.selectProfile(profile)
                        }
                    saveFailed.value = !persisted
                }
            }
        }
    }
