package com.nuvio.tv.updater

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateChannelPolicyTest {
    private val validSignerSha256 = "a".repeat(64)

    private fun authorized(
        owner: String = "ErsiZyka",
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
    fun `channel disabled is never authorized`() {
        assertFalse(authorized(channelAuthorized = false))
    }

    @Test
    fun `upstream repository is rejected even when enabled`() {
        assertFalse(authorized(owner = "NuvioMedia", repo = "NuvioTV"))
        assertFalse(authorized(owner = "ErsiZyka", repo = "NuvioTV"))
        assertFalse(authorized(owner = "NuvioMedia", repo = "KestrelTV"))
    }

    @Test
    fun `empty or lookalike owner and repo are rejected`() {
        assertFalse(authorized(owner = "", repo = ""))
        assertFalse(authorized(owner = "ErsiZyka", repo = ""))
        assertFalse(authorized(owner = "", repo = "KestrelTV"))
        assertFalse(authorized(owner = " ErsiZyka", repo = "KestrelTV"))
        assertFalse(authorized(owner = "ErsiZyka", repo = "kestreltv"))
    }

    @Test
    fun `missing or malformed signer sha256 is rejected`() {
        val malformed =
            listOf(
                "",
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

    @Test
    fun `debug builds are rejected even when the channel is enabled`() {
        assertFalse(authorized(isDebugBuild = true))
    }

    @Test
    fun `disabled update feature is rejected even when the channel is enabled`() {
        assertFalse(authorized(featureEnabled = false))
    }

    @Test
    fun `only the fully authorized KestrelTV release channel is accepted`() {
        assertTrue(authorized())
    }
}
