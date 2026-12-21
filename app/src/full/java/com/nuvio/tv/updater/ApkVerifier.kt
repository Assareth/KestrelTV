package com.nuvio.tv.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.nuvio.tv.BuildConfig
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

class InvalidApkException(message: String) : SecurityException(message)

sealed interface ApkVerificationResult {
    data object Valid : ApkVerificationResult
    data class Invalid(val reason: String) : ApkVerificationResult
}

internal object ApkVerifier {

    fun verify(
        context: Context,
        apkFile: File,
        updatesDir: File,
        expectedSha256: String? = null,
        expectedPackageName: String = context.packageName,
        currentVersionCode: Long = installedVersionCode(context),
        expectedSignerSha256: String = BuildConfig.UPDATE_SIGNER_SHA256
    ): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile) {
            return ApkVerificationResult.Invalid("APK file does not exist")
        }

        val canonicalUpdatesDir = runCatching { updatesDir.canonicalPath }.getOrNull()
            ?: return ApkVerificationResult.Invalid("Invalid updates directory")
        val canonicalApk = runCatching { apkFile.canonicalPath }.getOrNull()
            ?: return ApkVerificationResult.Invalid("Invalid APK file path")
        val allowedPrefix = if (canonicalUpdatesDir.endsWith(File.separator)) {
            canonicalUpdatesDir
        } else {
            canonicalUpdatesDir + File.separator
        }
        if (!canonicalApk.startsWith(allowedPrefix)) {
            return ApkVerificationResult.Invalid("APK file is outside the updates directory")
        }

        if (!expectedSha256.isNullOrBlank()) {
            val actualSha256 = runCatching { sha256Hex(apkFile) }.getOrNull()
                ?: return ApkVerificationResult.Invalid("Failed to compute APK SHA-256")
            if (!actualSha256.equals(expectedSha256.trim(), ignoreCase = true)) {
                return ApkVerificationResult.Invalid("APK SHA-256 mismatch")
            }
        }

        val pm = context.packageManager
        val signingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo = getArchivePackageInfo(pm, canonicalApk, signingFlags)
            ?: return ApkVerificationResult.Invalid("Unable to parse APK package info")

        if (archiveInfo.packageName != expectedPackageName) {
            return ApkVerificationResult.Invalid(
                "APK package name mismatch: expected $expectedPackageName, got ${archiveInfo.packageName}"
            )
        }

        val archiveVersionCode = packageVersionCode(archiveInfo)
        if (archiveVersionCode <= currentVersionCode) {
            return ApkVerificationResult.Invalid(
                "APK version code ($archiveVersionCode) is not newer than installed ($currentVersionCode)"
            )
        }

        val archiveSignerSha256 = extractSingleSignerSha256(archiveInfo)
            ?: return ApkVerificationResult.Invalid("APK must contain exactly one signing certificate")

        val normalizedExpectedSigner = expectedSignerSha256.trim().lowercase()
        if (normalizedExpectedSigner.isNotEmpty() && archiveSignerSha256 != normalizedExpectedSigner) {
            return ApkVerificationResult.Invalid("APK signer does not match configured update signer")
        }

        val installedInfo = runCatching {
            getInstalledPackageInfo(pm, expectedPackageName, signingFlags)
        }.getOrNull()
            ?: return ApkVerificationResult.Invalid("Unable to read installed app signing certificate")

        val installedSignerSha256 = extractSingleSignerSha256(installedInfo)
            ?: return ApkVerificationResult.Invalid("Installed app does not have a single signing certificate")

        if (archiveSignerSha256 != installedSignerSha256) {
            return ApkVerificationResult.Invalid("APK signer does not match installed app signer")
        }

        return ApkVerificationResult.Valid
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toLowerHex()
    }

    fun installedVersionCode(context: Context): Long {
        val info = runCatching {
            getInstalledPackageInfo(context.packageManager, context.packageName, 0)
        }.getOrNull()
        return info?.let(::packageVersionCode) ?: BuildConfig.VERSION_CODE.toLong()
    }

    private fun getArchivePackageInfo(
        pm: PackageManager,
        archivePath: String,
        flags: Int
    ): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(archivePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(archivePath, flags)
        }

    private fun getInstalledPackageInfo(
        pm: PackageManager,
        packageName: String,
        flags: Int
    ): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, flags)
        }

    private fun packageVersionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    private fun extractSingleSignerSha256(info: PackageInfo): String? {
        val signerBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return null
            if (signingInfo.hasMultipleSigners()) return null
            val signers = signingInfo.apkContentsSigners
            if (signers == null || signers.size != 1) return null
            signers[0].toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val signatures = info.signatures
            if (signatures == null || signatures.size != 1) return null
            signatures[0].toByteArray()
        }
        return MessageDigest.getInstance("SHA-256").digest(signerBytes).toLowerHex()
    }

    internal fun ByteArray.toLowerHex(): String {
        val chars = CharArray(size * 2)
        val hex = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }
}
