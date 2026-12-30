package com.doctorlestrange.store.data.repository

import com.doctorlestrange.store.data.local.RepoEntity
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

    private fun sampleRepo(
        id: Long,
        name: String,
        language: String? = null,
        hasApkAsset: Boolean = false
    ) = RepoEntity(
        id = id,
        name = name,
        fullName = "DoctorLestrange/$name",
        description = "",
        language = language,
        topicsCsv = "",
        stargazersCount = 0,
        forksCount = 0,
        openIssuesCount = 0,
        sizeKb = 100,
        licenseName = null,
        defaultBranch = "main",
        htmlUrl = "https://github.com/DoctorLestrange/$name",
        homepage = "",
        hasPages = false,
        pagesUrl = null,
        isFork = false,
        isArchived = false,
        pushedAt = "2026-12-30T00:00:00Z",
        updatedAt = "2026-12-30T00:00:00Z",
        createdAt = "2026-01-01T00:00:00Z",
        hasApkAsset = hasApkAsset
    )

    @Test
    fun homeForceRefreshChecksApkAndChangedReposEvenWithinCacheWindow() {
        val now = 10_000_000L
        val recentFetch = now - 5 * 60_000L // 5 min ago (inside 60 min cache window)
        val staleFetch = now - 90 * 60_000L // 90 min ago

        val apkRepo = sampleRepo(1L, "Syncubus", language = "Kotlin", hasApkAsset = true)
        val changedWebRepo = sampleRepo(2L, "NewReleaseWeb", language = "TypeScript", hasApkAsset = false)
        val staleWebRepo = sampleRepo(3L, "OldSite", language = "HTML", hasApkAsset = false)
        val unchangedWebRepos = (4L..20L).map { id ->
            sampleRepo(id, "StaticSite$id", language = "HTML", hasApkAsset = false)
        }
        val allRepos = listOf(apkRepo, changedWebRepo, staleWebRepo) + unchangedWebRepos
        val lastFetched = allRepos.associate { it.id to recentFetch }.toMutableMap().apply {
            this[staleWebRepo.id] = staleFetch
        }

        // Unauthenticated FORCE_REFRESH on large account (>15 repos) checks APK, changed, and stale repos
        // without wasting quota on unchanged non-APK repos checked 5 minutes ago.
        val unauthForce = GitHubRepository.selectReleaseCandidates(
            allRepos = allRepos,
            lastFetchedByRepo = lastFetched,
            changedRepoIds = setOf(changedWebRepo.id),
            now = now,
            scanMode = ReleaseScanMode.FORCE_REFRESH,
            isAuthenticated = false,
            budget = allRepos.size
        )
        assertEquals(listOf(1L, 2L, 3L), unauthForce.map { it.id })

        // Authenticated FORCE_REFRESH checks every non-fork repo regardless of cache age.
        val authForce = GitHubRepository.selectReleaseCandidates(
            allRepos = allRepos,
            lastFetchedByRepo = lastFetched,
            changedRepoIds = setOf(changedWebRepo.id),
            now = now,
            scanMode = ReleaseScanMode.FORCE_REFRESH,
            isAuthenticated = true,
            budget = allRepos.size
        )
        assertEquals(allRepos.size, authForce.size)

        // Small account (<=15 repos) checks every repo on FORCE_REFRESH even without a token.
        val smallRepos = allRepos.take(6)
        val smallForce = GitHubRepository.selectReleaseCandidates(
            allRepos = smallRepos,
            lastFetchedByRepo = lastFetched,
            changedRepoIds = emptySet(),
            now = now,
            scanMode = ReleaseScanMode.FORCE_REFRESH,
            isAuthenticated = false,
            budget = smallRepos.size
        )
        assertEquals(smallRepos.size, smallForce.size)
    }

    @Test
    fun smartSyncRefreshesChangedReposEvenWhenRecentlyScanned() {
        val now = 10_000_000L
        val recentFetch = now - 5 * 60_000L
        val changedApk = sampleRepo(1L, "DoctorLestrange", language = "Kotlin", hasApkAsset = true)
        val unchangedApk = sampleRepo(2L, "ClockBlock", language = "Kotlin", hasApkAsset = true)
        val neverScanned = sampleRepo(3L, "FreshApp", language = "Kotlin", hasApkAsset = false)

        val candidates = GitHubRepository.selectReleaseCandidates(
            allRepos = listOf(unchangedApk, neverScanned, changedApk),
            lastFetchedByRepo = mapOf(
                changedApk.id to recentFetch,
                unchangedApk.id to recentFetch
            ),
            changedRepoIds = setOf(changedApk.id),
            now = now,
            scanMode = ReleaseScanMode.SMART,
            isAuthenticated = false,
            budget = 10
        )

        assertEquals(listOf(changedApk.id, neverScanned.id), candidates.map { it.id })
    }

    @Test
    fun forceRefreshChecksLikelyAndroidReposEvenBeforeFirstApkAndTieBreaksOldestFirst() {
        val now = 10_000_000L
        val newestFetch = now - 2 * 60_000L
        val olderFetch = now - 15 * 60_000L

        val syncubus = sampleRepo(1L, "Syncubus", language = "Kotlin", hasApkAsset = true)
        val clockBlock = sampleRepo(2L, "ClockBlock", language = "Kotlin", hasApkAsset = true)
        val brandNewKotlinApp = sampleRepo(3L, "FreshKotlinApp", language = "Kotlin", hasApkAsset = false)
        val unchangedWeb = (4L..20L).map { id ->
            sampleRepo(id, "StaticSite$id", language = "HTML", hasApkAsset = false)
        }
        val allRepos = listOf(syncubus, clockBlock, brandNewKotlinApp) + unchangedWeb
        val lastFetched = allRepos.associate { it.id to newestFetch }.toMutableMap().apply {
            this[clockBlock.id] = olderFetch
        }

        // ClockBlock and Syncubus tie on priority score (160), so ClockBlock (older fetch) must go first.
        // Brand-new Kotlin repo (no APK yet) must also be checked in case CI published after pushed_at.
        val candidates = GitHubRepository.selectReleaseCandidates(
            allRepos = allRepos,
            lastFetchedByRepo = lastFetched,
            changedRepoIds = emptySet(),
            now = now,
            scanMode = ReleaseScanMode.FORCE_REFRESH,
            isAuthenticated = false,
            budget = allRepos.size
        )

        assertEquals(listOf(clockBlock.id, syncubus.id, brandNewKotlinApp.id), candidates.map { it.id })
    }
}
