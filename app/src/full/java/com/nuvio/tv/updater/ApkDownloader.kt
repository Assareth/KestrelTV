package com.nuvio.tv.updater

import android.os.StatFs
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Call
import okhttp3.OkHttpClient

class InsufficientStorageException(message: String) : IOException(message)

@Singleton
class ApkDownloader @Inject constructor(
    @Named("updater") private val okHttpClient: OkHttpClient,
    private val updateChannelAuthorization: UpdateChannelAuthorization
) {
    private var availableBytesProvider: (File) -> Long = ::defaultAvailableBytes

    constructor(
        okHttpClient: OkHttpClient,
        updateChannelAuthorization: UpdateChannelAuthorization,
        availableBytesProvider: (File) -> Long
    ) : this(okHttpClient, updateChannelAuthorization) {
        this.availableBytesProvider = availableBytesProvider
    }

    suspend fun download(
        url: String,
        destinationFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): Result<File> = download(
        url = url,
        destinationFile = destinationFile,
        expectedSizeBytes = null,
        expectedSha256 = null,
        onProgress = onProgress
    )

    suspend fun download(
        url: String,
        destinationFile: File,
        expectedSizeBytes: Long? = null,
        expectedSha256: String? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): Result<File> {
        if (!updateChannelAuthorization.isAuthorized()) {
            return Result.failure(NoAuthorizedUpdateChannelException())
        }

        val parentDir = destinationFile.parentFile ?: File(".")
        val partFile = File(parentDir, "${destinationFile.name}.part")
        var activeCall: Call? = null
        val cancellationHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                activeCall?.cancel()
            }
        }

        return try {
            if (!UpdaterNetworkPolicy.isAllowedDownloadUrl(url)) {
                throw SecurityException("Disallowed download URL: $url")
            }

            parentDir.mkdirs()
            val storageDir = existingAncestor(parentDir)
            val availableBytes = availableBytesProvider(storageDir)
            val requiredBytes = (expectedSizeBytes?.coerceAtLeast(0L) ?: 0L) + MIN_FREE_SPACE_BUFFER_BYTES
            if (availableBytes < requiredBytes) {
                throw InsufficientStorageException(
                    "Insufficient storage: need $requiredBytes bytes, have $availableBytes bytes"
                )
            }

            if (partFile.exists()) partFile.delete()

            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L

            UpdaterNetworkPolicy.executeWithValidatedRedirects(
                client = okHttpClient,
                initialUrl = url,
                onCallCreated = { call -> activeCall = call }
            ).use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download failed: HTTP ${response.code}")
                }

                val body = response.body ?: throw IOException("Empty download body")
                val contentLength = body.contentLength().takeIf { it > 0L }
                val total = expectedSizeBytes?.takeIf { it > 0L } ?: contentLength

                if (expectedSizeBytes == null && contentLength != null &&
                    availableBytes < contentLength + MIN_FREE_SPACE_BUFFER_BYTES
                ) {
                    throw InsufficientStorageException(
                        "Insufficient storage: need ${contentLength + MIN_FREE_SPACE_BUFFER_BYTES} bytes, have $availableBytes bytes"
                    )
                }

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                        output.flush()
                        output.fd.sync()
                    }
                }
            }

            if (expectedSizeBytes != null && expectedSizeBytes > 0L && downloaded != expectedSizeBytes) {
                throw IOException("Downloaded size mismatch: expected $expectedSizeBytes bytes, got $downloaded bytes")
            }

            if (!expectedSha256.isNullOrBlank()) {
                val actualSha256 = with(ApkVerifier) { digest.digest().toLowerHex() }
                if (!actualSha256.equals(expectedSha256.trim(), ignoreCase = true)) {
                    throw SecurityException("APK SHA-256 checksum mismatch")
                }
            }

            moveAtomically(partFile, destinationFile)
            Result.success(destinationFile)
        } catch (e: CancellationException) {
            activeCall?.cancel()
            partFile.delete()
            throw e
        } catch (e: Throwable) {
            partFile.delete()
            Result.failure(e)
        } finally {
            cancellationHandle?.dispose()
        }
    }

    private fun moveAtomically(source: File, destination: File) {
        if (source.renameTo(destination)) return

        if (destination.exists() && destination.delete() && source.renameTo(destination)) return

        // Fallback copy + fsync + delete if rename across paths fails on a given filesystem.
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(destination).use { output ->
                    input.copyTo(output)
                    output.flush()
                    output.fd.sync()
                }
            }
            if (!source.delete()) {
                source.deleteOnExit()
            }
        } catch (e: IOException) {
            destination.delete()
            throw e
        }
    }

    private fun existingAncestor(dir: File): File {
        var current: File? = dir
        while (current != null && !current.exists()) {
            current = current.parentFile
        }
        return current ?: File("/")
    }

    companion object {
        const val MIN_FREE_SPACE_BUFFER_BYTES = 25L * 1024L * 1024L

        private fun defaultAvailableBytes(dir: File): Long =
            StatFs(dir.path).availableBytes
    }
}
