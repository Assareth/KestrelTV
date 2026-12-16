package com.nuvio.tv.core.auth

import com.nuvio.tv.domain.model.ServerCapabilities
import com.nuvio.tv.domain.model.ServerConfiguration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrLoginConfigurationPolicyTest {
    private fun configuration(
        backendUrl: String = "https://backend.example.test",
        publishableKey: String = "test-publishable-key",
        tvLogin: Boolean = true,
        isCustom: Boolean = false,
    ) = ServerConfiguration(
        backendUrl = backendUrl,
        publishableKey = publishableKey,
        capabilities =
            ServerCapabilities(
                emailPasswordAuth = false,
                tvLogin = tvLogin,
                watchParty = false,
            ),
        isCustom = isCustom,
        tvLoginWebBaseUrl = "$backendUrl/tv-login",
        deviceLoginWebBaseUrl = "$backendUrl/link",
    )

    @Test
    fun `valid official server configuration is QR login ready`() {
        val server = configuration()

        assertTrue(QrLoginConfigurationPolicy.isConfigured(server))
        assertEquals(
            "https://backend.example.test/rest/v1/rpc/start_device_login_session",
            QrLoginConfigurationPolicy.endpointUrl(
                server,
                "/rest/v1/rpc/start_device_login_session",
            ),
        )
    }

    @Test
    fun `valid custom HTTP server remains supported`() {
        val server =
            configuration(
                backendUrl = "http://192.168.1.50:8000/backend/",
                isCustom = true,
            )

        assertTrue(QrLoginConfigurationPolicy.isConfigured(server))
        assertEquals(
            "http://192.168.1.50:8000/backend/rest/v1/rpc/start_device_login_session",
            QrLoginConfigurationPolicy.endpointUrl(
                server,
                "/rest/v1/rpc/start_device_login_session",
            ),
        )
    }

    @Test
    fun `missing or invalid QR server configuration is rejected`() {
        val invalidServers =
            listOf(
                configuration(backendUrl = ""),
                configuration(backendUrl = "   "),
                configuration(backendUrl = "/rest/v1"),
                configuration(backendUrl = "backend.example.test"),
                configuration(backendUrl = "ftp://backend.example.test"),
                configuration(backendUrl = "https://user:pass@backend.example.test"),
                configuration(backendUrl = "https://backend.example.test?target=rest"),
                configuration(publishableKey = ""),
                configuration(publishableKey = "   "),
                configuration(tvLogin = false),
            )

        invalidServers.forEach { server ->
            assertFalse(server.toString(), QrLoginConfigurationPolicy.isConfigured(server))
            assertNull(
                QrLoginConfigurationPolicy.endpointUrl(
                    server,
                    "/rest/v1/rpc/start_device_login_session",
                ),
            )
        }
    }
}
