package com.doctorlestrange.store.domain

import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkChecksumVerifierTest {

    private val hashA = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    private val hashB = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"

    private fun asset(
        id: Long,
        name: String,
        size: Long = 1024L,
        url: String = "https://github.com/DoctorLestrange/app/releases/download/v1/$name",
        digest: String? = null
    ) = CachedReleaseAsset(
        id = id,
        name = name,
        contentType = if (name.endsWith(".apk")) "application/vnd.android.package-archive" else "text/plain",
        size = size,
        downloadUrl = url,
        downloadCount = 0,
        digest = digest
    )

    @Test
    fun parsesValidGitHubApiDigestAndRejectsInvalidOnes() {
        assertEquals(hashA, ApkChecksumVerifier.parseApiDigest("sha256:${hashA.uppercase()}"))
        assertEquals(hashB, ApkChecksumVerifier.parseApiDigest("  SHA256:$hashB  "))
        assertNull(ApkChecksumVerifier.parseApiDigest(null))
        assertNull(ApkChecksumVerifier.parseApiDigest("sha512:$hashA"))
        assertNull(ApkChecksumVerifier.parseApiDigest("sha256:short"))
        assertNull(ApkChecksumVerifier.parseApiDigest(hashA))
    }

    @Test
    fun prioritizesExactSidecarAndFiltersInsecureOrOversizedAssets() {
        val apk = asset(1, "MyApp-v1.0.apk", size = 5_000_000L)
        val candidates = ApkChecksumVerifier.findChecksumCandidates(
            apkAssetName = apk.name,
            releaseAssets = listOf(
                apk,
                asset(2, "SHA256SUMS.txt", size = 400L),
                asset(3, "MyApp-v1.0.apk.sha256", size = 100L),
                asset(4, "OtherApp.apk.sha256", size = 100L),
                asset(5, "checksums.txt", size = 100L, url = "http://insecure.example/checksums.txt"),
                asset(6, "hashes.txt", size = ApkChecksumVerifier.MAX_CHECKSUM_FILE_BYTES + 1L)
            )
        )
        assertEquals(listOf("MyApp-v1.0.apk.sha256", "SHA256SUMS.txt"), candidates.map { it.asset.name })
        assertTrue(candidates.first().isPerFileSidecar)
        assertFalse(candidates.last().isPerFileSidecar)
    }

    @Test
    fun extractsGnuBsdAndBareHashesCorrectly() {
        val gnuManifest = """
            \uFEFF# Release checksums
            $hashB  other-app.apk
            ${hashA.uppercase()} *./dist/MyApp-v1.0.apk
        """.trimIndent()
        assertEquals(
            hashA,
            ApkChecksumVerifier.extractExpectedSha256(gnuManifest, "MyApp-v1.0.apk", isPerFileSidecar = false)
        )

        val bsdManifest = "SHA256 (MyApp-v1.0.apk) = $hashB\n"
        assertEquals(
            hashB,
            ApkChecksumVerifier.extractExpectedSha256(bsdManifest, "MyApp-v1.0.apk", isPerFileSidecar = false)
        )

        assertEquals(
            hashA,
            ApkChecksumVerifier.extractExpectedSha256("$hashA\n", "MyApp-v1.0.apk", isPerFileSidecar = true)
        )
        assertEquals(
            hashB,
            ApkChecksumVerifier.extractExpectedSha256("sha256:$hashB", "MyApp-v1.0.apk", isPerFileSidecar = true)
        )
    }

    @Test
    fun rejectsBareHashInManifestAndWrongFilenameInSidecar() {
        assertNull(
            ApkChecksumVerifier.extractExpectedSha256(hashA, "MyApp-v1.0.apk", isPerFileSidecar = false)
        )
        assertNull(
            ApkChecksumVerifier.extractExpectedSha256("$hashB  DifferentApp.apk", "MyApp-v1.0.apk", isPerFileSidecar = true)
        )
        assertNull(
            ApkChecksumVerifier.extractExpectedSha256("$hashA\n$hashB", "MyApp-v1.0.apk", isPerFileSidecar = true)
        )
    }

    @Test
    fun constantTimeMatchAndHexEncodingWork() {
        assertTrue(ApkChecksumVerifier.matchesConstantTime(hashA, hashA.uppercase()))
        assertFalse(ApkChecksumVerifier.matchesConstantTime(hashA, hashB))
        assertFalse(ApkChecksumVerifier.matchesConstantTime("invalid", hashA))
        assertEquals("000aff", ApkChecksumVerifier.toHexString(byteArrayOf(0x00, 0x0A, 0xFF.toByte())))
        assertEquals("e3b0c442…7852b855", ApkChecksumVerifier.shortDigest(hashA))
    }

    @Test
    fun detectsPotentialChecksumFromDigestOrSidecar() {
        val apkWithDigest = asset(1, "App.apk", digest = "sha256:$hashA")
        assertTrue(ApkChecksumVerifier.hasPotentialChecksum(apkWithDigest, listOf(apkWithDigest)))

        val apkNoDigest = asset(2, "App.apk")
        assertFalse(ApkChecksumVerifier.hasPotentialChecksum(apkNoDigest, listOf(apkNoDigest)))
        assertTrue(
            ApkChecksumVerifier.hasPotentialChecksum(
                apkNoDigest,
                listOf(apkNoDigest, asset(3, "App.sha256"))
            )
        )
    }

    @Test
    fun rejectsConflictingDuplicateEntriesAndAcceptsIdenticalDuplicates() {
        val conflicting = """
            $hashA  MyApp-v1.0.apk
            $hashB  ./dist/MyApp-v1.0.apk
        """.trimIndent()
        assertNull(
            ApkChecksumVerifier.extractExpectedSha256(conflicting, "MyApp-v1.0.apk", isPerFileSidecar = false)
        )

        val identical = """
            $hashA  MyApp-v1.0.apk
            SHA256 (MyApp-v1.0.apk) = ${hashA.uppercase()}
        """.trimIndent()
        assertEquals(
            hashA,
            ApkChecksumVerifier.extractExpectedSha256(identical, "MyApp-v1.0.apk", isPerFileSidecar = false)
        )
    }
}
