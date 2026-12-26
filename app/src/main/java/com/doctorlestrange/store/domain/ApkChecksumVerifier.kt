package com.doctorlestrange.store.domain

import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import java.security.MessageDigest
import java.util.Locale

enum class ApkVerificationStatus(val id: String) {
    VERIFIED("VERIFIED"),
    UNAVAILABLE("UNAVAILABLE"),
    SKIPPED("SKIPPED");

    companion object {
        fun fromId(raw: String?): ApkVerificationStatus? =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) }
    }
}

data class ChecksumCandidate(
    val asset: CachedReleaseAsset,
    val isPerFileSidecar: Boolean,
    val priority: Int
)

/**
 * Pure-Kotlin SHA-256 checksum selection, parsing, and constant-time comparison
 * for GitHub Release APK assets (both API `digest` fields and sidecar checksum files).
 */
object ApkChecksumVerifier {
    const val MAX_CHECKSUM_FILE_BYTES = 256L * 1024L // 256 KB safety cap

    private val apiDigestRegex = Regex("^sha256:([0-9a-fA-F]{64})$", RegexOption.IGNORE_CASE)
    private val hex64Regex = Regex("^[0-9a-fA-F]{64}$")
    private val bsdLineRegex = Regex("""^SHA256\s*\((.+)\)\s*=\s*([0-9a-fA-F]{64})$""", RegexOption.IGNORE_CASE)
    private val gnuLineRegex = Regex("""^([0-9a-fA-F]{64})\s+[*]?(.+)$""")

    private val manifestExactNames = setOf(
        "sha256sums",
        "sha256sums.txt",
        "sha256sum",
        "sha256sum.txt",
        "sha256.txt",
        "checksums",
        "checksums.txt",
        "checksums.sha256",
        "hashes.txt",
        "digests.txt"
    )

    private val sidecarSuffixes = listOf(".sha256", ".sha256sum", ".sha256.txt")

    /** Parses GitHub Releases API `asset.digest` values like `"sha256:<64 hex>"`. */
    fun parseApiDigest(rawDigest: String?): String? {
        val trimmed = rawDigest?.trim().orEmpty()
        val match = apiDigestRegex.matchEntire(trimmed) ?: return null
        return match.groupValues[1].lowercase(Locale.ROOT)
    }

    /** Returns true if this release exposes either a GitHub API digest or a matching checksum file for [apkAsset]. */
    fun hasPotentialChecksum(
        apkAsset: CachedReleaseAsset,
        releaseAssets: List<CachedReleaseAsset>
    ): Boolean {
        return parseApiDigest(apkAsset.digest) != null ||
            findChecksumCandidates(apkAsset.name, releaseAssets).isNotEmpty()
    }

    /**
     * Finds HTTPS checksum assets in the same release that may hold the SHA-256 hash
     * for [apkAssetName], ordered with exact per-file sidecars first and manifests second.
     */
    fun findChecksumCandidates(
        apkAssetName: String,
        releaseAssets: List<CachedReleaseAsset>
    ): List<ChecksumCandidate> {
        val targetLower = baseName(apkAssetName).lowercase(Locale.ROOT)
        if (targetLower.isEmpty()) return emptyList()
        val targetWithoutApk = targetLower.removeSuffix(".apk")

        val exactSidecarNames = buildSet {
            for (suffix in sidecarSuffixes) {
                add(targetLower + suffix)
                if (targetWithoutApk != targetLower && targetWithoutApk.isNotEmpty()) {
                    add(targetWithoutApk + suffix)
                }
            }
        }

        val candidates = mutableListOf<ChecksumCandidate>()
        for (asset in releaseAssets) {
            if (asset.isApk) continue
            if (!asset.downloadUrl.startsWith("https://", ignoreCase = true)) continue
            if (asset.size > MAX_CHECKSUM_FILE_BYTES || asset.size < 0L) continue

            val nameLower = baseName(asset.name).lowercase(Locale.ROOT)
            if (nameLower == targetLower) continue

            when {
                nameLower in exactSidecarNames -> {
                    candidates += ChecksumCandidate(
                        asset = asset,
                        isPerFileSidecar = true,
                        priority = 0
                    )
                }
                nameLower in manifestExactNames ||
                    nameLower.endsWith("sha256sums") ||
                    nameLower.endsWith("sha256sums.txt") ||
                    nameLower.endsWith(".sha256sums") ||
                    nameLower.endsWith("checksums.txt") ||
                    nameLower.endsWith("checksums.sha256") -> {
                    candidates += ChecksumCandidate(
                        asset = asset,
                        isPerFileSidecar = false,
                        priority = 1
                    )
                }
            }
        }
        return candidates.sortedWith(compareBy<ChecksumCandidate> { it.priority }.thenBy { it.asset.name.lowercase(Locale.ROOT) })
    }

