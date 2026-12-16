package com.nuvio.tv.core.performance

data class PerformanceTuning(
    val downshiftConfirmMs: Long = 3_000L,
    val recoveryHoldMs: Long = 60_000L,
)

data class PerformanceState(
    val deviceFacts: DeviceFacts,
    val requestedProfile: PerformanceProfile,
    val deviceTier: PerformanceTier,
    val activePressure: MemoryPressure = MemoryPressure.NONE,
    val pendingDownshift: MemoryPressure? = null,
    val pendingDownshiftSinceMs: Long? = null,
    val lastPressureAtMs: Long? = null,
    val policy: PerformancePolicy,
) {
    val effectiveTier: PerformanceTier get() = policy.effectiveTier
}

class PerformanceEngine(
    private val tuning: PerformanceTuning = PerformanceTuning(),
) {
    fun initial(
        facts: DeviceFacts,
        requestedProfile: PerformanceProfile,
    ): PerformanceState {
        val deviceTier = PerformancePolicyTable.deviceTier(facts)
        return PerformanceState(
            deviceFacts = facts,
            requestedProfile = requestedProfile,
            deviceTier = deviceTier,
            policy =
                PerformancePolicyTable.buildPolicy(
                    facts = facts,
                    requestedProfile = requestedProfile,
                    deviceTier = deviceTier,
                    pressure = MemoryPressure.NONE,
                ),
        )
    }

    fun reduce(
        state: PerformanceState,
        observation: PerformanceObservation,
        nowMs: Long,
    ): PerformanceState {
        val observed = effectivePressure(observation, state.deviceFacts)
        if (observed == MemoryPressure.NONE) {
            if (state.pendingDownshift == null) return state
            return rebuild(
                state.copy(
                    pendingDownshift = null,
                    pendingDownshiftSinceMs = null,
                ),
            )
        }

        var active = state.activePressure
        var pending = state.pendingDownshift
        var pendingSince = state.pendingDownshiftSinceMs
        if (observed == MemoryPressure.CRITICAL) {
            active = MemoryPressure.CRITICAL
            pending = null
            pendingSince = null
        } else {
            when {
                pending != null && pendingSince != null -> {
                    if (observed != pending) {
                        pendingSince = nowMs
                    }
                    pending = observed
                }

                observed.ordinal > active.ordinal -> {
                    pending = observed
                    pendingSince = nowMs
                }
            }
        }
        val next =
            state.copy(
                activePressure = active,
                pendingDownshift = pending,
                pendingDownshiftSinceMs = pendingSince,
                lastPressureAtMs = nowMs,
            )
        return if (next == state) state else rebuild(next)
    }

    fun selectProfile(
        state: PerformanceState,
        requestedProfile: PerformanceProfile,
        nowMs: Long,
    ): PerformanceState {
        val next =
            state.copy(
                requestedProfile = requestedProfile,
                pendingDownshift = null,
                pendingDownshiftSinceMs = null,
            )
        return if (next == state) state else rebuild(next)
    }

    fun onDeadline(
        state: PerformanceState,
        observation: PerformanceObservation,
        nowMs: Long,
    ): PerformanceState {
        var active = state.activePressure
        var pending = state.pendingDownshift
        var pendingSince = state.pendingDownshiftSinceMs
        var lastAt = state.lastPressureAtMs
        var changed = false

        if (pending != null && pendingSince != null) {
            val confirmAt = pendingSince + tuning.downshiftConfirmMs
            if (nowMs >= confirmAt) {
                active = PerformanceTierMax.pressure(active, pending)
                pending = null
                pendingSince = null
                changed = true
            }
        }

        if (active != MemoryPressure.NONE && lastAt != null) {
            val recoveryAt = lastAt + tuning.recoveryHoldMs
            if (nowMs >= recoveryAt) {
                val observedNow = effectivePressure(observation, state.deviceFacts)
                when {
                    observedNow == MemoryPressure.NONE -> {
                        active = MemoryPressure.NONE
                        pending = null
                        pendingSince = null
                        lastAt = null
                    }
                    observedNow == MemoryPressure.CRITICAL -> {
                        active = MemoryPressure.CRITICAL
                        pending = null
                        pendingSince = null
                        lastAt = nowMs
                    }
                    observedNow.ordinal > active.ordinal -> {
                        pending = observedNow
                        pendingSince = nowMs
                        lastAt = nowMs
                    }
                    else -> {
                        active = observedNow
                        pending = null
                        pendingSince = null
                        lastAt = nowMs
                    }
                }
                changed = true
            }
        }

        if (!changed) return state
        return rebuild(
            state.copy(
                activePressure = active,
                pendingDownshift = pending,
                pendingDownshiftSinceMs = pendingSince,
                lastPressureAtMs = lastAt,
            ),
        )
    }

    fun nextDeadlineMs(state: PerformanceState): Long? {
        val confirmDeadline =
            if (state.pendingDownshift != null && state.pendingDownshiftSinceMs != null) {
                state.pendingDownshiftSinceMs + tuning.downshiftConfirmMs
            } else {
                null
            }
        val recoveryDeadline =
            if (state.activePressure != MemoryPressure.NONE && state.lastPressureAtMs != null) {
                state.lastPressureAtMs + tuning.recoveryHoldMs
            } else {
                null
            }
        return listOfNotNull(confirmDeadline, recoveryDeadline).minOrNull()
    }

    private fun rebuild(state: PerformanceState): PerformanceState {
        val policy =
            PerformancePolicyTable.buildPolicy(
                facts = state.deviceFacts,
                requestedProfile = state.requestedProfile,
                deviceTier = state.deviceTier,
                pressure = state.activePressure,
            )
        return state.copy(policy = policy)
    }

    private fun effectivePressure(
        observation: PerformanceObservation,
        facts: DeviceFacts,
    ): MemoryPressure = PerformanceTierMax.pressure(observation.memoryPressure, availabilityPressure(observation, facts))

    private fun availabilityPressure(
        observation: PerformanceObservation,
        facts: DeviceFacts,
    ): MemoryPressure {
        if (observation.lowMemory) return MemoryPressure.CRITICAL
        val total = facts.totalRamBytes
        val available = observation.availableRamBytes ?: return MemoryPressure.NONE
        if (total <= 0L || available <= 0L) return MemoryPressure.NONE
        val availablePercent = available * 100.0 / total.toDouble()
        return when {
            availablePercent < 5.0 -> MemoryPressure.CRITICAL
            availablePercent < 10.0 -> MemoryPressure.MODERATE
            availablePercent < 15.0 -> MemoryPressure.LOW
            else -> MemoryPressure.NONE
        }
    }
}

private object PerformanceTierMax {
    fun pressure(
        a: MemoryPressure,
        b: MemoryPressure,
    ): MemoryPressure = if (a.ordinal >= b.ordinal) a else b
}
