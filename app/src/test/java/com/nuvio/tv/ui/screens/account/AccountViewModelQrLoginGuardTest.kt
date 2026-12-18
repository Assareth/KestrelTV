package com.nuvio.tv.ui.screens.account

import android.content.Context
import android.graphics.Bitmap
import com.nuvio.tv.MainDispatcherRule
import com.nuvio.tv.R
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.auth.QrLoginNotConfiguredException
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.data.remote.supabase.DeviceLoginStartResult
import com.nuvio.tv.data.repository.AuthDiagnosticReportRepository
import com.nuvio.tv.domain.model.AuthState
import com.nuvio.tv.domain.model.ServerCapabilities
import com.nuvio.tv.domain.model.ServerConfiguration
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelQrLoginGuardTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val context =
        mockk<Context> {
            every { getString(any()) } answers { "res-${firstArg<Int>()}" }
        }

    private fun configuration(
        backendUrl: String = "https://backend.example.test",
        publishableKey: String = "test-publishable-key",
        emailPasswordAuth: Boolean = false,
        tvLogin: Boolean = true,
        isCustom: Boolean = false,
    ) = ServerConfiguration(
        backendUrl = backendUrl,
        publishableKey = publishableKey,
        capabilities =
            ServerCapabilities(
                emailPasswordAuth = emailPasswordAuth,
                tvLogin = tvLogin,
                watchParty = false,
            ),
        isCustom = isCustom,
        tvLoginWebBaseUrl = "$backendUrl/tv-login",
        deviceLoginWebBaseUrl = "$backendUrl/link",
    )

    private fun authManager(): AuthManager =
        mockk {
            every { authState } returns MutableStateFlow(AuthState.SignedOut)
        }

    private fun createViewModel(
        serverConfiguration: ServerConfiguration,
        authManager: AuthManager,
        authDiagnosticReportRepository: AuthDiagnosticReportRepository = mockk(relaxed = true),
    ): AccountViewModel {
        val profileManager =
            mockk<ProfileManager> {
                every { profiles } returns MutableStateFlow(emptyList())
            }
        return AccountViewModel(
            authManager = authManager,
            syncRepository = mockk(relaxed = true),
            pluginSyncService = mockk(relaxed = true),
            addonSyncService = mockk(relaxed = true),
            watchProgressSyncService = mockk(relaxed = true),
            librarySyncService = mockk(relaxed = true),
            watchedItemsSyncService = mockk(relaxed = true),
            profileSettingsSyncService = mockk(relaxed = true),
            providerCredentialSyncService = mockk(relaxed = true),
            pluginManager = mockk(relaxed = true),
            addonRepository = mockk(relaxed = true),
            watchProgressRepository = mockk(relaxed = true),
            libraryRepository = mockk(relaxed = true),
            watchProgressPreferences = mockk(relaxed = true),
            libraryPreferences = mockk(relaxed = true),
            watchedItemsPreferences = mockk(relaxed = true),
            traktAuthDataStore = mockk(relaxed = true),
            postgrest = mockk(relaxed = true),
            profileManager = profileManager,
            authDiagnosticReportRepository = authDiagnosticReportRepository,
            serverConfiguration = serverConfiguration,
            context = context,
        )
    }

    @Test
    fun `invalid QR server configurations block login without network, session or polling attempts`() =
        runTest {
            val invalidServers =
                listOf(
                    configuration(backendUrl = "", publishableKey = ""),
                    configuration(backendUrl = "/rest/v1"),
                    configuration(backendUrl = "backend.example.test"),
                    configuration(backendUrl = "ftp://backend.example.test"),
                    configuration(publishableKey = "   "),
                    configuration(tvLogin = false),
                )

            invalidServers.forEach { server ->
                val authManager = authManager()
                val diagnosticsRepository = mockk<AuthDiagnosticReportRepository>(relaxed = true)
                val viewModel = createViewModel(server, authManager, diagnosticsRepository)

                assertFalse(server.toString(), viewModel.isQrLoginConfigured)
                repeat(3) {
                    viewModel.startQrLogin()
                    runCurrent()
                }

                val state = viewModel.uiState.value
                assertEquals("res-${R.string.auth_qr_service_not_configured}", state.qrLoginStatus)
                assertFalse(state.isLoading)
                assertNull(state.error)
                assertNull(state.qrLoginCode)
                assertNull(state.qrLoginUserCode)
                assertNull(state.qrLoginUrl)
                assertNull(state.qrLoginNonce)
                assertNull(state.qrLoginBitmap)

                coVerify(exactly = 0) {
                    authManager.startDeviceLoginSession(any(), any(), any(), any(), any(), any(), any())
                }
                coVerify(exactly = 0) {
                    authManager.startTvLoginSession(any(), any(), any(), any(), any())
                }
                coVerify(exactly = 0) {
                    authManager.pollTvLoginSession(any(), any(), any(), any(), any())
                }
                coVerify(exactly = 0) {
                    authManager.exchangeTvLoginSession(any(), any(), any(), any())
                }
                coVerify(exactly = 0) { diagnosticsRepository.submit(any()) }
            }
        }

    @Test
    fun `valid custom server configuration starts QR session with custom endpoints`() =
        runTest {
            val qrBitmap = mockk<Bitmap>(relaxed = true)
            mockkObject(QrCodeGenerator)
            every { QrCodeGenerator.generate(any(), any(), any()) } returns qrBitmap
            var viewModel: AccountViewModel? = null
            try {
                val server =
                    configuration(
                        backendUrl = "http://192.168.1.50:8000",
                        isCustom = true,
                    )
                val authManager = authManager()
                coEvery {
                    authManager.startDeviceLoginSession(
                        deviceNonce = any(),
                        deviceName = any(),
                        deviceType = "tv",
                        redirectBaseUrl = "http://192.168.1.50:8000/link",
                        legacyRedirectBaseUrl = "http://192.168.1.50:8000/tv-login",
                        traceId = any(),
                        diagnostics = any(),
                    )
                } returns
                    Result.success(
                        DeviceLoginStartResult(
                            deviceCode = "device-code-test",
                            userCode = "ABCDEF",
                            verificationUri = "http://192.168.1.50:8000/link",
                            verificationUriComplete = "http://192.168.1.50:8000/link?code=ABCDEF",
                            expiresAt = "2030-01-01T00:00:00Z",
                            pollIntervalSeconds = 30,
                        ),
                    )
                val vm = createViewModel(server, authManager)
                viewModel = vm

                assertTrue(vm.isQrLoginConfigured)
                vm.startQrLogin()
                val deadlineNanos = System.nanoTime() + 5_000_000_000L
                while (vm.uiState.value.qrLoginCode == null && System.nanoTime() < deadlineNanos) {
                    runCurrent()
                    Thread.sleep(5)
                }
                runCurrent()

                coVerify(exactly = 1) {
                    authManager.startDeviceLoginSession(
                        deviceNonce = any(),
                        deviceName = any(),
                        deviceType = "tv",
                        redirectBaseUrl = "http://192.168.1.50:8000/link",
                        legacyRedirectBaseUrl = "http://192.168.1.50:8000/tv-login",
                        traceId = any(),
                        diagnostics = any(),
                    )
                }
                coVerify(exactly = 0) {
                    authManager.startTvLoginSession(any(), any(), any(), any(), any())
                }
                coVerify(exactly = 0) {
                    authManager.pollTvLoginSession(any(), any(), any(), any(), any())
                }

                val state = vm.uiState.value
                assertFalse(state.isLoading)
                assertNull(state.error)
                assertEquals("device-code-test", state.qrLoginCode)
                assertEquals("ABCDEF", state.qrLoginUserCode)
                assertEquals("http://192.168.1.50:8000/link?code=ABCDEF", state.qrLoginUrl)
                assertEquals(qrBitmap, state.qrLoginBitmap)
            } finally {
                viewModel?.clearQrLoginSession()
                runCurrent()
                unmockkObject(QrCodeGenerator)
            }
        }

    @Test
    fun `not configured failure maps to service state instead of network or unexpected error`() =
        runTest {
            val server =
                configuration(
                    backendUrl = "http://192.168.1.50:8000",
                    isCustom = true,
                )
            val authManager = authManager()
            coEvery {
                authManager.startDeviceLoginSession(any(), any(), any(), any(), any(), any(), any())
            } returns Result.failure(QrLoginNotConfiguredException())
            val viewModel = createViewModel(server, authManager)

            viewModel.startQrLogin()
            runCurrent()

            val error = viewModel.uiState.value.error
            assertEquals("res-${R.string.auth_qr_service_not_configured}", error)
            assertNotEquals("res-${R.string.account_error_no_internet}", error)
            assertNotEquals("res-${R.string.account_error_unexpected}", error)
        }

    @Test
    fun `network failure keeps its own network message`() =
        runTest {
            val server =
                configuration(
                    backendUrl = "http://192.168.1.50:8000",
                    isCustom = true,
                )
            val authManager = authManager()
            coEvery {
                authManager.startDeviceLoginSession(any(), any(), any(), any(), any(), any(), any())
            } returns Result.failure(UnknownHostException("Unable to resolve host test.invalid"))
            val viewModel = createViewModel(server, authManager)

            viewModel.startQrLogin()
            runCurrent()

            assertEquals(
                "res-${R.string.account_error_no_internet}",
                viewModel.uiState.value.error,
            )
        }

    @Test
    fun `official Nuvio configuration enables email password login and delegates signIn to authManager`() =
        runTest {
            val server =
                configuration(
                    backendUrl = "https://api.nuvio.tv",
                    publishableKey = "public-anon-key",
                    emailPasswordAuth = true,
                    tvLogin = true,
                    isCustom = false,
                )
            val authManager = authManager()
            coEvery { authManager.signInWithEmail("user@example.com", "secret") } returns Result.success(Unit)
            val viewModel = createViewModel(server, authManager)

            assertTrue(viewModel.usesEmailPasswordLogin)
            assertTrue(viewModel.isQrLoginConfigured)

            viewModel.signIn("user@example.com", "secret")
            runCurrent()

            coVerify(exactly = 1) { authManager.signInWithEmail("user@example.com", "secret") }
            assertNull(viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.isLoading)
        }

    @Test
    fun `unconfigured backend disables email password login and blocks signIn without network calls`() =
        runTest {
            val server =
                configuration(
                    backendUrl = "",
                    publishableKey = "",
                    emailPasswordAuth = true,
                    tvLogin = true,
                    isCustom = false,
                )
            val authManager = authManager()
            val viewModel = createViewModel(server, authManager)

            assertFalse(viewModel.usesEmailPasswordLogin)
            assertFalse(viewModel.isQrLoginConfigured)

            viewModel.signIn("user@example.com", "secret")
            runCurrent()

            assertEquals("res-${R.string.auth_qr_service_not_configured}", viewModel.uiState.value.error)
            coVerify(exactly = 0) { authManager.signInWithEmail(any(), any()) }
        }
}