    /**
     * Extracts the expected lowercase 64-character SHA-256 hex digest for [targetAssetName].
     *
     * Supports:
     * - GNU `sha256sum`: `<hash>  <filename>` or `<hash> *./path/<filename>`
     * - BSD/OpenSSL: `SHA256 (<filename>) = <hash>`
     * - Single-hash sidecars (only when [isPerFileSidecar] is true): bare `<hash>` or `sha256:<hash>`
     */
    fun extractExpectedSha256(
        content: String,
        targetAssetName: String,
        isPerFileSidecar: Boolean
    ): String? {
        val targetBase = baseName(targetAssetName).lowercase(Locale.ROOT)
        if (targetBase.isEmpty()) return null

        val lines = content
            .removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        val bareHashes = mutableSetOf<String>()
        val matchedNamedHashes = mutableSetOf<String>()
        var sawNamedEntry = false

        for (line in lines) {
            val bsdMatch = bsdLineRegex.matchEntire(line)
            if (bsdMatch != null) {
                sawNamedEntry = true
                val file = baseName(bsdMatch.groupValues[1].trim()).lowercase(Locale.ROOT)
                if (file == targetBase) {
                    matchedNamedHashes += bsdMatch.groupValues[2].lowercase(Locale.ROOT)
                }
                continue
            }

            val gnuMatch = gnuLineRegex.matchEntire(line)
            if (gnuMatch != null) {
                sawNamedEntry = true
                val hash = gnuMatch.groupValues[1].lowercase(Locale.ROOT)
                val file = baseName(gnuMatch.groupValues[2].trim().trim('"')).lowercase(Locale.ROOT)
                if (file == targetBase) {
                    matchedNamedHashes += hash
                }
                continue
            }

            if (isPerFileSidecar) {
                val apiParsed = parseApiDigest(line)
                if (apiParsed != null) {
                    bareHashes += apiParsed
                } else if (hex64Regex.matches(line)) {
                    bareHashes += line.lowercase(Locale.ROOT)
                }
            }
        }

        // Reject conflicting duplicate entries for the same APK filename.
        if (matchedNamedHashes.size == 1) {
            return matchedNamedHashes.first()
        }
        if (matchedNamedHashes.size > 1) {
            return null
        }

        // Only accept a bare hash from an exact per-file sidecar when no mismatched filename was present.
        if (isPerFileSidecar && !sawNamedEntry && bareHashes.size == 1) {
            return bareHashes.first()
        }
        return null
    }

    /** Constant-time comparison of two SHA-256 hex strings. */
    fun matchesConstantTime(expectedHex: String, actualHex: String): Boolean {
        val exp = expectedHex.trim().lowercase(Locale.ROOT)
        val act = actualHex.trim().lowercase(Locale.ROOT)
        if (!hex64Regex.matches(exp) || !hex64Regex.matches(act)) return false
        return MessageDigest.isEqual(
            exp.toByteArray(Charsets.US_ASCII),
            act.toByteArray(Charsets.US_ASCII)
        )
    }

    fun toHexString(bytes: ByteArray): String {
        val digits = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = digits[v ushr 4]
            out[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(out)
    }

    fun shortDigest(hex: String): String {
        val clean = hex.trim().lowercase(Locale.ROOT)
        return if (clean.length >= 16) "${clean.take(8)}…${clean.takeLast(8)}" else clean
    }

    private fun baseName(path: String): String {
        return path.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .removePrefix("./")
    }
}
