package com.nuvio.tv.updater

import com.nuvio.tv.data.remote.api.GitHubReleaseApi
import com.nuvio.tv.data.remote.dto.GitHubAssetDto
import com.nuvio.tv.data.remote.dto.GitHubReleaseDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class UpdateRepositoryIsolationTest {
    private val validSignerSha256 = "b".repeat(64)

    private fun authorization(
        owner: String = "ErsiZyka",
        repo: String = "KestrelTV",
        channelAuthorized: Boolean = true,
        signerSha256: String = validSignerSha256,
        isDebugBuild: Boolean = false,
        featureEnabled: Boolean = true,
    ) = UpdateChannelAuthorization(
        owner = owner,
        repo = repo,
        channelAuthorized = channelAuthorized,
        signerSha256 = signerSha256,
        isDebugBuild = isDebugBuild,
        featureEnabled = featureEnabled,
    )

    @Test
    fun `unauthorized channels fail before any GitHub API call`() =
        runTest {
            val denied =
                listOf(
                    authorization(owner = "NuvioMedia", repo = "NuvioTV"),
                    authorization(repo = "NuvioTV"),
                    authorization(channelAuthorized = false),
                    authorization(signerSha256 = ""),
                    authorization(isDebugBuild = true),
                    authorization(featureEnabled = false),
                )

            denied.forEach { auth ->
                val api = mockk<GitHubReleaseApi>()
                val repository = UpdateRepository(api, auth)

                val result = repository.getLatestUpdate(UpdateChannel.STABLE)

                assertTrue("expected failure for $auth", result.isFailure)
                assertTrue(
                    "expected NoAuthorizedUpdateChannelException for $auth",
                    result.exceptionOrNull() is NoAuthorizedUpdateChannelException,
                )
                coVerify(exactly = 0) { api.getLatestRelease(any(), any()) }
                coVerify(exactly = 0) { api.getReleases(any(), any(), any()) }
            }
        }

    @Test
    fun `only the authorized KestrelTV channel reaches GitHub`() =
        runTest {
            val api = mockk<GitHubReleaseApi>()
            coEvery { api.getLatestRelease("ErsiZyka", "KestrelTV") } returns
                Response.success(
                    GitHubReleaseDto(
                        tagName = "1.2.0",
                        name = "1.2.0",
                        assets =
                            listOf(
                                GitHubAssetDto(
                                    name = "app-universal.apk",
                                    browserDownloadUrl = "https://github.com/ErsiZyka/KestrelTV/releases/download/1.2.0/app-universal.apk",
                                    size = 10L,
                                ),
                            ),
                    ),
                )

            val result = UpdateRepository(api, authorization()).getLatestUpdate(UpdateChannel.STABLE)

            assertTrue(result.isSuccess)
            assertEquals("1.2.0", result.getOrThrow().tag)
            coVerify(exactly = 1) { api.getLatestRelease("ErsiZyka", "KestrelTV") }
        }
}
