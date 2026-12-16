package com.nuvio.tv.updater

/**
 * Single fail-closed gate for the in-app updater. Updates are only authorized when the feed points to the
 * KestrelTV fork, the channel is explicitly enabled, the update feature is enabled, the build is not a debug
 * build, and a production signer digest is configured. See docs/UPDATER.md for the prerequisites that must be
 * implemented before enabling the channel.
 */
internal object UpdateChannelPolicy {
    const val AUTHORIZED_OWNER = "ErsiZyka"
    const val AUTHORIZED_REPO = "KestrelTV"

    private val SIGNER_SHA256_REGEX = Regex("[0-9a-f]{64}")

    fun isValidSignerSha256(signerSha256: String): Boolean = SIGNER_SHA256_REGEX.matches(signerSha256)

    fun isAuthorized(
        owner: String,
        repo: String,
        channelAuthorized: Boolean,
        signerSha256: String,
        isDebugBuild: Boolean,
        featureEnabled: Boolean,
    ): Boolean =
        channelAuthorized &&
            featureEnabled &&
            !isDebugBuild &&
            owner == AUTHORIZED_OWNER &&
            repo == AUTHORIZED_REPO &&
            isValidSignerSha256(signerSha256)
}
