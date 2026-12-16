package com.nuvio.tv.core.performance

enum class ThermalPressure {
    UNKNOWN,
    NONE,
    LIGHT,
    MODERATE,
    SEVERE,
    CRITICAL,
}

enum class NetworkPressure {
    UNKNOWN,
    NOMINAL,
    CONSTRAINED,
    OFFLINE,
}

enum class FramePressure {
    NORMAL,
    ELEVATED,
    SEVERE,
}

data class DecoderFacts(
    val codecCount: Int = 0,
    val hardwareAccelerated: Boolean? = null,
) {
    companion object {
        val Unknown = DecoderFacts()
    }
}

data class AdvancedSignals(
    val thermal: ThermalPressure = ThermalPressure.UNKNOWN,
    val network: NetworkPressure = NetworkPressure.UNKNOWN,
    val frame: FramePressure = FramePressure.NORMAL,
    val decoder: DecoderFacts = DecoderFacts.Unknown,
)
