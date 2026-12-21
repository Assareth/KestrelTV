package com.nuvio.tv.core.auth

import com.nuvio.tv.domain.model.ServerConfiguration
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class QrLoginNotConfiguredException : IllegalStateException("QR login service is not configured")

object QrLoginConfigurationPolicy {
    fun isConfigured(configuration: ServerConfiguration): Boolean {
        if (!configuration.capabilities.tvLogin) return false
        if (configuration.publishableKey.isBlank()) return false
        return isValidServerBackendUrl(configuration.backendUrl)
    }

    fun endpointUrl(
        configuration: ServerConfiguration,
        endpoint: String,
    ): String? {
        if (!isConfigured(configuration)) return null
        return "${configuration.backendUrl.trim().trimEnd('/')}$endpoint"
    }
}

internal fun ServerConfiguration.hasConfiguredBackend(): Boolean =
    publishableKey.isNotBlank() && isValidServerBackendUrl(backendUrl)

internal fun isValidServerBackendUrl(value: String): Boolean {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return false
    val parsed = trimmed.toHttpUrlOrNull() ?: return false
    if (parsed.scheme != "http" && parsed.scheme != "https") return false
    if (parsed.host.isBlank()) return false
    if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
    if (parsed.query != null || parsed.fragment != null) return false
    return true
}
