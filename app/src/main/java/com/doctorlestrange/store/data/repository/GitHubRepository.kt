package com.doctorlestrange.store.data.repository

import android.util.Base64
import androidx.room.withTransaction
import com.doctorlestrange.store.data.local.AppDatabase
import com.doctorlestrange.store.data.local.ProfileEntity
import com.doctorlestrange.store.data.local.ReadmeCacheEntity
import com.doctorlestrange.store.data.local.ReleaseEntity
import com.doctorlestrange.store.data.local.RepoEntity
import com.doctorlestrange.store.data.local.SyncMetaEntity
import com.doctorlestrange.store.data.local.TrackedApkEntity
import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import com.doctorlestrange.store.data.remote.GitHubClient
import com.doctorlestrange.store.data.remote.GitHubReleaseDto
import com.doctorlestrange.store.data.remote.GitHubRepoDto
import com.doctorlestrange.store.data.remote.RateLimitState
import com.doctorlestrange.store.domain.SyncBannerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

sealed class SyncOutcome {
    data object Success : SyncOutcome()
    data class RateLimited(val resetEpochSeconds: Long, val message: String) : SyncOutcome()
    data class Offline(val message: String) : SyncOutcome()
    data class Error(val message: String) : SyncOutcome()
}

internal enum class ReleaseScanMode {
    SMART,
    FORCE_REFRESH,
    FORCE_ALL
}

