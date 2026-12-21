package com.nuvio.tv.updater

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateChannelPolicyTest {
    private val validSignerSha256 = "a".repeat(64)

    private fun authorized(
        owner: String = "Assareth",
        repo: String = "KestrelTV",
        channelAuthorized: Boolean = true,
        signerSha256: String = validSignerSha256,
        isDebugBuild: Boolean = false,
        featureEnabled: Boolean = true,
    ): Boolean =
        UpdateChannelPolicy.isAuthorized(
            owner = owner,
            repo = repo,
            channelAuthorized = channelAuthorized,
            signerSha256 = signerSha256,
            isDebugBuild = isDebugBuild,
            featureEnabled = featureEnabled,
        )

    @Test
    fun `authorized Assareth KestrelTV channel accepts valid signer and empty signer`() {
        assertTrue(authorized(signerSha256 = validSignerSha256, isDebugBuild = false))
        assertTrue(authorized(signerSha256 = "", isDebugBuild = false))
    }

    @Test
    fun `authorized Assareth KestrelTV channel accepts both debug and release builds`() {
        assertTrue(authorized(isDebugBuild = true, signerSha256 = validSignerSha256))
        assertTrue(authorized(isDebugBuild = true, signerSha256 = ""))
        assertTrue(authorized(isDebugBuild = false, signerSha256 = validSignerSha256))
        assertTrue(authorized(isDebugBuild = false, signerSha256 = ""))
    }

    @Test
    fun `channel disabled is never authorized`() {
        assertFalse(authorized(channelAuthorized = false))
    }

    @Test
    fun `disabled update feature is rejected even when the channel is enabled`() {
        assertFalse(authorized(featureEnabled = false))
    }

    @Test
    fun `upstream and legacy fork repositories are rejected even when enabled`() {
        assertFalse(authorized(owner = "NuvioMedia", repo = "NuvioTV"))
        assertFalse(authorized(owner = "ErsiZyka", repo = "KestrelTV"))
        assertFalse(authorized(owner = "Assareth", repo = "NuvioTV"))
        assertFalse(authorized(owner = "NuvioMedia", repo = "KestrelTV"))
    }

    @Test
    fun `empty wrong case and whitespace owner or repo are rejected`() {
        assertFalse(authorized(owner = "", repo = ""))
        assertFalse(authorized(owner = "Assareth", repo = ""))
        assertFalse(authorized(owner = "", repo = "KestrelTV"))
        assertFalse(authorized(owner = " Assareth", repo = "KestrelTV"))
        assertFalse(authorized(owner = "Assareth ", repo = "KestrelTV"))
        assertFalse(authorized(owner = "Assareth", repo = " KestrelTV"))
        assertFalse(authorized(owner = "Assareth", repo = "KestrelTV "))
        assertFalse(authorized(owner = "assareth", repo = "KestrelTV"))
        assertFalse(authorized(owner = "Assareth", repo = "kestreltv"))
        assertFalse(authorized(owner = "ASSARETH", repo = "KESTRELTV"))
    }

    @Test
    fun `malformed non-empty signer sha256 is rejected`() {
        val malformed =
            listOf(
                " ",
                "a".repeat(63),
                "a".repeat(65),
                "g".repeat(64),
                "A".repeat(64),
                "sha256:${"a".repeat(64)}",
            )
        malformed.forEach { signer ->
            assertFalse("signer=$signer", authorized(signerSha256 = signer))
        }
    }
}
