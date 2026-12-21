package com.nuvio.tv.updater

import android.os.Build
import com.nuvio.tv.data.remote.dto.GitHubAssetDto

internal object AbiSelector {

    private const val PREFERRED_APK_NAME = "KestrelTV.apk"

    private val knownAbis = listOf(
        "arm64-v8a",
        "armeabi-v7a",
        "x86_64",
        "x86"
    )

    fun chooseBestApkAsset(
        assets: List<GitHubAssetDto>,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty()
    ): GitHubAssetDto? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkAssets.isEmpty()) return null

        // Prefer exact ABI match in device preference order so e.g. armeabi-v7a TVs
        // download ~53 MB instead of the ~135 MB universal APK.
        for (abi in supportedAbis) {
            val matching = apkAssets.filter { matchesAbi(it.name, abi) }
            if (matching.isNotEmpty()) {
                val canonical = matching.firstOrNull {
                    it.name.equals("KestrelTV-$abi.apk", ignoreCase = true)
                }
                return canonical ?: matching.first()
            }
        }

        // Fallback to exact canonical universal KestrelTV.apk asset.
        apkAssets.firstOrNull { it.name.equals(PREFERRED_APK_NAME, ignoreCase = true) }
            ?.let { return it }

        // Fallback to a universal APK if present.
        val universal = apkAssets.firstOrNull {
            val n = it.name.lowercase()
            n.contains("universal") || n.contains("all") || n.contains("universal-release")
        }
        if (universal != null) return universal

        // Avoid wrong-ABI picks: only accept APKs that don't mention a known ABI.
        return apkAssets.firstOrNull { asset ->
            knownAbis.none { abi -> matchesAbi(asset.name, abi) }
        }
    }

    fun findChecksumAsset(
        assets: List<GitHubAssetDto>,
        apkAssetName: String
    ): GitHubAssetDto? {
        val exact = assets.firstOrNull {
            it.name.equals("$apkAssetName.sha256", ignoreCase = true)
        }
        if (exact != null) return exact

        return assets.firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) }
            ?: assets.firstOrNull { it.name.equals("checksums.txt", ignoreCase = true) }
    }

    private fun matchesAbi(assetName: String, abi: String): Boolean {
        val pattern = Regex("(?i)(^|[^a-z0-9])${Regex.escape(abi)}([^a-z0-9]|$)")
        return pattern.containsMatchIn(assetName)
    }
}
