package com.nuvio.tv.updater

import com.nuvio.tv.data.remote.dto.GitHubAssetDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AbiSelectorTest {
    private fun asset(name: String, size: Long = 100L) = GitHubAssetDto(
        name = name,
        browserDownloadUrl = "https://github.com/Assareth/KestrelTV/releases/download/1.2.0/$name",
        size = size
    )

    @Test
    fun `exact ABI-specific apk is preferred over canonical KestrelTV apk`() {
        val assets = listOf(
            asset("KestrelTV.apk"),
            asset("KestrelTV-universal.apk"),
            asset("app-arm64-v8a-benchmark.apk"),
            asset("KestrelTV-arm64-v8a.apk")
        )

        val chosen = AbiSelector.chooseBestApkAsset(assets, supportedAbis = listOf("arm64-v8a"))

        assertEquals("KestrelTV-arm64-v8a.apk", chosen?.name)
    }

    @Test
    fun `canonical KestrelTV apk is used as fallback when no matching ABI apk exists`() {
        val assets = listOf(
            asset("KestrelTV-arm64-v8a.apk"),
            asset("KestrelTV-universal.apk"),
            asset("KestrelTV.apk")
        )

        val chosen = AbiSelector.chooseBestApkAsset(assets, supportedAbis = listOf("armeabi-v7a"))

        assertEquals("KestrelTV.apk", chosen?.name)
    }

    @Test
    fun `exact ABI match follows supportedAbis preference order when canonical KestrelTV-abi apk absent`() {
        val assets = listOf(
            asset("app-armeabi-v7a-release.apk"),
            asset("app-arm64-v8a-release.apk"),
            asset("app-universal-release.apk"),
            asset("KestrelTV.apk")
        )

        assertEquals(
            "app-arm64-v8a-release.apk",
            AbiSelector.chooseBestApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))?.name
        )
        assertEquals(
            "app-armeabi-v7a-release.apk",
            AbiSelector.chooseBestApkAsset(assets, listOf("armeabi-v7a", "arm64-v8a"))?.name
        )
    }

    @Test
    fun `universal apk is used as fallback when no exact ABI matches`() {
        val assets = listOf(
            asset("app-x86_64-release.apk"),
            asset("app-universal-release.apk")
        )

        val chosen = AbiSelector.chooseBestApkAsset(assets, supportedAbis = listOf("arm64-v8a"))

        assertEquals("app-universal-release.apk", chosen?.name)
    }

    @Test
    fun `returns null when only incompatible ABI apks exist`() {
        val assets = listOf(
            asset("app-x86-release.apk"),
            asset("app-x86_64-release.apk")
        )

        val chosen = AbiSelector.chooseBestApkAsset(assets, supportedAbis = listOf("arm64-v8a"))

        assertNull(chosen)
    }

    @Test
    fun `returns null when no apk assets exist`() {
        val assets = listOf(asset("SHA256SUMS.txt"), asset("notes.md"))

        assertNull(AbiSelector.chooseBestApkAsset(assets, supportedAbis = listOf("arm64-v8a")))
    }

    @Test
    fun `findChecksumAsset prefers exact sha256 then SHA256SUMS then checksums`() {
        val allThree = listOf(
            asset("checksums.txt"),
            asset("SHA256SUMS.txt"),
            asset("KestrelTV.apk.sha256")
        )
        assertEquals("KestrelTV.apk.sha256", AbiSelector.findChecksumAsset(allThree, "KestrelTV.apk")?.name)

        val sumsAndChecksums = listOf(asset("checksums.txt"), asset("SHA256SUMS.txt"))
        assertEquals("SHA256SUMS.txt", AbiSelector.findChecksumAsset(sumsAndChecksums, "KestrelTV.apk")?.name)

        val onlyChecksums = listOf(asset("checksums.txt"))
        assertEquals("checksums.txt", AbiSelector.findChecksumAsset(onlyChecksums, "KestrelTV.apk")?.name)

        assertNull(AbiSelector.findChecksumAsset(listOf(asset("KestrelTV.apk")), "KestrelTV.apk"))
    }
}
