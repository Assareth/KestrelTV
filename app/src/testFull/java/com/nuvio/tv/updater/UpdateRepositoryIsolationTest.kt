package com.nuvio.tv.updater

import com.nuvio.tv.data.remote.api.GitHubReleaseApi
import com.nuvio.tv.data.remote.dto.GitHubAssetDto
import com.nuvio.tv.data.remote.dto.GitHubReleaseDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response as OkHttpResponse
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class UpdateRepositoryIsolationTest {
    private val validSignerSha256 = "b".repeat(64)
    private val validApkSha256 = "0123456789abcdef".repeat(4)

    private fun authorization(
        owner: String = "Assareth",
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

    private fun validAsset(
        name: String = "KestrelTV.apk",
        url: String = "https://github.com/Assareth/KestrelTV/releases/download/1.2.0/$name",
        size: Long? = 1024L,
    ) = GitHubAssetDto(
        name = name,
        browserDownloadUrl = url,
        size = size,
    )

    @Test
    fun `unauthorized channels fail before any GitHub API call`() =
        runTest {
            val denied =
                listOf(
                    authorization(owner = "NuvioMedia", repo = "NuvioTV"),
                    authorization(owner = "ErsiZyka", repo = "KestrelTV"),
                    authorization(repo = "NuvioTV"),
                    authorization(channelAuthorized = false),
                    authorization(signerSha256 = "bad-signer"),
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
    fun `authorized Assareth KestrelTV channel always queries latest release even for BETA`() =
        runTest {
            val api = mockk<GitHubReleaseApi>()
            coEvery { api.getLatestRelease("Assareth", "KestrelTV") } returns
                Response.success(
                    GitHubReleaseDto(
                        tagName = "1.2.0",
                        name = "1.2.0",
                        body = "versionCode: 1082\nSHA-256: $validApkSha256",
                        assets = listOf(validAsset()),
                    ),
                )

            val result =
                UpdateRepository(api, authorization(signerSha256 = "", isDebugBuild = true))
                    .getLatestUpdate(UpdateChannel.BETA)

            assertTrue(result.isSuccess)
            val update = result.getOrThrow()
            assertEquals("1.2.0", update.tag)
            assertEquals("KestrelTV.apk", update.assetName)
            assertEquals(1082L, update.versionCode)
            assertEquals(validApkSha256, update.expectedSha256)
            coVerify(exactly = 1) { api.getLatestRelease("Assareth", "KestrelTV") }
            coVerify(exactly = 0) { api.getReleases(any(), any(), any()) }
        }

    @Test
    fun `rejects prerelease draft missing apk zero size asset and disallowed download url`() =
        runTest {
            val rejectedReleases =
                listOf(
                    GitHubReleaseDto(
                        tagName = "1.2.0",
                        name = "1.2.0",
                        prerelease = true,
                        assets = listOf(validAsset()),
                    ),
                    GitHubReleaseDto(
                        tagName = "1.2.0-beta.1",
                        name = "1.2.0-beta.1",
                        assets = listOf(validAsset()),
                    ),
                    GitHubReleaseDto(
                        tagName = "1.2.0",
                        name = "1.2.0",
                        draft = true,
                        assets = listOf(validAsset()),
                    ),
                    GitHubReleaseDto(
                        tagName = "1.2.0",
                        name = "1.2.0",
                        assets = listOf(validAsset(name = "notes.txt")),
                    ),
                    GitHubReleaseDto(
                        tagName = "1.2.0",
                        name = "1.2.0",
                        assets = listOf(validAsset(size = 0L)),
                    ),
                    GitHubReleaseDto(
                        tagName = "1.2.0",
                        name = "1.2.0",
                        assets = listOf(validAsset(url = "https://evil.example.com/KestrelTV.apk")),
                    ),
                )

            rejectedReleases.forEach { dto ->
                val api = mockk<GitHubReleaseApi>()
                coEvery { api.getLatestRelease("Assareth", "KestrelTV") } returns Response.success(dto)

                val result = UpdateRepository(api, authorization()).getLatestUpdate(UpdateChannel.STABLE)

                assertTrue("expected failure for $dto", result.isFailure)
            }
        }

    @Test
    fun `fetches sha256 from checksum asset when release notes omit hash`() =
        runTest {
            val api = mockk<GitHubReleaseApi>()
            coEvery { api.getLatestRelease("Assareth", "KestrelTV") } returns
                Response.success(
                    GitHubReleaseDto(
                        tagName = "1.2.0",
                        name = "1.2.0",
                        body = "Version Code: 1083\nBug fixes",
                        assets = listOf(
                            validAsset(),
                            validAsset(name = "KestrelTV.apk.sha256", size = 64L),
                        ),
                    ),
                )
            val client = OkHttpClient.Builder()
                .followRedirects(false)
                .addInterceptor { chain ->
                    OkHttpResponse.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("$validApkSha256  KestrelTV.apk\n".toResponseBody(null))
                        .build()
                }
                .build()

            val result = UpdateRepository(api, authorization(), client).getLatestUpdate(UpdateChannel.STABLE)

            assertTrue(result.isSuccess)
            val update = result.getOrThrow()
            assertEquals(1083L, update.versionCode)
            assertEquals(validApkSha256, update.expectedSha256)
        }
}
