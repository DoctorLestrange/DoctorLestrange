package com.doctorlestrange.store.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GitHubUserDto(
    val login: String = "",
    val name: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    val bio: String? = null,
    val location: String? = null,
    val blog: String? = null,
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "public_repos") val publicRepos: Int = 0,
    val followers: Int = 0,
    val following: Int = 0
)

@JsonClass(generateAdapter = true)
data class GitHubLicenseDto(
    val key: String? = null,
    val name: String? = null,
    @Json(name = "spdx_id") val spdxId: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubRepoDto(
    val id: Long,
    val name: String,
    @Json(name = "full_name") val fullName: String,
    val description: String? = null,
    val language: String? = null,
    val topics: List<String>? = null,
    @Json(name = "stargazers_count") val stargazersCount: Int = 0,
    @Json(name = "forks_count") val forksCount: Int = 0,
    @Json(name = "open_issues_count") val openIssuesCount: Int = 0,
    val size: Int = 0,
    val license: GitHubLicenseDto? = null,
    @Json(name = "default_branch") val defaultBranch: String = "main",
    @Json(name = "html_url") val htmlUrl: String,
    val homepage: String? = null,
    @Json(name = "has_pages") val hasPages: Boolean = false,
    val fork: Boolean = false,
    val archived: Boolean = false,
    @Json(name = "pushed_at") val pushedAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseAssetDto(
    val id: Long,
    val name: String,
    @Json(name = "content_type") val contentType: String? = null,
    val size: Long = 0L,
    @Json(name = "browser_download_url") val browserDownloadUrl: String,
    @Json(name = "download_count") val downloadCount: Int = 0,
    val digest: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    val id: Long,
    @Json(name = "tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    @Json(name = "published_at") val publishedAt: String? = null,
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    @Json(name = "html_url") val htmlUrl: String,
    val assets: List<GitHubReleaseAssetDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubReadmeDto(
    val content: String? = null,
    val encoding: String? = null
)

@JsonClass(generateAdapter = true)
data class CachedReleaseAsset(
    val id: Long,
    val name: String,
    val contentType: String,
    val size: Long,
    val downloadUrl: String,
    val downloadCount: Int,
    val digest: String? = null
) {
    val isApk: Boolean
        get() = name.endsWith(".apk", ignoreCase = true) ||
            contentType.contains("android.package-archive", ignoreCase = true)
}
