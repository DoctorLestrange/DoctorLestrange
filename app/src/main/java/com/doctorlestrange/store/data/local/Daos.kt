package com.doctorlestrange.store.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM github_profile WHERE login = :login LIMIT 1")
    fun observeProfile(login: String): Flow<ProfileEntity?>

    @Query("SELECT * FROM github_profile WHERE login = :login LIMIT 1")
    suspend fun getProfile(login: String): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM github_profile")
    suspend fun clearAll()
}

@Dao
interface RepoDao {
    @Query("SELECT * FROM repositories ORDER BY pushedAt DESC")
    fun observeAllRepos(): Flow<List<RepoEntity>>

    @Query("SELECT * FROM repositories WHERE id = :repoId LIMIT 1")
    fun observeRepo(repoId: Long): Flow<RepoEntity?>

    @Query("SELECT * FROM repositories")
    suspend fun getAllRepos(): List<RepoEntity>

    @Query("SELECT * FROM repositories WHERE id = :repoId LIMIT 1")
    suspend fun getRepo(repoId: Long): RepoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(repos: List<RepoEntity>)

    @Query("UPDATE repositories SET isPinned = :pinned WHERE id = :repoId")
    suspend fun setPinned(repoId: Long, pinned: Boolean)

    @Query("UPDATE repositories SET lastLaunchedAt = :timestamp WHERE id = :repoId")
    suspend fun updateLastLaunched(repoId: Long, timestamp: Long)

    @Query("UPDATE repositories SET latestReleaseTag = :tag, hasApkAsset = :hasApk WHERE id = :repoId")
    suspend fun updateReleaseSummary(repoId: Long, tag: String?, hasApk: Boolean)

    @Query("UPDATE repositories SET pagesUrl = NULL WHERE hasPages = 0 AND pagesUrl IS NOT NULL")
    suspend fun sanitizeNonPagesUrls()

    @Query("UPDATE repositories SET hasPages = :hasPages, pagesUrl = :pagesUrl WHERE id = :repoId")
    suspend fun updatePagesStatus(repoId: Long, hasPages: Boolean, pagesUrl: String?)

    @Query("DELETE FROM repositories WHERE id NOT IN (:validIds)")
    suspend fun deleteNotIn(validIds: List<Long>)

    @Query("DELETE FROM repositories")
    suspend fun clearAll()
}

data class RepoReleaseFetchTime(
    val repoId: Long,
    val lastFetchedAt: Long
)

@Dao
interface ReleaseDao {
    @Query("SELECT * FROM releases ORDER BY publishedAt DESC")
    fun observeAllReleases(): Flow<List<ReleaseEntity>>

    @Query("SELECT * FROM releases WHERE repoId = :repoId ORDER BY publishedAt DESC")
    fun observeReleasesForRepo(repoId: Long): Flow<List<ReleaseEntity>>

    @Query("SELECT * FROM releases WHERE repoId = :repoId ORDER BY publishedAt DESC LIMIT 1")
    suspend fun getLatestRelease(repoId: Long): ReleaseEntity?

    @Query("SELECT repoId, MAX(fetchedAt) AS lastFetchedAt FROM releases GROUP BY repoId")
    suspend fun getLatestFetchedTimes(): List<RepoReleaseFetchTime>

    @Query("SELECT * FROM releases WHERE repoId = :repoId ORDER BY publishedAt DESC")
    suspend fun getReleasesForRepo(repoId: Long): List<ReleaseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(releases: List<ReleaseEntity>)

    @Query("DELETE FROM releases WHERE repoId = :repoId")
    suspend fun deleteForRepo(repoId: Long)

    @Query("DELETE FROM releases")
    suspend fun clearAll()
}

@Dao
interface TrackedApkDao {
    @Query("SELECT * FROM tracked_apks")
    fun observeAll(): Flow<List<TrackedApkEntity>>

    @Query("SELECT * FROM tracked_apks WHERE repoId = :repoId LIMIT 1")
    fun observeForRepo(repoId: Long): Flow<TrackedApkEntity?>

    @Query("SELECT * FROM tracked_apks")
    suspend fun getAll(): List<TrackedApkEntity>

    @Query("SELECT * FROM tracked_apks WHERE repoId = :repoId LIMIT 1")
    suspend fun getForRepo(repoId: Long): TrackedApkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackedApkEntity)

    @Query("DELETE FROM tracked_apks WHERE repoId = :repoId")
    suspend fun deleteForRepo(repoId: Long)

    @Query("UPDATE tracked_apks SET downloadedApkPath = NULL, downloadedReleaseTag = NULL, downloadedAssetName = NULL, downloadedVersionName = NULL, downloadedFileSize = 0, downloadedSha256 = NULL, downloadedHashStatus = NULL, downloadedHashSource = NULL")
    suspend fun clearDownloadedPaths()
}

@Dao
interface ReadmeDao {
    @Query("SELECT * FROM readme_cache WHERE repoId = :repoId LIMIT 1")
    fun observeReadme(repoId: Long): Flow<ReadmeCacheEntity?>

    @Query("SELECT * FROM readme_cache WHERE repoId = :repoId LIMIT 1")
    suspend fun getReadme(repoId: Long): ReadmeCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(readme: ReadmeCacheEntity)

    @Query("DELETE FROM readme_cache")
    suspend fun clearAll()
}

@Dao
interface SyncMetaDao {
    @Query("SELECT * FROM sync_meta WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): SyncMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SyncMetaEntity)

    @Query("DELETE FROM sync_meta")
    suspend fun clearAll()
}
