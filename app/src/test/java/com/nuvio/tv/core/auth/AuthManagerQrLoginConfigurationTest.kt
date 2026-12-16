package com.nuvio.tv.core.auth

import com.nuvio.tv.data.repository.AuthDiagnosticReportRepository
import com.nuvio.tv.domain.model.ServerCapabilities
import com.nuvio.tv.domain.model.ServerConfiguration
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.Postgrest
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthManagerQrLoginConfigurationTest {
    private fun invalidConfiguration() =
        ServerConfiguration(
            backendUrl = "",
            publishableKey = "",
            capabilities =
                ServerCapabilities(
                    emailPasswordAuth = false,
                    tvLogin = true,
                    watchParty = false,
                ),
            isCustom = false,
            tvLoginWebBaseUrl = "https://login.example.test/tv-login",
            deviceLoginWebBaseUrl = "https://login.example.test/link",
        )

    private fun authManager(
        httpClient: OkHttpClient,
        customServerHttpClient: OkHttpClient,
    ): AuthManager {
        val auth =
            mockk<Auth> {
                every { sessionStatus } returns MutableStateFlow<SessionStatus>(SessionStatus.Initializing)
            }
        return AuthManager(
            auth = auth,
            postgrest = mockk<Postgrest>(relaxed = true),
            httpClient = httpClient,
            customServerHttpClient = customServerHttpClient,
            authSessionNoticeDataStore = mockk(relaxed = true),
            accountLocalDataResetService = mockk(relaxed = true),
            authDiagnosticReportRepository = mockk<AuthDiagnosticReportRepository>(relaxed = true),
            serverConfiguration = invalidConfiguration(),
        )
    }

    @Test
    fun `QR login calls fail fast without HTTP requests when server is not configured`() =
        runTest {
            val httpClient = mockk<OkHttpClient>(relaxed = true)
            val customServerHttpClient = mockk<OkHttpClient>(relaxed = true)
            val manager = authManager(httpClient, customServerHttpClient)

            val results =
                listOf(
                    manager.startDeviceLoginSession(
                        deviceNonce = "test-device-nonce",
                        deviceName = "Test TV",
                        deviceType = "tv",
                        redirectBaseUrl = "https://login.example.test/link",
                        legacyRedirectBaseUrl = "https://login.example.test/tv-login",
                    ),
                    manager.startTvLoginSession(
                        deviceNonce = "test-device-nonce",
                        deviceName = "Test TV",
                        redirectBaseUrl = "https://login.example.test/tv-login",
                    ),
                    manager.pollTvLoginSession(
                        code = "test-code",
                        deviceNonce = "test-device-nonce",
                    ),
                    manager.exchangeTvLoginSession(
                        code = "test-code",
                        deviceNonce = "test-device-nonce",
                    ),
                )

            results.forEach { result ->
                assertTrue(result.isFailure)
                assertTrue(result.exceptionOrNull() is QrLoginNotConfiguredException)
            }
            verify(exactly = 0) { httpClient.newCall(any()) }
            verify(exactly = 0) { customServerHttpClient.newCall(any()) }
        }
}
