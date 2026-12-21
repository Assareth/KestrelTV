package com.nuvio.tv.updater

/**
 * Single fail-closed gate for the in-app updater. Updates are only authorized when the feed points to the
 * KestrelTV fork (`Assareth/KestrelTV`), the channel is explicitly enabled, the update feature is enabled,
 * and any configured signer SHA-256 digest is valid lowercase hex.
 */
internal object UpdateChannelPolicy {
    const val AUTHORIZED_OWNER = "Assareth"
    const val AUTHORIZED_REPO = "KestrelTV"

    private val SIGNER_SHA256_REGEX = Regex("[0-9a-f]{64}")

    fun isValidSignerSha256(signerSha256: String): Boolean = SIGNER_SHA256_REGEX.matches(signerSha256)

    fun isAuthorized(
        owner: String,
        repo: String,
        channelAuthorized: Boolean,
        signerSha256: String,
        isDebugBuild: Boolean = true,
        featureEnabled: Boolean,
    ): Boolean =
        channelAuthorized &&
            featureEnabled &&
            owner == AUTHORIZED_OWNER &&
            repo == AUTHORIZED_REPO &&
            (signerSha256.isEmpty() || isValidSignerSha256(signerSha256))
}
