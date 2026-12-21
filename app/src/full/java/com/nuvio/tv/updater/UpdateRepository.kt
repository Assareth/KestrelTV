package com.nuvio.tv.updater

import android.util.Log
import com.nuvio.tv.data.remote.api.GitHubReleaseApi
import com.nuvio.tv.updater.model.AppUpdate
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

private const val TAG = "UpdateRepository"
private const val MAX_CHECKSUM_BYTES = 64L * 1024L

internal class NoEligibleUpdateException(channel: UpdateChannel) :
    IllegalStateException("No compatible APK release found for ${channel.storedValue} channel")

internal class NoAuthorizedUpdateChannelException :
    IllegalStateException("No authorized update channel")

@Singleton
class UpdateRepository @Inject constructor(
    private val gitHubReleaseApi: GitHubReleaseApi,
    private val updateChannelAuthorization: UpdateChannelAuthorization,
    @Named("updater") private val okHttpClient: OkHttpClient = UpdaterNetworkPolicy.buildIsolatedClient()
) {
    internal var supportedAbisProvider: () -> List<String> =
        { android.os.Build.SUPPORTED_ABIS?.toList().orEmpty() }

    suspend fun getLatestUpdate(channel: UpdateChannel): Result<AppUpdate> {
        if (!updateChannelAuthorization.isAuthorized()) {
            return Result.failure(NoAuthorizedUpdateChannelException())
        }
        return try {
            val owner = updateChannelAuthorization.owner
            val repo = updateChannelAuthorization.repo

            // Always fetch only the latest stable release; ignore requested channel so drafts/prereleases are never used.
            val response = gitHubReleaseApi.getLatestRelease(owner = owner, repo = repo)
            if (!response.isSuccessful) {
                error("GitHub API error: ${response.code()}")
            }
            val latestDto = response.body() ?: error("Empty GitHub release response")

            val dto = ReleaseSelector
                .eligibleReleases(listOf(latestDto), UpdateChannel.STABLE)
                .firstOrNull()
                ?: throw NoEligibleUpdateException(UpdateChannel.STABLE)

            val asset = AbiSelector.chooseBestApkAsset(
                assets = dto.assets,
                supportedAbis = supportedAbisProvider()
            )
                ?: throw NoEligibleUpdateException(UpdateChannel.STABLE)

            if (asset.browserDownloadUrl.isBlank() || (asset.size != null && asset.size <= 0L)) {
                throw NoEligibleUpdateException(UpdateChannel.STABLE)
            }

            if (!UpdaterNetworkPolicy.isAllowedDownloadUrl(asset.browserDownloadUrl)) {
                throw SecurityException("Disallowed update asset URL: ${asset.browserDownloadUrl}")
            }

            val tag = dto.tagName?.takeIf { it.isNotBlank() }
                ?: dto.name?.takeIf { it.isNotBlank() }
                ?: error("Release has no tag/name")

            val versionCode = VersionUtils.parseVersionCodeFromNotes(dto.body)

            var expectedSha256 = VersionUtils.parseSha256FromText(dto.body, asset.name)
            if (expectedSha256 == null) {
                val checksumAsset = AbiSelector.findChecksumAsset(dto.assets, asset.name)
                if (checksumAsset != null && UpdaterNetworkPolicy.isAllowedDownloadUrl(checksumAsset.browserDownloadUrl)) {
                    expectedSha256 = try {
                        val checksumText = withContext(Dispatchers.IO) {
                            UpdaterNetworkPolicy.fetchTextSafely(
                                client = okHttpClient,
                                url = checksumAsset.browserDownloadUrl,
                                maxBytes = MAX_CHECKSUM_BYTES
                            )
                        }
                        VersionUtils.parseSha256FromText(checksumText, asset.name)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        runCatching { Log.w(TAG, "Failed to fetch/parse checksum asset ${checksumAsset.name}", e) }
                        null
                    }
                }
            }

            Result.success(
                AppUpdate(
                    tag = tag,
                    title = dto.name?.takeIf { it.isNotBlank() } ?: tag,
                    notes = dto.body.orEmpty(),
                    releaseUrl = dto.htmlUrl,
                    assetName = asset.name,
                    assetUrl = asset.browserDownloadUrl,
                    assetSizeBytes = asset.size,
                    versionCode = versionCode,
                    expectedSha256 = expectedSha256
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }
}
