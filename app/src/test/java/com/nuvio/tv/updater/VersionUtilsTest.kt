package com.nuvio.tv.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionUtilsTest {
    private val validHashA = "a".repeat(64)
    private val validHashB = "0123456789abcdef".repeat(4)

    @Test
    fun `stable release is newer than its prerelease`() {
        assertTrue(VersionUtils.isRemoteNewer("1.1.0", "1.1.0-rc.2"))
    }

    @Test
    fun `beta identifiers use numeric ordering`() {
        assertTrue(VersionUtils.isRemoteNewer("1.1.0-beta.10", "1.1.0-beta.9"))
    }

    @Test
    fun `prerelease for a later minor is newer than current stable`() {
        assertTrue(VersionUtils.isRemoteNewer("1.1.0-beta.1", "1.0.3"))
    }

    @Test
    fun `stable channel patch is not newer than later minor beta`() {
        assertFalse(VersionUtils.isRemoteNewer("1.0.4", "1.1.0-beta.2"))
    }

    @Test
    fun `version prefix and build metadata do not affect precedence`() {
        assertFalse(VersionUtils.isRemoteNewer("v1.0.0+18", "1.0.0+17"))
    }

    @Test
    fun `invalid remote version is not offered`() {
        assertFalse(VersionUtils.isRemoteNewer("latest", "1.0.0"))
    }

    @Test
    fun `current beta naming is recognized as prerelease`() {
        assertTrue(VersionUtils.isPrerelease("0.8.12-beta"))
    }

    @Test
    fun `higher versionCode with higher or equal versionName is newer`() {
        assertTrue(
            VersionUtils.isRemoteNewer(
                remote = "1.2.0",
                local = "1.1.1",
                remoteCode = 1082L,
                localCode = 1081L
            )
        )
        assertTrue(
            VersionUtils.isRemoteNewer(
                remote = "1.1.1",
                local = "1.1.1",
                remoteCode = 1082L,
                localCode = 1081L
            )
        )
    }

    @Test
    fun `higher versionCode with lower versionName downgrade is rejected`() {
        assertFalse(
            VersionUtils.isRemoteNewer(
                remote = "1.1.0",
                local = "1.1.1",
                remoteCode = 1090L,
                localCode = 1081L
            )
        )
    }

    @Test
    fun `equal or lower versionCode with higher versionName is rejected`() {
        assertFalse(
            VersionUtils.isRemoteNewer(
                remote = "2.0.0",
                local = "1.1.1",
                remoteCode = 1081L,
                localCode = 1081L
            )
        )
        assertFalse(
            VersionUtils.isRemoteNewer(
                remote = "2.0.0",
                local = "1.1.1",
                remoteCode = 1080L,
                localCode = 1081L
            )
        )
    }

    @Test
    fun `missing versionCodes fall back to semver comparison`() {
        assertTrue(
            VersionUtils.isRemoteNewer(
                remote = "1.2.0",
                local = "1.1.1",
                remoteCode = null,
                localCode = 1081L
            )
        )
        assertTrue(
            VersionUtils.isRemoteNewer(
                remote = "1.2.0",
                local = "1.1.1",
                remoteCode = 1082L,
                localCode = null
            )
        )
        assertFalse(
            VersionUtils.isRemoteNewer(
                remote = "1.1.0",
                local = "1.1.1",
                remoteCode = null,
                localCode = null
            )
        )
    }

    @Test
    fun `parseVersionCodeFromNotes extracts version code formats and returns null when absent`() {
        assertEquals(1082L, VersionUtils.parseVersionCodeFromNotes("versionCode: 1082"))
        assertEquals(1082L, VersionUtils.parseVersionCodeFromNotes("Version Code: 1082"))
        assertEquals(1085L, VersionUtils.parseVersionCodeFromNotes("Release notes\nVersion Code = 1085\nFixes"))
        assertNull(VersionUtils.parseVersionCodeFromNotes("Bug fixes and performance improvements"))
        assertNull(VersionUtils.parseVersionCodeFromNotes(""))
        assertNull(VersionUtils.parseVersionCodeFromNotes(null))
    }

    @Test
    fun `parseSha256FromText parses bare hex and normalizes case`() {
        assertEquals(validHashA, VersionUtils.parseSha256FromText(validHashA))
        assertEquals(validHashA, VersionUtils.parseSha256FromText("  ${validHashA.uppercase()}  \n"))
    }

    @Test
    fun `parseSha256FromText parses multi-line SHA256SUMS with optional asterisk and path prefix`() {
        val sums = """
            $validHashA *build/outputs/apk/KestrelTV.apk
            $validHashB  ./other-app.apk
        """.trimIndent()

        assertEquals(validHashA, VersionUtils.parseSha256FromText(sums, "KestrelTV.apk"))
        assertEquals(validHashB, VersionUtils.parseSha256FromText(sums, "other-app.apk"))
        assertNull(VersionUtils.parseSha256FromText(sums, "missing.apk"))
        assertNull(VersionUtils.parseSha256FromText(sums, null))
    }

    @Test
    fun `parseSha256FromText parses labeled checksum in release notes`() {
        val notes = """
            ## Changes
            - Stability improvements
            SHA-256: `${validHashB.uppercase()}`
        """.trimIndent()

        assertEquals(validHashB, VersionUtils.parseSha256FromText(notes, "KestrelTV.apk"))
    }

    @Test
    fun `parseSha256FromText rejects malformed hashes`() {
        assertNull(VersionUtils.parseSha256FromText("a".repeat(63)))
        assertNull(VersionUtils.parseSha256FromText("a".repeat(65)))
        assertNull(VersionUtils.parseSha256FromText("g".repeat(64)))
        assertNull(VersionUtils.parseSha256FromText("SHA-256: ${"z".repeat(64)}"))
        assertNull(VersionUtils.parseSha256FromText("   "))
        assertNull(VersionUtils.parseSha256FromText(null))
    }
}
