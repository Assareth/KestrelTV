package com.nuvio.tv.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateInstallResultReceiverIsolationTest {
    private val unauthorizedAuth = UpdateChannelAuthorization(
        owner = "NuvioMedia",
        repo = "NuvioTV",
        channelAuthorized = true,
        signerSha256 = "f".repeat(64),
        isDebugBuild = false,
        featureEnabled = true,
    )

    private val authorizedAuth = UpdateChannelAuthorization(
        owner = "Assareth",
        repo = "KestrelTV",
        channelAuthorized = true,
        signerSha256 = "",
        isDebugBuild = true,
        featureEnabled = true,
    )

    @Test
    fun `unauthorized receiver ignores install results before touching the installer`() {
        mockkObject(UpdateChannelAuthorization.Companion)
        try {
            every { UpdateChannelAuthorization.fromBuildConfig() } returns unauthorizedAuth
            val context = mockk<Context>(relaxed = true)
            val intent = mockk<Intent>(relaxed = true)

            UpdateInstallResultReceiver().onReceive(context, intent)

            verify(exactly = 0) { intent.getIntExtra(any(), any()) }
            verify(exactly = 0) { intent.getBooleanExtra(any(), any()) }
            verify(exactly = 0) { intent.getStringExtra(any()) }
            verify(exactly = 0) { context.packageManager }
            verify(exactly = 0) { context.startActivity(any()) }
        } finally {
            unmockkObject(UpdateChannelAuthorization.Companion)
        }
    }

    @Test
    fun `authorized receiver refuses to retry invalid apk and deletes it inside updatesDir`() {
        val tempFilesDir = Files.createTempDirectory("kestrel-receiver-test").toFile()
        val updatesDir = File(tempFilesDir, "updates").apply { mkdirs() }
        val invalidApk = File(updatesDir, "KestrelTV.apk").apply { writeText("corrupt") }

        mockkObject(UpdateChannelAuthorization.Companion)
        mockkObject(ApkVerifier)
        mockkObject(ApkInstaller)
        try {
            every { UpdateChannelAuthorization.fromBuildConfig() } returns authorizedAuth
            every { ApkVerifier.verify(any(), invalidApk, any(), any(), any(), any(), any()) } returns
                ApkVerificationResult.Invalid("wrong signer")

            val context = mockk<Context>(relaxed = true) {
                every { filesDir } returns tempFilesDir
            }
            val intent = mockk<Intent>(relaxed = true) {
                every { getIntExtra(PackageInstaller.EXTRA_STATUS, any()) } returns PackageInstaller.STATUS_FAILURE
                every { getIntExtra(PackageInstaller.EXTRA_SESSION_ID, any()) } returns 42
                every { getBooleanExtra("com.nuvio.tv.updater.BACKGROUND", false) } returns false
                every { getBooleanExtra("com.nuvio.tv.updater.WITH_DEX_METADATA", false) } returns true
                every { getStringExtra("com.nuvio.tv.updater.APK_PATH") } returns invalidApk.absolutePath
            }

            UpdateInstallResultReceiver().onReceive(context, intent)

            assertFalse(invalidApk.exists())
            verify(exactly = 0) { ApkInstaller.install(any(), any(), any(), any()) }
            verify(exactly = 0) { ApkInstaller.launchSystemInstaller(any(), any()) }
        } finally {
            unmockkObject(ApkInstaller)
            unmockkObject(ApkVerifier)
            unmockkObject(UpdateChannelAuthorization.Companion)
            tempFilesDir.deleteRecursively()
        }
    }

    @Test
    fun `authorized receiver refuses to retry or delete invalid apk outside updatesDir`() {
        val tempFilesDir = Files.createTempDirectory("kestrel-receiver-files").toFile()
        val externalFile = Files.createTempFile("kestrel-external", ".apk").toFile().apply { writeText("keep") }

        mockkObject(UpdateChannelAuthorization.Companion)
        mockkObject(ApkVerifier)
        mockkObject(ApkInstaller)
        try {
            every { UpdateChannelAuthorization.fromBuildConfig() } returns authorizedAuth
            every { ApkVerifier.verify(any(), externalFile, any(), any(), any(), any(), any()) } returns
                ApkVerificationResult.Invalid("outside updates dir")

            val context = mockk<Context>(relaxed = true) {
                every { filesDir } returns tempFilesDir
            }
            val intent = mockk<Intent>(relaxed = true) {
                every { getIntExtra(PackageInstaller.EXTRA_STATUS, any()) } returns PackageInstaller.STATUS_FAILURE
                every { getIntExtra(PackageInstaller.EXTRA_SESSION_ID, any()) } returns 7
                every { getBooleanExtra("com.nuvio.tv.updater.BACKGROUND", false) } returns false
                every { getBooleanExtra("com.nuvio.tv.updater.WITH_DEX_METADATA", false) } returns false
                every { getStringExtra("com.nuvio.tv.updater.APK_PATH") } returns externalFile.absolutePath
            }

            UpdateInstallResultReceiver().onReceive(context, intent)

            assertTrue(externalFile.exists())
            verify(exactly = 0) { ApkInstaller.install(any(), any(), any(), any()) }
            verify(exactly = 0) { ApkInstaller.launchSystemInstaller(any(), any()) }
        } finally {
            unmockkObject(ApkInstaller)
            unmockkObject(ApkVerifier)
            unmockkObject(UpdateChannelAuthorization.Companion)
            externalFile.delete()
            tempFilesDir.deleteRecursively()
        }
    }
}
