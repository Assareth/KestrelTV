package com.nuvio.tv.updater

import com.nuvio.tv.BuildConfig

data class UpdateChannelAuthorization(
    val owner: String,
    val repo: String,
    val channelAuthorized: Boolean,
    val signerSha256: String = "",
    val isDebugBuild: Boolean = true,
    val featureEnabled: Boolean = false,
) {
    fun isAuthorized(): Boolean =
        UpdateChannelPolicy.isAuthorized(
            owner = owner,
            repo = repo,
            channelAuthorized = channelAuthorized,
            signerSha256 = signerSha256,
            isDebugBuild = isDebugBuild,
            featureEnabled = featureEnabled,
        )

    companion object {
        fun fromBuildConfig(): UpdateChannelAuthorization =
            UpdateChannelAuthorization(
                owner = BuildConfig.GITHUB_OWNER,
                repo = BuildConfig.GITHUB_REPO,
                channelAuthorized = BuildConfig.UPDATE_CHANNEL_AUTHORIZED,
                signerSha256 = BuildConfig.UPDATE_SIGNER_SHA256,
                isDebugBuild = BuildConfig.IS_DEBUG_BUILD,
                featureEnabled = BuildConfig.FEATURE_IN_APP_UPDATES_ENABLED,
            )
    }
}