class GitHubRepository(
    private val db: AppDatabase,
    private val client: GitHubClient
) {
    private val profileDao = db.profileDao()
    private val repoDao = db.repoDao()
    private val releaseDao = db.releaseDao()
    private val trackedApkDao = db.trackedApkDao()
    private val readmeDao = db.readmeDao()
    private val syncMetaDao = db.syncMetaDao()
    private val syncMutex = Mutex()

    // Unauthenticated short-timeout client so GitHub tokens are never sent to Pages hosts.
    private val pagesProbeClient = client.downloadClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val rateLimit: StateFlow<RateLimitState> = client.rateLimit

    fun observeProfile(): Flow<ProfileEntity?> =
        profileDao.observeProfile(GitHubClient.GITHUB_USERNAME)

    fun observeRepos(): Flow<List<RepoEntity>> = repoDao.observeAllRepos()

    fun observeRepo(repoId: Long): Flow<RepoEntity?> = repoDao.observeRepo(repoId)

    fun observeAllReleases(): Flow<List<ReleaseEntity>> = releaseDao.observeAllReleases()

    fun observeReleasesForRepo(repoId: Long): Flow<List<ReleaseEntity>> =
        releaseDao.observeReleasesForRepo(repoId)

    fun observeTrackedApks(): Flow<List<TrackedApkEntity>> = trackedApkDao.observeAll()

    fun observeTrackedApk(repoId: Long): Flow<TrackedApkEntity?> =
        trackedApkDao.observeForRepo(repoId)

    fun observeReadme(repoId: Long): Flow<ReadmeCacheEntity?> = readmeDao.observeReadme(repoId)

    private val assetsParseCache = ConcurrentHashMap<String, List<CachedReleaseAsset>>()

    fun parseAssets(assetsJson: String): List<CachedReleaseAsset> {
        if (assetsJson.isBlank() || assetsJson == "[]") return emptyList()
        assetsParseCache[assetsJson]?.let { return it }
        val parsed = try {
            client.assetsAdapter.fromJson(assetsJson) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        if (assetsParseCache.size >= 256) {
            assetsParseCache.clear()
        }
        assetsParseCache[assetsJson] = parsed
        return parsed
    }

    fun applyToken(token: String) {
        client.setToken(token)
    }

    suspend fun verifyToken(token: String): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Token is empty"))
        }
        if (trimmed.any { it == '\r' || it == '\n' }) {
            return@withContext Result.failure(IllegalArgumentException("Token contains invalid newline characters"))
        }
        try {
            // Use a per-request header so a failed verification never clobbers an already-active valid token.
            val response = client.api.getAuthenticatedUser(authHeader = "Bearer $trimmed")
            if (response.isSuccessful && response.body() != null) {
                val login = response.body()!!.login
                client.setToken(trimmed)
                syncMetaDao.upsert(SyncMetaEntity(KEY_TOKEN_OWNER, login, System.currentTimeMillis()))
                Result.success(login)
            } else {
                val code = response.code()
                if (code == 401) {
                    Result.failure(Exception("Invalid or expired token (HTTP 401)"))
                } else {
                    Result.failure(Exception("GitHub rejected token (HTTP $code)"))
                }
            }
        } catch (e: IOException) {
            Result.failure(Exception("Network error while verifying token: ${e.message ?: "offline"}"))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearTokenMeta() = withContext(Dispatchers.IO) {
        syncMetaDao.upsert(SyncMetaEntity(KEY_TOKEN_OWNER, "", System.currentTimeMillis()))
    }

    suspend fun getCachedRepos(): List<RepoEntity> = withContext(Dispatchers.IO) {
        repoDao.getAllRepos()
    }

    suspend fun getLatestReleaseForRepo(repoId: Long): ReleaseEntity? = withContext(Dispatchers.IO) {
        releaseDao.getLatestRelease(repoId)
    }

    suspend fun syncAll(
        forceRefresh: Boolean,
        cacheTtlMinutes: Int,
        checkOnLaunch: Boolean = false
    ): SyncOutcome = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val now = System.currentTimeMillis()
            val ttlMillis = cacheTtlMinutes.coerceAtLeast(5) * 60_000L

            // One-time cleanup for caches populated before strict has_pages classification
            val classificationVersion = syncMetaDao.get(KEY_PAGES_SCHEMA_VERSION)?.value
            val needsClassificationRefresh = classificationVersion != PAGES_SCHEMA_VERSION
            if (needsClassificationRefresh) {
                repoDao.sanitizeNonPagesUrls()
                syncMetaDao.upsert(SyncMetaEntity(KEY_REPOS_ETAG, "", now))
            }

            val existingProfile = profileDao.getProfile(GitHubClient.GITHUB_USERNAME)
            val existingRepos = repoDao.getAllRepos()

            if (!forceRefresh &&
                !checkOnLaunch &&
                !needsClassificationRefresh &&
                existingProfile != null &&
                existingRepos.isNotEmpty() &&
                now - existingProfile.lastSyncedAt < ttlMillis
            ) {
                return@withLock SyncOutcome.Success
            }

            try {
                val reposETag = if (forceRefresh || needsClassificationRefresh || existingRepos.size >= REPOS_PER_PAGE) {
                    null
                } else {
                    syncMetaDao.get(KEY_REPOS_ETAG)?.value?.takeIf { it.isNotBlank() }
                }

                // 1. Fetch profile and first page of repositories concurrently to cut cold-sync latency in half
                val cacheControl = if (forceRefresh) "no-cache" else null
                val (profileResp, reposResp) = coroutineScope {
                    val profileDeferred = async {
                        client.api.getUser(
                            username = GitHubClient.GITHUB_USERNAME,
                            eTag = if (forceRefresh) null else existingProfile?.eTag,
                            cacheControl = cacheControl
                        )
                    }
                    val reposDeferred = async {
                        client.api.getUserRepos(
                            username = GitHubClient.GITHUB_USERNAME,
                            perPage = REPOS_PER_PAGE,
                            page = 1,
                            sort = "updated",
                            type = "owner",
                            eTag = reposETag,
                            cacheControl = cacheControl
                        )
                    }
                    profileDeferred.await() to reposDeferred.await()
                }

                if (profileResp.code() == 401) {
                    return@withLock SyncOutcome.Error("GitHub token is invalid or expired (HTTP 401). Update or clear it in Settings.")
                }
                if (isRateLimitResponse(profileResp)) {
                    val reset = profileResp.headers()["X-RateLimit-Reset"]?.toLongOrNull()
                        ?: client.rateLimit.value.resetEpochSeconds
                    return@withLock SyncOutcome.RateLimited(
                        resetEpochSeconds = reset,
                        message = "GitHub API rate limit reached. Showing cached data."
                    )
                }
                if (profileResp.code() == 304 && existingProfile != null) {
                    profileDao.upsert(existingProfile.copy(lastSyncedAt = now))
                } else if (profileResp.isSuccessful && profileResp.body() != null) {
                    val dto = profileResp.body()!!
                    profileDao.upsert(
                        ProfileEntity(
                            login = dto.login.ifBlank { GitHubClient.GITHUB_USERNAME },
                            name = dto.name?.takeIf { it.isNotBlank() } ?: dto.login,
                            avatarUrl = dto.avatarUrl.orEmpty(),
                            bio = dto.bio.orEmpty(),
                            location = dto.location.orEmpty(),
                            blog = dto.blog.orEmpty(),
                            htmlUrl = dto.htmlUrl.ifBlank { GitHubClient.GITHUB_PROFILE_URL },
                            publicRepos = dto.publicRepos,
                            followers = dto.followers,
                            following = dto.following,
                            eTag = profileResp.headers()["ETag"],
                            lastSyncedAt = now
                        )
                    )
                } else {
                    return@withLock SyncOutcome.Error("Unable to load GitHub profile (HTTP ${profileResp.code()}).")
                }

                // 2. Process repositories response (conditional ETag + pagination when >100 repos)
                var changedRepoIds: Set<Long> = emptySet()
                var reposToVerifyPages: List<RepoEntity> = emptyList()
                val lastPagesVerify = syncMetaDao.get(KEY_PAGES_VERIFIED_AT)?.value?.toLongOrNull() ?: 0L
                val pagesVerifyExpired = (now - lastPagesVerify) > PAGES_VERIFY_TTL_MS
                if (reposResp.code() == 401) {
                    return@withLock SyncOutcome.Error("GitHub token is invalid or expired (HTTP 401). Update or clear it in Settings.")
                }
                if (isRateLimitResponse(reposResp)) {
                    val reset = reposResp.headers()["X-RateLimit-Reset"]?.toLongOrNull()
                        ?: client.rateLimit.value.resetEpochSeconds
                    return@withLock SyncOutcome.RateLimited(
                        resetEpochSeconds = reset,
                        message = "GitHub API rate limit reached while refreshing repositories."
                    )
                }
                if (reposResp.isSuccessful && reposResp.body() != null) {
                    val allDtos = reposResp.body()!!.toMutableList()
                    var nextPage = 2
                    var hasMore = hasNextPage(reposResp.headers()["Link"], allDtos.size, REPOS_PER_PAGE)
                    while (hasMore && nextPage <= MAX_REPO_PAGES) {
                        val pageResp = client.api.getUserRepos(
                            username = GitHubClient.GITHUB_USERNAME,
                            perPage = REPOS_PER_PAGE,
                            page = nextPage,
                            sort = "updated",
                            type = "owner",
                            eTag = null,
                            cacheControl = cacheControl
                        )
                        if (isRateLimitResponse(pageResp)) {
                            val reset = pageResp.headers()["X-RateLimit-Reset"]?.toLongOrNull()
                                ?: client.rateLimit.value.resetEpochSeconds
                            return@withLock SyncOutcome.RateLimited(
                                resetEpochSeconds = reset,
                                message = "GitHub API rate limit reached while loading page $nextPage."
                            )
                        }
                        if (!pageResp.isSuccessful || pageResp.body() == null) {
                            return@withLock SyncOutcome.Error("Unable to load repositories page $nextPage (HTTP ${pageResp.code()}).")
                        }
                        val pageBody = pageResp.body()!!
                        allDtos.addAll(pageBody)
                        hasMore = hasNextPage(pageResp.headers()["Link"], pageBody.size, REPOS_PER_PAGE)
                        nextPage++
                    }

                    val existingById = existingRepos.associateBy { it.id }
                    val mapped = allDtos.distinctBy { it.id }.map { dto ->
                        val old = existingById[dto.id]
                        RepoEntity(
                            id = dto.id,
                            name = dto.name,
                            fullName = dto.fullName,
                            description = dto.description.orEmpty(),
                            language = dto.language,
                            topicsCsv = dto.topics.orEmpty().joinToString(","),
                            stargazersCount = dto.stargazersCount,
                            forksCount = dto.forksCount,
                            openIssuesCount = dto.openIssuesCount,
                            sizeKb = dto.size,
                            licenseName = dto.license?.spdxId ?: dto.license?.name,
                            defaultBranch = dto.defaultBranch,
                            htmlUrl = dto.htmlUrl,
                            homepage = dto.homepage.orEmpty().trim(),
                            hasPages = dto.hasPages || dto.name.equals(
                                "${GitHubClient.GITHUB_USERNAME}.github.io",
                                ignoreCase = true
                            ),
                            pagesUrl = resolvePagesUrl(dto),
                            isFork = dto.fork,
                            isArchived = dto.archived,
                            pushedAt = dto.pushedAt.orEmpty(),
                            updatedAt = dto.updatedAt.orEmpty(),
                            createdAt = dto.createdAt.orEmpty(),
                            isPinned = old?.isPinned ?: false,
                            lastLaunchedAt = old?.lastLaunchedAt ?: 0L,
                            latestReleaseTag = old?.latestReleaseTag,
                            hasApkAsset = old?.hasApkAsset ?: false,
                            lastSyncedAt = now
                        )
                    }
                    changedRepoIds = mapped
                        .filter { item ->
                            val old = existingById[item.id]
                            old == null || old.pushedAt != item.pushedAt || old.updatedAt != item.updatedAt
                        }
                        .map { it.id }
                        .toSet()

                    // Decide which Pages URLs actually need probing AFTER releases are checked so
                    // external github.io probes never delay app update detection on Home refresh.
                    reposToVerifyPages = if (needsClassificationRefresh || pagesVerifyExpired) {
                        mapped.filter { it.isWebApp }
                    } else {
                        mapped.filter { item ->
                            val old = existingById[item.id]
                            item.isWebApp && (old == null || !oldHomepageSame(old, item))
                        }
                    }

                    // Re-read fresh DB state inside transaction so pin/launch/release updates
                    // are never overwritten by stale snapshots.
                    db.withTransaction {
                        val freshById = repoDao.getAllRepos().associateBy { it.id }
                        val merged = mapped.map { item ->
                            val fresh = freshById[item.id]
                            if (fresh != null) {
                                // Preserve a previously-verified unreachable Pages flag until re-probed
                                // (unless the repo's homepage/hasPages changed or verification TTL expired).
                                val shouldKeepFreshPages = !needsClassificationRefresh &&
                                    !pagesVerifyExpired &&
                                    item.hasPages &&
                                    !fresh.hasPages &&
                                    oldHomepageSame(existingById[item.id], item)
                                item.copy(
                                    hasPages = if (shouldKeepFreshPages) false else item.hasPages,
                                    pagesUrl = if (shouldKeepFreshPages) null else item.pagesUrl,
                                    isPinned = fresh.isPinned,
                                    lastLaunchedAt = fresh.lastLaunchedAt,
                                    latestReleaseTag = fresh.latestReleaseTag,
                                    hasApkAsset = fresh.hasApkAsset
                                )
                            } else {
                                item
                            }
                        }
                        repoDao.upsertAll(merged)
                        if (merged.isNotEmpty()) {
                            repoDao.deleteNotIn(merged.map { it.id })
                        }
                        val firstPageEtag = if (nextPage == 2 && allDtos.size < REPOS_PER_PAGE) {
                            reposResp.headers()["ETag"].orEmpty()
                        } else {
                            ""
                        }
                        syncMetaDao.upsert(SyncMetaEntity(KEY_REPOS_ETAG, firstPageEtag, now))
                        syncMetaDao.upsert(SyncMetaEntity(KEY_PAGES_SCHEMA_VERSION, PAGES_SCHEMA_VERSION, now))
                        syncMetaDao.upsert(SyncMetaEntity(KEY_LAST_SYNC, now.toString(), now))
                    }
                } else if (reposResp.code() == 304) {
                    if (needsClassificationRefresh && existingRepos.isNotEmpty()) {
                        reposToVerifyPages = existingRepos.filter { it.isWebApp }
                    }
                } else {
                    return@withLock SyncOutcome.Error("Unable to load repositories (HTTP ${reposResp.code()}).")
                }

                // 3. Check releases immediately before optional Pages URL probes
                val releaseOutcome = syncReleasesSmartUnlocked(
                    scanMode = if (forceRefresh) ReleaseScanMode.FORCE_REFRESH else ReleaseScanMode.SMART,
                    changedRepoIds = changedRepoIds
                )

                // 4. Probe GitHub Pages URLs only when new/changed/expired, without delaying update detection
                if (reposToVerifyPages.isNotEmpty()) {
                    val verified = verifyCandidatePages(reposToVerifyPages)
                    db.withTransaction {
                        verified.forEachIndexed { idx, updated ->
                            val original = reposToVerifyPages[idx]
                            if (updated.hasPages != original.hasPages || updated.pagesUrl != original.pagesUrl) {
                                repoDao.updatePagesStatus(updated.id, updated.hasPages, updated.pagesUrl)
                            }
                        }
                        if (needsClassificationRefresh || pagesVerifyExpired) {
                            syncMetaDao.upsert(SyncMetaEntity(KEY_PAGES_SCHEMA_VERSION, PAGES_SCHEMA_VERSION, now))
                            syncMetaDao.upsert(SyncMetaEntity(KEY_PAGES_VERIFIED_AT, now.toString(), now))
                        }
                    }
                } else if (needsClassificationRefresh || pagesVerifyExpired) {
                    syncMetaDao.upsert(SyncMetaEntity(KEY_PAGES_SCHEMA_VERSION, PAGES_SCHEMA_VERSION, now))
                    syncMetaDao.upsert(SyncMetaEntity(KEY_PAGES_VERIFIED_AT, now.toString(), now))
                }

                releaseOutcome
            } catch (e: IOException) {
                SyncOutcome.Offline(
                    if (existingRepos.isEmpty()) {
                        "No internet connection. Connect to fetch DoctorLestrange repositories."
                    } else {
                        "Offline mode · Showing cached snapshot."
                    }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                SyncOutcome.Error(e.message ?: "Unable to sync with GitHub.")
            }
        }
    }

    suspend fun syncReleasesSmart(forceAll: Boolean): SyncOutcome = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            syncReleasesSmartUnlocked(
                scanMode = if (forceAll) ReleaseScanMode.FORCE_ALL else ReleaseScanMode.SMART
            )
        }
    }

    private suspend fun syncReleasesSmartUnlocked(
        scanMode: ReleaseScanMode,
        changedRepoIds: Set<Long> = emptySet()
    ): SyncOutcome {
        val allRepos = repoDao.getAllRepos().filterNot { it.isFork }
        if (allRepos.isEmpty()) return SyncOutcome.Success

        val limitState = client.rateLimit.value
        val isAuthenticated = limitState.isAuthenticated || limitState.limit > 100
        val now = System.currentTimeMillis()
        // Always load fetch timestamps so tie-breaking rotates oldest-checked repos first under tight quota.
        val lastFetchedByRepo = releaseDao.getLatestFetchedTimes().associate { it.repoId to it.lastFetchedAt }

        val eligibleCandidates = selectReleaseCandidates(
            allRepos = allRepos,
            lastFetchedByRepo = lastFetchedByRepo,
            changedRepoIds = changedRepoIds,
            now = now,
            scanMode = scanMode,
            isAuthenticated = isAuthenticated,
            budget = allRepos.size
        )
        if (eligibleCandidates.isEmpty()) return SyncOutcome.Success

        val budget = if (isAuthenticated) {
            eligibleCandidates.size
        } else {
            val safeRemaining = (limitState.remaining - UNAUTH_QUOTA_RESERVE).coerceAtLeast(0)
            when (scanMode) {
                ReleaseScanMode.FORCE_ALL,
                ReleaseScanMode.FORCE_REFRESH -> safeRemaining.coerceAtMost(eligibleCandidates.size)
                ReleaseScanMode.SMART -> {
                    val urgentCount = eligibleCandidates.count { it.id in changedRepoIds || it.hasApkAsset }
                    safeRemaining.coerceAtMost(maxOf(10, urgentCount)).coerceAtMost(eligibleCandidates.size)
                }
            }
        }
        if (budget <= 0) {
            return SyncOutcome.RateLimited(
                resetEpochSeconds = limitState.resetEpochSeconds,
                message = "Low GitHub API quota remaining. Add an optional token in Settings to scan all releases."
            )
        }

        val candidates = eligibleCandidates.take(budget)
        val skippedUrgent = eligibleCandidates
            .drop(budget)
            .any { it.hasApkAsset || it.id in changedRepoIds }
        val cacheControl = if (scanMode != ReleaseScanMode.SMART) "no-cache" else null

        // Lower concurrency (2) avoids GitHub secondary rate-limit bursts and mobile socket drops
        // while batching Room writes into one transaction.
        val semaphore = Semaphore(2)
        val hitRateLimitReset = AtomicLong(-1L)
        val failedCount = AtomicInteger(0)
        val firstFailure = AtomicReference<SyncOutcome?>(null)
        val fetchedUpdates = coroutineScope {
            candidates.map { repo ->
                async {
                    semaphore.withPermit {
                        if (hitRateLimitReset.get() >= 0L) return@withPermit null
                        if (!isAuthenticated && client.rateLimit.value.remaining <= 2 && client.rateLimit.value.lastUpdatedAt > 0L) {
                            hitRateLimitReset.compareAndSet(-1L, client.rateLimit.value.resetEpochSeconds.coerceAtLeast(0L))
                            return@withPermit null
                        }
                        val (result, prepared) = fetchReleasesPrepared(repo, cacheControl = cacheControl)
                        when (result) {
                            is SyncOutcome.RateLimited -> {
                                hitRateLimitReset.compareAndSet(-1L, result.resetEpochSeconds.coerceAtLeast(0L))
                            }
                            is SyncOutcome.Offline,
                            is SyncOutcome.Error -> {
                                failedCount.incrementAndGet()
                                firstFailure.compareAndSet(null, result)
                            }
                            SyncOutcome.Success -> Unit
                        }
                        prepared
                    }
                }
            }.awaitAll().filterNotNull()
        }

        if (fetchedUpdates.isNotEmpty()) {
            db.withTransaction {
                for (update in fetchedUpdates) {
                    applyPreparedReleases(update)
                }
            }
        }

        val limitedReset = hitRateLimitReset.get()
        return when {
            limitedReset >= 0L -> SyncOutcome.RateLimited(
                resetEpochSeconds = limitedReset,
                message = "Rate limit reached during release scan. Cached releases preserved."
            )
            skippedUrgent -> SyncOutcome.RateLimited(
                resetEpochSeconds = limitState.resetEpochSeconds,
                message = "Low GitHub API quota — some app repos were skipped. Add an optional token in Settings to check all apps."
            )
            failedCount.get() > 0 -> firstFailure.get() ?: SyncOutcome.Error(
                "Some releases could not be refreshed. Pull to retry."
            )
            else -> SyncOutcome.Success
        }
    }

    suspend fun fetchReleasesForRepo(repo: RepoEntity): SyncOutcome = withContext(Dispatchers.IO) {
        val (outcome, prepared) = fetchReleasesPrepared(repo, cacheControl = "no-cache")
        if (prepared != null) {
            db.withTransaction {
                applyPreparedReleases(prepared)
            }
        }
        outcome
    }

    private data class PreparedReleases(
        val repo: RepoEntity,
        val entities: List<ReleaseEntity>,
        val latestTag: String?,
        val hasApk: Boolean
    )

    private suspend fun fetchReleasesPrepared(
        repo: RepoEntity,
        cacheControl: String? = null
    ): Pair<SyncOutcome, PreparedReleases?> {
        for (attempt in 0..1) {
            try {
                val resp = client.api.getReleases(
                    owner = GitHubClient.GITHUB_USERNAME,
                    repo = repo.name,
                    perPage = 10,
                    cacheControl = cacheControl
                )
                if (resp.code() == 401) {
                    return SyncOutcome.Error("GitHub token is invalid or expired (HTTP 401).") to null
                }
                if (isRateLimitResponse(resp)) {
                    val reset = resp.headers()["X-RateLimit-Reset"]?.toLongOrNull()
                        ?: client.rateLimit.value.resetEpochSeconds
                    return SyncOutcome.RateLimited(reset, "GitHub API rate limit reached.") to null
                }
                if (resp.isSuccessful && resp.body() != null) {
                    val now = System.currentTimeMillis()
                    val published = resp.body()!!.filterNot { it.draft }
                    return SyncOutcome.Success to prepareReleases(repo, published, now)
                }
                if (attempt == 0 && resp.code() in TRANSIENT_HTTP_CODES) {
                    delay(350L)
                    continue
                }
                return SyncOutcome.Error("Could not load releases for ${repo.name} (HTTP ${resp.code()}).") to null
            } catch (e: IOException) {
                if (attempt == 0) {
                    delay(350L)
                    continue
                }
                return SyncOutcome.Offline("Offline · Unable to check releases.") to null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                return SyncOutcome.Error(e.message ?: "Could not load releases for ${repo.name}.") to null
            }
        }
        return SyncOutcome.Error("Could not load releases for ${repo.name}.") to null
    }

    private fun prepareReleases(repo: RepoEntity, dtos: List<GitHubReleaseDto>, now: Long): PreparedReleases {
        if (dtos.isEmpty()) {
            return PreparedReleases(repo = repo, entities = emptyList(), latestTag = null, hasApk = false)
        }
        val paired = dtos.map { dto ->
            val assets = dto.assets.map { a ->
                CachedReleaseAsset(
                    id = a.id,
                    name = a.name,
                    contentType = a.contentType.orEmpty(),
                    size = a.size,
                    downloadUrl = a.browserDownloadUrl,
                    downloadCount = a.downloadCount,
                    digest = a.digest
                )
            }
            val assetsJson = client.assetsAdapter.toJson(assets)
            if (assetsParseCache.size < 256 && assets.isNotEmpty()) {
                assetsParseCache[assetsJson] = assets
            }
            val entity = ReleaseEntity(
                id = dto.id,
                repoId = repo.id,
                tagName = dto.tagName,
                name = dto.name?.takeIf { it.isNotBlank() } ?: dto.tagName,
                body = dto.body.orEmpty(),
                publishedAt = dto.publishedAt.orEmpty(),
                isPrerelease = dto.prerelease,
                htmlUrl = dto.htmlUrl,
                assetsJson = assetsJson,
                fetchedAt = now
            )
            entity to assets.any { it.isApk }
        }
        // Prefer latest non-prerelease with APK, otherwise latest release overall (no JSON re-parse)
        val latestPreferred = paired.firstOrNull { !it.first.isPrerelease && it.second }?.first
            ?: paired.firstOrNull { !it.first.isPrerelease }?.first
            ?: paired.first().first
        val hasApk = paired.any { it.second }
        return PreparedReleases(
            repo = repo,
            entities = paired.map { it.first },
            latestTag = latestPreferred.tagName,
            hasApk = hasApk
        )
    }

    private suspend fun applyPreparedReleases(update: PreparedReleases) {
        releaseDao.deleteForRepo(update.repo.id)
        if (update.entities.isNotEmpty()) {
            releaseDao.upsertAll(update.entities)
        }
        val current = repoDao.getRepo(update.repo.id)
        if (current != null && (current.latestReleaseTag != update.latestTag || current.hasApkAsset != update.hasApk)) {
            repoDao.updateReleaseSummary(update.repo.id, update.latestTag, update.hasApk)
        }
    }

    suspend fun fetchReadme(repo: RepoEntity, force: Boolean = false): Result<String> =
        withContext(Dispatchers.IO) {
            val cached = readmeDao.getReadme(repo.id)
            val now = System.currentTimeMillis()
            if (!force && cached != null && (now - cached.fetchedAt) < 60 * 60_000L) {
                return@withContext Result.success(cached.contentMarkdown)
            }
            try {
                val resp = client.api.getReadme(
                    owner = GitHubClient.GITHUB_USERNAME,
                    repo = repo.name,
                    eTag = if (force) null else cached?.eTag
                )
                if (resp.code() == 304 && cached != null) {
                    readmeDao.upsert(cached.copy(fetchedAt = now))
                    return@withContext Result.success(cached.contentMarkdown)
                }
                if (resp.code() == 404) {
                    readmeDao.upsert(
                        ReadmeCacheEntity(
                            repoId = repo.id,
                            contentMarkdown = "",
                            eTag = resp.headers()["ETag"],
                            fetchedAt = now
                        )
                    )
                    return@withContext Result.success("")
                }
                if (resp.code() == 401) {
                    return@withContext if (cached != null) {
                        Result.success(cached.contentMarkdown)
                    } else {
                        Result.failure(Exception("GitHub token is invalid or expired (HTTP 401)."))
                    }
                }
                if (isRateLimitResponse(resp)) {
                    return@withContext if (cached != null) {
                        Result.success(cached.contentMarkdown)
                    } else {
                        Result.failure(Exception("Rate limit reached while loading README."))
                    }
                }
                if (resp.isSuccessful && resp.body() != null) {
                    val dto = resp.body()!!
                    val raw = dto.content.orEmpty()
                    val decoded = if (dto.encoding.equals("base64", ignoreCase = true)) {
                        try {
                            String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8)
                        } catch (_: Exception) {
                            raw
                        }
                    } else {
                        raw
                    }
                    readmeDao.upsert(
                        ReadmeCacheEntity(
                            repoId = repo.id,
                            contentMarkdown = decoded,
                            eTag = resp.headers()["ETag"],
                            fetchedAt = now
                        )
                    )
                    Result.success(decoded)
                } else {
                    if (cached != null) Result.success(cached.contentMarkdown)
                    else Result.failure(Exception("Could not load README (HTTP ${resp.code()})"))
                }
            } catch (e: IOException) {
                if (cached != null) Result.success(cached.contentMarkdown)
                else Result.failure(Exception("Offline · README unavailable."))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cached != null) Result.success(cached.contentMarkdown)
                else Result.failure(e)
            }
        }

    suspend fun setPinned(repoId: Long, pinned: Boolean) = withContext(Dispatchers.IO) {
        repoDao.setPinned(repoId, pinned)
    }

    suspend fun recordLaunch(repoId: Long) = withContext(Dispatchers.IO) {
        repoDao.updateLastLaunched(repoId, System.currentTimeMillis())
    }

    suspend fun clearAllCaches() = withContext(Dispatchers.IO) {
        assetsParseCache.clear()
        profileDao.clearAll()
        repoDao.clearAll()
        releaseDao.clearAll()
        readmeDao.clearAll()
        syncMetaDao.clearAll()
    }

    private fun resolvePagesUrl(dto: GitHubRepoDto): String? {
        val userSiteName = "${GitHubClient.GITHUB_USERNAME}.github.io"
        if (dto.name.equals(userSiteName, ignoreCase = true)) {
            return GitHubClient.PORTFOLIO_URL
        }
        // Only treat a repository as a GitHub Pages web app when GitHub reports has_pages == true.
        // External homepage URLs must NOT reclassify non-Pages repositories as web apps.
        if (!dto.hasPages) {
            return null
        }

        val repoPagesUrl = "https://${GitHubClient.GITHUB_USERNAME.lowercase()}.github.io/${dto.name}/"
        val homepage = dto.homepage?.trim().orEmpty()
        if (homepage.startsWith("https://", ignoreCase = true) && homepage.none { it == '\r' || it == '\n' }) {
            val uri = runCatching { java.net.URI(homepage) }.getOrNull()
            val host = uri?.host?.lowercase().orEmpty()
            val path = uri?.path?.lowercase()?.trim('/').orEmpty()
            val isGitHubHost = host == "github.com" || host.endsWith(".github.com")
            val isUserGitHubIo = host == userSiteName.lowercase()
            if (host.isNotBlank() && uri?.userInfo == null && !isGitHubHost) {
                val nameLower = dto.name.lowercase()
                if (!isUserGitHubIo || path == nameLower || path.startsWith("$nameLower/")) {
                    return homepage
                }
            }
        }
        return repoPagesUrl
    }

    private suspend fun verifyCandidatePages(repos: List<RepoEntity>): List<RepoEntity> =
        coroutineScope {
            val semaphore = Semaphore(6)
            repos.map { repo ->
                val candidateUrl = repo.pagesUrl
                if (!repo.isWebApp || candidateUrl.isNullOrBlank()) {
                    async { repo }
                } else {
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            // Only drop the Pages classification when the host explicitly reports 404/410.
                            // Transient network failures preserve the existing value so offline users keep working apps.
                            when (probePagesUrlReachable(candidateUrl)) {
                                false -> repo.copy(hasPages = false, pagesUrl = null)
                                else -> repo
                            }
                        }
                    }
                }
            }.awaitAll()
        }

    private fun probePagesUrlReachable(url: String): Boolean? {
        return try {
            val headReq = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", GitHubClient.USER_AGENT)
                .build()
            pagesProbeClient.newCall(headReq).execute().use { resp ->
                when (resp.code) {
                    in 200..399 -> true
                    404, 410 -> false
                    405, 501 -> probeWithGet(url)
                    else -> null
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun probeWithGet(url: String): Boolean? {
        return try {
            val getReq = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", GitHubClient.USER_AGENT)
                .build()
            pagesProbeClient.newCall(getReq).execute().use { resp ->
                when (resp.code) {
                    in 200..399 -> true
                    404, 410 -> false
                    else -> null
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun outcomeToBanner(outcome: SyncOutcome): SyncBannerState = when (outcome) {
        SyncOutcome.Success -> SyncBannerState.None
        is SyncOutcome.RateLimited -> SyncBannerState.RateLimited(outcome.resetEpochSeconds, outcome.message)
        is SyncOutcome.Offline -> SyncBannerState.Offline(outcome.message)
        is SyncOutcome.Error -> SyncBannerState.Error(outcome.message)
    }

    companion object {
        private const val REPOS_PER_PAGE = 100
        private const val MAX_REPO_PAGES = 5
        private const val KEY_REPOS_ETAG = "repos_etag"
        private const val KEY_LAST_SYNC = "last_sync_at"
        private const val KEY_TOKEN_OWNER = "token_owner"
        private const val KEY_PAGES_SCHEMA_VERSION = "pages_schema_version"
        private const val KEY_PAGES_VERIFIED_AT = "pages_verified_at"
        private const val PAGES_SCHEMA_VERSION = "v3_verified_live_pages"
        private const val PAGES_VERIFY_TTL_MS = 6 * 60 * 60_000L
        private const val UNAUTH_QUOTA_RESERVE = 4
        private val TRANSIENT_HTTP_CODES = setOf(500, 502, 503, 504)
        internal const val RELEASE_STALE_MS = 60 * 60_000L
        private const val SMALL_ACCOUNT_FORCE_ALL_LIMIT = 15

        private fun oldHomepageSame(old: RepoEntity?, current: RepoEntity): Boolean =
            old != null && old.homepage == current.homepage && old.pagesUrl == current.pagesUrl

        internal fun isLikelyAppRepo(repo: RepoEntity): Boolean {
            if (repo.hasApkAsset) return true
            val nameLower = repo.name.lowercase()
            val descLower = repo.description.lowercase()
            if (nameLower.contains("android") || descLower.contains("android") || descLower.contains("apk")) return true
            if (repo.language.equals("Kotlin", true) || repo.language.equals("Java", true)) return true
            return repo.topics.any {
                it.contains("android", true) || it.contains("app", true) || it.contains("apk", true)
            }
        }

        private fun repoReleasePriorityScore(repo: RepoEntity, changedRepoIds: Set<Long>): Int {
            val nameLower = repo.name.lowercase()
            val descLower = repo.description.lowercase()
            var score = 0
            if (repo.hasApkAsset) score += 100
            if (repo.id in changedRepoIds) score += 100
            if (nameLower.contains("android") || descLower.contains("android") || descLower.contains("apk")) score += 80
            if (repo.language.equals("Kotlin", true) || repo.language.equals("Java", true)) score += 60
            if (repo.topics.any { it.contains("android", true) || it.contains("app", true) || it.contains("apk", true) }) score += 50
            if (repo.language.equals("Rust", true)) score += 30
            if (!repo.latestReleaseTag.isNullOrBlank()) score += 20
            return score
        }

        internal fun selectReleaseCandidates(
            allRepos: List<RepoEntity>,
            lastFetchedByRepo: Map<Long, Long>,
            changedRepoIds: Set<Long>,
            now: Long,
            scanMode: ReleaseScanMode,
            isAuthenticated: Boolean,
            budget: Int,
            staleThresholdMs: Long = RELEASE_STALE_MS
        ): List<RepoEntity> {
            if (allRepos.isEmpty() || budget <= 0) return emptyList()

            val prioritized = allRepos.sortedWith(
                compareByDescending<RepoEntity> { repoReleasePriorityScore(it, changedRepoIds) }
                    .thenBy { lastFetchedByRepo[it.id] ?: 0L }
                    .thenByDescending { it.pushedAt }
            )

            val bypassCacheForAll = when (scanMode) {
                ReleaseScanMode.FORCE_ALL -> true
                ReleaseScanMode.FORCE_REFRESH -> isAuthenticated || allRepos.size <= SMALL_ACCOUNT_FORCE_ALL_LIMIT
                ReleaseScanMode.SMART -> false
            }

            val eligible = if (bypassCacheForAll) {
                prioritized
            } else {
                prioritized.filter { repo ->
                    if (repo.id in changedRepoIds) return@filter true
                    if (scanMode == ReleaseScanMode.FORCE_REFRESH && isLikelyAppRepo(repo)) return@filter true
                    val lastFetched = lastFetchedByRepo[repo.id]
                    lastFetched == null || (now - lastFetched) > staleThresholdMs
                }
            }
            return eligible.take(budget)
        }

        internal fun isRateLimitResponse(
            code: Int,
            remainingHeader: String?,
            retryAfterHeader: String?
        ): Boolean {
            return code == 429 || (code == 403 && (remainingHeader == "0" || !retryAfterHeader.isNullOrBlank()))
        }

        private fun isRateLimitResponse(response: retrofit2.Response<*>): Boolean {
            return isRateLimitResponse(
                code = response.code(),
                remainingHeader = response.headers()["X-RateLimit-Remaining"],
                retryAfterHeader = response.headers()["Retry-After"]
            )
        }

        internal fun hasNextPage(linkHeader: String?, pageSize: Int, perPage: Int): Boolean {
            if (!linkHeader.isNullOrBlank()) {
                return linkHeader.contains("""rel="next"""")
            }
            return pageSize >= perPage
        }
    }
}
