package com.doctorlestrange.store.domain

/**
 * Clean semantic version comparator for GitHub release tags and Android versionNames.
 * Handles prefixes like "v1.2.3", "release-2.0", "1.4.2-beta.1", etc.
 */
object SemVer {
    data class ParsedVersion(
        val parts: List<Int>,
        val prerelease: String? = null
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            val maxLen = maxOf(parts.size, other.parts.size)
            for (i in 0 until maxLen) {
                val a = parts.getOrElse(i) { 0 }
                val b = other.parts.getOrElse(i) { 0 }
                if (a != b) return a.compareTo(b)
            }
            return when {
                prerelease == null && other.prerelease != null -> 1
                prerelease != null && other.prerelease == null -> -1
                prerelease != null && other.prerelease != null -> comparePrerelease(prerelease, other.prerelease)
                else -> 0
            }
        }

        private fun comparePrerelease(a: String, b: String): Int {
            val aParts = a.split('.')
            val bParts = b.split('.')
            val maxParts = maxOf(aParts.size, bParts.size)
            for (i in 0 until maxParts) {
                if (i >= aParts.size) return -1
                if (i >= bParts.size) return 1
                val pa = aParts[i]
                val pb = bParts[i]
                val na = pa.toIntOrNull()
                val nb = pb.toIntOrNull()
                val cmp = when {
                    na != null && nb != null -> na.compareTo(nb)
                    na != null -> -1
                    nb != null -> 1
                    else -> pa.compareTo(pb, ignoreCase = true)
                }
                if (cmp != 0) return cmp
            }
            return 0
        }
    }

    private val versionRegex = Regex("""(\d+(?:\.\d+)*)(?:-([0-9A-Za-z.-]+))?""")
    private val dottedVersionRegex = Regex("""(\d+\.\d+(?:\.\d+)*)(?:-([0-9A-Za-z.-]+))?""")
    private val vPrefixedDottedRegex = Regex("""(?:^|[^0-9A-Za-z])[vV](\d+\.\d+(?:\.\d+)*)(?:-([0-9A-Za-z.-]+))?""")

    fun parse(raw: String?): ParsedVersion? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val match = vPrefixedDottedRegex.find(raw.trim())
            ?: dottedVersionRegex.find(cleaned)
            ?: versionRegex.find(cleaned)
            ?: return null
        val numStrings = match.groupValues[1].split(".")
        val nums = numStrings.map { it.toIntOrNull() ?: return null }
        if (nums.isEmpty()) return null
        val pre = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
        return ParsedVersion(nums, pre)
    }

    /** Returns true if [remoteTag] represents a strictly newer version than [installedVersion]. */
    fun isNewer(remoteTag: String?, installedVersion: String?): Boolean {
        if (remoteTag.isNullOrBlank() || installedVersion.isNullOrBlank()) return false
        val remote = parse(remoteTag) ?: return false
        val local = parse(installedVersion) ?: return false
        return remote > local
    }

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim().removePrefix("v").removePrefix("V")
    }
}
