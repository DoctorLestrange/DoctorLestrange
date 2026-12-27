package com.doctorlestrange.store.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "github_profile")
data class ProfileEntity(
    @PrimaryKey val login: String,
    val name: String,
    val avatarUrl: String,
    val bio: String,
    val location: String,
    val blog: String,
    val htmlUrl: String,
    val publicRepos: Int,
    val followers: Int,
    val following: Int,
    val eTag: String? = null,
    val lastSyncedAt: Long = 0L
)

@Entity(tableName = "repositories")
data class RepoEntity(
    @PrimaryKey val id: Long,
    val name: String,
    val fullName: String,
    val description: String,
    val language: String?,
    val topicsCsv: String,
    val stargazersCount: Int,
    val forksCount: Int,
    val openIssuesCount: Int,
    val sizeKb: Int,
    val licenseName: String?,
    val defaultBranch: String,
    val htmlUrl: String,
    val homepage: String,
    val hasPages: Boolean,
    val pagesUrl: String?,
    val isFork: Boolean,
    val isArchived: Boolean,
    val pushedAt: String,
    val updatedAt: String,
    val createdAt: String,
    val isPinned: Boolean = false,
    val lastLaunchedAt: Long = 0L,
    val latestReleaseTag: String? = null,
    val hasApkAsset: Boolean = false,
    val lastSyncedAt: Long = 0L
) {
    val topics: List<String>
        get() = if (topicsCsv.isBlank()) emptyList() else topicsCsv.split(",").filter { it.isNotBlank() }

    /** Strictly true only when GitHub confirms Pages is enabled for this repo and a URL is resolved. */
    val isWebApp: Boolean
        get() = hasPages && !pagesUrl.isNullOrBlank()
}

@Immutable
@Entity(
    tableName = "releases",
    indices = [Index(value = ["repoId"])]
)
data class ReleaseEntity(
    @PrimaryKey val id: Long,
    val repoId: Long,
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val isPrerelease: Boolean,
    val htmlUrl: String,
    val assetsJson: String,
    val fetchedAt: Long = 0L
)

@Entity(tableName = "tracked_apks")
data class TrackedApkEntity(
    @PrimaryKey val repoId: Long,
    val packageName: String? = null,
    val installedVersionName: String? = null,
    val installedVersionCode: Long = -1L,
    val downloadedApkPath: String? = null,
    val downloadedReleaseTag: String? = null,
    val downloadedAssetName: String? = null,
    val downloadedVersionName: String? = null,
    val downloadedFileSize: Long = 0L,
    val downloadedSha256: String? = null,
    val downloadedHashStatus: String? = null,
    val downloadedHashSource: String? = null,
    val updatedAt: Long = 0L
)

@Entity(tableName = "readme_cache")
data class ReadmeCacheEntity(
    @PrimaryKey val repoId: Long,
    val contentMarkdown: String,
    val eTag: String? = null,
    val fetchedAt: Long = 0L
)

@Entity(tableName = "sync_meta")
data class SyncMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long = 0L
)
