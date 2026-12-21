package com.nuvio.tv.updater

import android.content.Context
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.updater.model.AppUpdate
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the downloaded update APK in app storage and remembers which release it belongs to, so a download made
 * earlier can be verified and installed from the banner.
 */
@Singleton
class UpdateDownloadStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val updatePreferences: UpdatePreferences,
    private val apkDownloader: ApkDownloader,
    private val updateChannelAuthorization: UpdateChannelAuthorization
) {
    // Files storage instead of cache, which the system may clear before the update is installed.
    internal val updatesDir: File get() = File(context.filesDir, "updates")

    internal var apkVerifier: (apkFile: File, expectedSha256: String?) -> ApkVerificationResult =
        { file, expectedSha256 ->
            ApkVerifier.verify(
                context = context,
                apkFile = file,
                updatesDir = updatesDir,
                expectedSha256 = expectedSha256
            )
        }

    // Multiple callers can ask for the same download; the second one waits and reuses the verified file.
    private val downloadMutex = Mutex()

    fun destinationFor(update: AppUpdate): File {
        val safeName = update.assetName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(updatesDir, safeName)
    }

    /** Returns the already downloaded and verified APK for this release, or null when missing, incomplete, or invalid. */
    suspend fun downloadedFileFor(update: AppUpdate): File? {
        if (!updateChannelAuthorization.isAuthorized()) return null
        val (tag, path) = updatePreferences.downloadedUpdate.first() ?: return null
        if (tag != update.tag) return null
        val file = File(path)
        val expectedSize = update.assetSizeBytes
        if (!file.exists() || (expectedSize != null && file.length() != expectedSize)) {
            return null
        }
        return when (apkVerifier(file, update.expectedSha256)) {
            ApkVerificationResult.Valid -> file
            is ApkVerificationResult.Invalid -> {
                file.delete()
                updatePreferences.setDownloadedUpdate(null, null)
                null
            }
        }
    }

    /** Returns the downloaded and verified APK when it is for a version newer than the installed one. */
    suspend fun pendingInstall(): Pair<String, File>? {
        if (!updateChannelAuthorization.isAuthorized()) return null
        val (tag, path) = updatePreferences.downloadedUpdate.first() ?: return null
        val file = File(path)
        if (!file.exists() || !VersionUtils.isRemoteNewer(tag, BuildConfig.VERSION_NAME)) return null
        return when (apkVerifier(file, null)) {
            ApkVerificationResult.Valid -> tag to file
            is ApkVerificationResult.Invalid -> {
                file.delete()
                updatePreferences.setDownloadedUpdate(null, null)
                null
            }
        }
    }

    suspend fun download(
        update: AppUpdate,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit = { _, _ -> }
    ): Result<File> = downloadMutex.withLock {
        if (!updateChannelAuthorization.isAuthorized()) {
            return@withLock Result.failure(NoAuthorizedUpdateChannelException())
        }
        downloadedFileFor(update)?.let { return@withLock Result.success(it) }
        val destination = destinationFor(update)
        val downloadResult = apkDownloader.download(
            url = update.assetUrl,
            destinationFile = destination,
            expectedSizeBytes = update.assetSizeBytes,
            expectedSha256 = update.expectedSha256,
            onProgress = onProgress
        )
        downloadResult.fold(
            onSuccess = { file ->
                when (val verification = apkVerifier(file, update.expectedSha256)) {
                    ApkVerificationResult.Valid -> {
                        updatesDir.listFiles()?.filter { it != file }?.forEach { it.delete() }
                        updatePreferences.setDownloadedUpdate(update.tag, file.absolutePath)
                        Result.success(file)
                    }
                    is ApkVerificationResult.Invalid -> {
                        file.delete()
                        Result.failure(InvalidApkException(verification.reason))
                    }
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    /** Removes any in-progress `.part` files left in the updates directory. */
    fun clearPartFiles() {
        updatesDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".part") }
            ?.forEach { it.delete() }
    }

    /** Drops the downloaded APK once it is installed, outdated, or no longer wanted. */
    suspend fun clear() {
        updatesDir.deleteRecursively()
        updatePreferences.setDownloadedUpdate(null, null)
    }

    suspend fun clearIfInstalled() {
        if (!updateChannelAuthorization.isAuthorized()) {
            clear()
            return
        }
        val (tag, _) = updatePreferences.downloadedUpdate.first() ?: return
        if (!VersionUtils.isRemoteNewer(tag, BuildConfig.VERSION_NAME)) clear()
    }
}
