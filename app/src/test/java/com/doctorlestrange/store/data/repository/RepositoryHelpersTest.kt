package com.doctorlestrange.store.data.repository

import com.doctorlestrange.store.data.remote.GitHubClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryHelpersTest {

    @Test
    fun distinguishesRateLimitResponsesFromOtherForbiddenErrors() {
        assertTrue(GitHubRepository.isRateLimitResponse(429, null, null))
        assertTrue(GitHubRepository.isRateLimitResponse(403, "0", null))
        assertTrue(GitHubRepository.isRateLimitResponse(403, "50", "60"))
        assertFalse(GitHubRepository.isRateLimitResponse(403, "45", null))
        assertFalse(GitHubRepository.isRateLimitResponse(401, "0", null))
        assertFalse(GitHubRepository.isRateLimitResponse(500, null, null))
    }

    @Test
    fun detectsPaginationViaLinkHeaderOrPageSize() {
        assertTrue(
            GitHubRepository.hasNextPage(
                linkHeader = """<https://api.github.com/user/repos?page=2>; rel="next", <https://api.github.com/user/repos?page=5>; rel="last"""",
                pageSize = 100,
                perPage = 100
            )
        )
        assertFalse(
            GitHubRepository.hasNextPage(
                linkHeader = """<https://api.github.com/user/repos?page=1>; rel="prev"""",
                pageSize = 100,
                perPage = 100
            )
        )
        assertTrue(GitHubRepository.hasNextPage(null, pageSize = 100, perPage = 100))
        assertFalse(GitHubRepository.hasNextPage(null, pageSize = 42, perPage = 100))
    }

    @Test
    fun resetsRateLimitQuotaWhenTokenChanges() {
        val client = GitHubClient()
        assertEquals(60, client.rateLimit.value.limit)
        assertFalse(client.rateLimit.value.isAuthenticated)

        client.setToken("ghp_exampletoken")
        assertEquals(5000, client.rateLimit.value.limit)
        assertEquals(5000, client.rateLimit.value.remaining)
        assertTrue(client.rateLimit.value.isAuthenticated)

        client.setToken("")
        assertEquals(60, client.rateLimit.value.limit)
        assertEquals(60, client.rateLimit.value.remaining)
        assertFalse(client.rateLimit.value.isAuthenticated)
    }

    @Test
    fun sanitizesApkFileNamesAndLimitsLength() {
        assertEquals("app-release.apk", ApkStoreManager.sanitizeApkFileName("../app-release.apk"))
        assertEquals("my_app_v1.apk", ApkStoreManager.sanitizeApkFileName("my app:v1.apk"))
        assertEquals("release.apk", ApkStoreManager.sanitizeApkFileName("..."))
        assertEquals("bundle.apk", ApkStoreManager.sanitizeApkFileName("bundle"))
        val veryLong = "x".repeat(250) + ".apk"
        val sanitized = ApkStoreManager.sanitizeApkFileName(veryLong)
        assertTrue(sanitized.length <= 120)
        assertTrue(sanitized.endsWith(".apk"))
    }

    @Test
    fun validatesAndroidPackageNames() {
        assertTrue(ApkStoreManager.isValidPackageName("com.doctorlestrange.store.app"))
        assertTrue(ApkStoreManager.isValidPackageName("io.github.doctor_lestrange.hub2"))
        assertFalse(ApkStoreManager.isValidPackageName(""))
        assertFalse(ApkStoreManager.isValidPackageName("singleword"))
        assertFalse(ApkStoreManager.isValidPackageName("com.doctorlestrange.store.my app"))
        assertFalse(ApkStoreManager.isValidPackageName("123.example.app"))
        assertFalse(ApkStoreManager.isValidPackageName("com..app"))
    }

    @Test
    fun normalizesCompactAndSeparatedAndroidRepoNamesConsistently() {
        assertEquals("billuminati", ApkStoreManager.normalizeForMatch("Billuminati"))
        assertEquals("billuminati", ApkStoreManager.normalizeForMatch("Billuminati-Android"))
        assertEquals("serpentis", ApkStoreManager.normalizeForMatch("Serpentis"))
        assertEquals("serpentis", ApkStoreManager.normalizeForMatch("SerpentisAndroid"))
        assertEquals("marksheet", ApkStoreManager.normalizeForMatch("Marksheet"))
        assertEquals("marksheet", ApkStoreManager.normalizeForMatch("MarksheetAndroid"))
        assertEquals("marksheet", ApkStoreManager.normalizeForMatch("Marksheet Android"))
        assertEquals("clockblock", ApkStoreManager.normalizeForMatch("ClockBlock"))
        assertEquals("syncubus", ApkStoreManager.normalizeForMatch("Syncubus"))
        assertEquals("myapp", ApkStoreManager.normalizeForMatch("MyApp"))
        assertEquals("webapp", ApkStoreManager.normalizeForMatch("WebApp"))
        assertTrue(ApkStoreManager.hasAndroidPlatformSuffix("SerpentisAndroid"))
        assertTrue(ApkStoreManager.hasAndroidPlatformSuffix("Billuminati-Android"))
        assertFalse(ApkStoreManager.hasAndroidPlatformSuffix("Serpentis"))
    }
}
