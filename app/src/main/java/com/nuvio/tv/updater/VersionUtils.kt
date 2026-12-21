package com.nuvio.tv.updater

internal data class SemanticVersion(
    val major: Long,
    val minor: Long,
    val patch: Long,
    val prerelease: List<String>
) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int {
        compareValues(major, other.major).takeIf { it != 0 }?.let { return it }
        compareValues(minor, other.minor).takeIf { it != 0 }?.let { return it }
        compareValues(patch, other.patch).takeIf { it != 0 }?.let { return it }

        if (prerelease.isEmpty() && other.prerelease.isEmpty()) return 0
        if (prerelease.isEmpty()) return 1
        if (other.prerelease.isEmpty()) return -1

        val sharedSize = minOf(prerelease.size, other.prerelease.size)
        for (index in 0 until sharedSize) {
            comparePrereleaseIdentifier(
                prerelease[index],
                other.prerelease[index]
            ).takeIf { it != 0 }?.let { return it }
        }
        return compareValues(prerelease.size, other.prerelease.size)
    }

    private fun comparePrereleaseIdentifier(left: String, right: String): Int {
        val leftNumeric = left.all(Char::isDigit)
        val rightNumeric = right.all(Char::isDigit)

        if (leftNumeric && rightNumeric) {
            val normalizedLeft = left.trimStart('0').ifEmpty { "0" }
            val normalizedRight = right.trimStart('0').ifEmpty { "0" }
            compareValues(normalizedLeft.length, normalizedRight.length)
                .takeIf { it != 0 }
                ?.let { return it }
            return normalizedLeft.compareTo(normalizedRight)
        }
        if (leftNumeric) return -1
        if (rightNumeric) return 1
        return left.compareTo(right)
    }
}

internal object VersionUtils {
    private val versionPattern = Regex(
        "^(\\d+)\\.(\\d+)\\.(\\d+)" +
            "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?" +
            "(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$"
    )
    private val versionCodePattern = Regex("(?i)version\\s*code\\s*[:=]\\s*(\\d+)")
    private val sha256LabelPattern = Regex("(?i)sha-?256\\s*[:=]\\s*[`\"']?([0-9a-fA-F]{64})[`\"']?")
    private val sha256SumLinePattern = Regex("^([0-9a-fA-F]{64})\\s+\\*?(.+)$")
    private val bareSha256Pattern = Regex("^[0-9a-fA-F]{64}$")

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    fun parse(raw: String?): SemanticVersion? {
        val match = versionPattern.matchEntire(normalize(raw)) ?: return null
        return SemanticVersion(
            major = match.groupValues[1].toLongOrNull() ?: return null,
            minor = match.groupValues[2].toLongOrNull() ?: return null,
            patch = match.groupValues[3].toLongOrNull() ?: return null,
            prerelease = match.groupValues[4]
                .takeIf(String::isNotEmpty)
                ?.split('.')
                .orEmpty()
        )
    }

    fun isPrerelease(raw: String?): Boolean = parse(raw)?.prerelease?.isNotEmpty() == true

    fun isRemoteNewer(
        remote: String?,
        local: String?,
        remoteCode: Long? = null,
        localCode: Long? = null
    ): Boolean {
        if (remoteCode != null && localCode != null) {
            return remoteCode > localCode &&
                (parse(remote)?.let { rv -> parse(local)?.let { lv -> rv >= lv } } ?: false)
        }
        val remoteVersion = parse(remote) ?: return false
        val localVersion = parse(local) ?: return false
        return remoteVersion > localVersion
    }

    fun parseVersionCodeFromNotes(notes: String?): Long? {
        if (notes.isNullOrBlank()) return null
        return versionCodePattern.find(notes)?.groupValues?.get(1)?.toLongOrNull()
    }

    fun parseSha256FromText(text: String?, assetName: String? = null): String? {
        if (text.isNullOrBlank()) return null
        val trimmed = text.trim()

        // Bare 64-hex checksum (e.g., KestrelTV.apk.sha256 containing only the digest).
        if (bareSha256Pattern.matches(trimmed)) {
            return trimmed.lowercase()
        }

        // Checksums file lines: "<hash>  <filename>" or "<hash> *<filename>".
        val targetFileName = assetName?.substringAfterLast('/')?.substringAfterLast('\\')
        val sumLines = trimmed.lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .mapNotNull { line -> sha256SumLinePattern.matchEntire(line) }
            .toList()
        if (sumLines.isNotEmpty()) {
            val matched = if (targetFileName != null) {
                sumLines.firstOrNull { match ->
                    val entryName = match.groupValues[2]
                        .trim()
                        .substringAfterLast('/')
                        .substringAfterLast('\\')
                    entryName.equals(targetFileName, ignoreCase = true)
                }
            } else {
                sumLines.singleOrNull()
            }
            if (matched != null) {
                return matched.groupValues[1].lowercase()
            }
            // If lines exist with filenames and none matched the requested asset, don't pick the wrong digest.
            if (targetFileName != null) {
                return sha256LabelPattern.find(trimmed)?.groupValues?.get(1)?.lowercase()
            }
        }

        // Labeled checksum in release notes, e.g., "SHA-256: <hash>".
        return sha256LabelPattern.find(trimmed)?.groupValues?.get(1)?.lowercase()
    }
}
