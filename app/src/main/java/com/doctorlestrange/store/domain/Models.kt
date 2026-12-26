package com.doctorlestrange.store.domain

import android.os.Build
import androidx.compose.runtime.Immutable
import com.doctorlestrange.store.data.local.ReleaseEntity
import com.doctorlestrange.store.data.local.RepoEntity
import com.doctorlestrange.store.data.local.TrackedApkEntity
import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import java.util.Locale

private val KNOWN_ABIS = listOf(
    "arm64-v8a" to listOf("arm64-v8a", "arm64_v8a", "arm64", "aarch64"),
    "armeabi-v7a" to listOf("armeabi-v7a", "armeabi_v7a", "armv7", "arm32", "armeabi"),
    "x86_64" to listOf("x86_64", "x86-64", "x64", "amd64"),
    "x86" to listOf("x86")
)

/**
 * Picks the best APK asset for the current device when a release publishes multiple
 * ABI-specific builds (e.g. arm64-v8a, armeabi-v7a, universal).
 */
internal fun selectPreferredApkAsset(
    assets: List<CachedReleaseAsset>,
    supportedAbis: Array<String> = Build.SUPPORTED_ABIS ?: emptyArray()
): CachedReleaseAsset? {
    val apks = assets.filter { it.isApk }
    if (apks.size <= 1) return apks.firstOrNull()

    fun detectAbi(name: String): String? {
        val lower = name.lowercase(Locale.ROOT)
        if (lower.contains("universal")) return "universal"
        for ((abi, tokens) in KNOWN_ABIS) {
            if (tokens.any { token ->
                    Regex("(^|[^a-z0-9])${Regex.escape(token)}([^a-z0-9]|$)").containsMatchIn(lower)
                }
            ) {
                return abi
            }
        }
        return null
    }

    val byAbi = apks.map { it to detectAbi(it.name) }
    for (deviceAbi in supportedAbis) {
        byAbi.firstOrNull { it.second.equals(deviceAbi, ignoreCase = true) }?.let { return it.first }
    }
    byAbi.firstOrNull { it.second == "universal" }?.let { return it.first }
    byAbi.firstOrNull { it.second == null }?.let { return it.first }
    return apks.first()
}

@Immutable
sealed interface AppInstallStatus {
    data object NotAvailable : AppInstallStatus
    data class Available(val latestTag: String) : AppInstallStatus
    data class DownloadedReady(
        val filePath: String,
        val latestTag: String,
        val parsedVersion: String?,
        val verificationStatus: ApkVerificationStatus? = null,
        val verificationSource: String? = null,
        val sha256: String? = null
    ) : AppInstallStatus
    data class InstalledUpToDate(
        val installedVersion: String,
        val latestTag: String?,
        val packageName: String
    ) : AppInstallStatus
    data class UpdateAvailable(
        val installedVersion: String,
        val latestTag: String,
        val packageName: String,
        val downloadedFilePath: String? = null,
        val verificationStatus: ApkVerificationStatus? = null,
        val verificationSource: String? = null,
        val sha256: String? = null
    ) : AppInstallStatus
}

@Immutable
sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(
        val progress: Float,
        val bytesRead: Long,
        val totalBytes: Long
    ) : DownloadState
    data class Verifying(val label: String) : DownloadState
    data class Downloaded(
        val filePath: String,
        val packageName: String?,
        val versionName: String?,
        val sha256: String? = null,
        val verificationStatus: ApkVerificationStatus = ApkVerificationStatus.SKIPPED,
        val verificationSource: String? = null
    ) : DownloadState
    data class Failed(val message: String) : DownloadState
}

enum class StoreFilter(val label: String) {
    ALL("All"),
    UPDATES("Updates"),
    INSTALLED("Installed"),
    AVAILABLE("Available")
}

enum class RepoSortOrder(val label: String) {
    UPDATED("Recently Updated"),
    STARS("Most Stars"),
    NAME("Name A–Z"),
    SIZE("Repository Size")
}

@Immutable
data class RepoWithMeta(
    val repo: RepoEntity,
    val latestRelease: ReleaseEntity? = null,
    val latestAssets: List<CachedReleaseAsset> = emptyList(),
    val trackedApk: TrackedApkEntity? = null,
    val installStatus: AppInstallStatus = AppInstallStatus.NotAvailable,
    val topics: List<String> = repo.topics
) {
    val primaryApkAsset: CachedReleaseAsset?
        get() = selectPreferredApkAsset(latestAssets)

    val nonApkAssets: List<CachedReleaseAsset>
        get() = latestAssets.filterNot { it.isApk }

    val hasApkRelease: Boolean
        get() = primaryApkAsset != null || repo.hasApkAsset

    val hasAnyRelease: Boolean
        get() = latestRelease != null || !repo.latestReleaseTag.isNullOrBlank()
}

@Immutable
data class HomeStats(
    val totalRepos: Int = 0,
    val totalStars: Int = 0,
    val liveWebApps: Int = 0,
    val apkAppsCount: Int = 0,
    val updatesCount: Int = 0,
    val installedCount: Int = 0,
    val availableCount: Int = 0
)

@Immutable
sealed interface SyncBannerState {
    data object None : SyncBannerState
    data class RateLimited(val resetEpochSeconds: Long, val message: String) : SyncBannerState
    data class Offline(val message: String) : SyncBannerState
    data class Error(val message: String) : SyncBannerState
}
