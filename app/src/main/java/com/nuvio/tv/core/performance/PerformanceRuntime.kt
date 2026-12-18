package com.nuvio.tv.core.performance

import com.nuvio.tv.data.local.PerformanceProfilePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PerformanceRuntime
    @Inject
    constructor(
        private val preferences: PerformanceProfilePreferences,
        private val signalSource: PerformanceSignalSource,
        private val imageCacheApplier: PerformanceImageCacheApplier,
        private val clock: PerformanceClock,
        private val scheduler: PerformanceDeadlineScheduler,
    ) {
        private val lock = Any()
        private val engine = PerformanceEngine()
        private var state: PerformanceState =
            engine.initial(
                facts = signalSource.readDeviceFacts(),
                requestedProfile = preferences.read(),
            )

        internal val resultCaches = ResultCaches().apply {
            resize(state.policy.effectiveTier, state.policy.memoryPressure)
        }

        private val _selectedProfile = MutableStateFlow(state.policy.requestedProfile)
        private val _effectivePolicy = MutableStateFlow(state.policy)
        private val _advancedSignals = MutableStateFlow(AdvancedSignals())

        val selectedProfile: StateFlow<PerformanceProfile> = _selectedProfile.asStateFlow()
        val effectivePolicy: StateFlow<PerformancePolicy> = _effectivePolicy.asStateFlow()
        val advancedSignals: StateFlow<AdvancedSignals> = _advancedSignals.asStateFlow()

        private var started = false
        private var closed = false
        private var scheduled: PerformanceScheduled? = null
        private var scheduledDeadlineMs: Long? = null

        private val listener =
            PerformanceSignalListener { pressure ->
                onMemoryPressure(pressure)
            }

        init {
            imageCacheApplier.apply(state.policy.image)
        }

        fun start() {
            synchronized(lock) {
                if (closed || started) return
                started = true
                signalSource.register(listener)
                val now = clock.nowMs()
                val observation = observe(MemoryPressure.NONE)
                apply(engine.reduce(state, observation, now), now)
            }
        }

        fun selectProfile(profile: PerformanceProfile): Boolean {
            val persisted = preferences.write(profile)
            synchronized(lock) {
                if (closed) return persisted
                val now = clock.nowMs()
                apply(engine.selectProfile(state, profile, now), now)
            }
            return persisted
        }

        fun setThermalPressure(pressure: ThermalPressure) {
            _advancedSignals.update { it.copy(thermal = pressure) }
        }

        fun setNetworkPressure(pressure: NetworkPressure) {
            _advancedSignals.update { it.copy(network = pressure) }
        }

        fun setFramePressure(pressure: FramePressure) {
            _advancedSignals.update { it.copy(frame = pressure) }
        }

        fun setDecoderFacts(facts: DecoderFacts) {
            _advancedSignals.update { it.copy(decoder = facts) }
        }

        fun close() {
            synchronized(lock) {
                if (closed) return
                closed = true
                scheduled?.cancel()
                scheduled = null
                scheduledDeadlineMs = null
                if (started) {
                    signalSource.unregister()
                    started = false
                }
            }
        }

        private fun onMemoryPressure(pressure: MemoryPressure) {
            synchronized(lock) {
                if (closed || !started) return
                val now = clock.nowMs()
                val observation = observe(pressure)
                apply(engine.reduce(state, observation, now), now)
            }
        }

        private fun onDeadlineFired() {
            synchronized(lock) {
                scheduled = null
                scheduledDeadlineMs = null
                if (closed) return
                val now = clock.nowMs()
                val observation = observe(MemoryPressure.NONE)
                apply(engine.onDeadline(state, observation, now), now)
            }
        }

        private fun apply(
            newState: PerformanceState,
            nowMs: Long,
        ) {
            val previous = state
            state = newState
            if (newState.policy.requestedProfile != _selectedProfile.value) {
                _selectedProfile.value = newState.policy.requestedProfile
            }
            if (newState.policy != _effectivePolicy.value) {
                resultCaches.resize(newState.policy.effectiveTier, newState.policy.memoryPressure)
                _effectivePolicy.value = newState.policy
            }
            if (newState.policy.image != previous.policy.image) {
                imageCacheApplier.apply(newState.policy.image)
            }
            reschedule(engine.nextDeadlineMs(newState), nowMs)
        }

        private fun reschedule(
            deadlineMs: Long?,
            nowMs: Long,
        ) {
            if (deadlineMs == scheduledDeadlineMs) return
            scheduled?.cancel()
            scheduled = null
            scheduledDeadlineMs = deadlineMs
            if (deadlineMs != null && !closed) {
                val delayMs = (deadlineMs - nowMs).coerceAtLeast(0L)
                scheduled = scheduler.schedule(delayMs) { onDeadlineFired() }
            }
        }

        private fun observe(trimPressure: MemoryPressure): PerformanceObservation {
            val snapshot = signalSource.readMemorySnapshot()
            return PerformanceObservation(
                availableRamBytes = snapshot.availableRamBytes,
                lowMemory = snapshot.lowMemory,
                memoryPressure = trimPressure,
            )
        }
    }
