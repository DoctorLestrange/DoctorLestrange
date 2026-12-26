package com.doctorlestrange.store.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.doctorlestrange.store.data.local.RepoEntity
import com.doctorlestrange.store.data.local.TrackedApkDao
import com.doctorlestrange.store.data.local.TrackedApkEntity
import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import com.doctorlestrange.store.data.remote.GitHubClient
import com.doctorlestrange.store.domain.ApkChecksumVerifier
import com.doctorlestrange.store.domain.ApkVerificationStatus
import com.doctorlestrange.store.domain.DownloadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data object NeedsUnknownSourcesPermission : InstallLaunchResult
    data class Failed(val message: String) : InstallLaunchResult
}

enum class LocalApkVerificationResult {
    OK,
    TAMPERED,
    MISSING_REQUIRED_HASH
}

data class InstalledPackageInfo(
    val packageName: String,
    val versionName: String,
    val versionCode: Long
)

data class DeviceInstalledApp(
    val packageName: String,
    val appLabel: String,
    val versionName: String,
    val versionCode: Long
)

private sealed interface ExpectedHashLookup {
    data class Found(val sha256: String, val source: String) : ExpectedHashLookup
    data object NotPublished : ExpectedHashLookup
    data class FetchFailed(val reason: String) : ExpectedHashLookup
}

class ApkStoreManager(
    private val context: Context,
    private val client: GitHubClient,
    private val trackedApkDao: TrackedApkDao
) {
    private val _downloads = MutableStateFlow<Map<Long, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<Long, DownloadState>> = _downloads.asStateFlow()

    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val activeAttempts = ConcurrentHashMap<Long, Long>()
    private val attemptSequence = AtomicLong(0L)

    private val checksumClient = client.downloadClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun apkDirectory(): File {
        val extBase = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (extBase != null) {
            val extDir = File(extBase, "apks")
            if (extDir.exists() || extDir.mkdirs()) {
                return extDir
            }
        }
        val internalDir = File(context.filesDir, "apks")
        if (!internalDir.exists()) internalDir.mkdirs()
        return internalDir
    }

    /**
     * Cancels any existing download for [repoId] and reserves a new unique attempt ID
     * so overlapping attempts can never overwrite state or delete each other's temp files.
     */
    fun beginDownloadAttempt(repoId: Long): Long {
        val attemptId = attemptSequence.incrementAndGet()
        activeAttempts[repoId] = attemptId
        activeJobs.remove(repoId)?.cancel()
        return attemptId
    }

    fun attachDownloadJob(repoId: Long, attemptId: Long, job: Job) {
        if (activeAttempts[repoId] != attemptId) {
            job.cancel()
            return
        }
        activeJobs[repoId] = job
        job.invokeOnCompletion {
            activeJobs.remove(repoId, job)
            activeAttempts.remove(repoId, attemptId)
        }
    }

    private fun isActiveAttempt(repoId: Long, attemptId: Long?): Boolean {
        return attemptId == null || activeAttempts[repoId] == attemptId
    }

    private fun updateDownloadStateIfActive(repoId: Long, attemptId: Long?, state: DownloadState) {
        if (isActiveAttempt(repoId, attemptId)) {
            _downloads.update { it + (repoId to state) }
        }
    }

    suspend fun downloadApk(
        repoId: Long,
        releaseTag: String,
        asset: CachedReleaseAsset,
        releaseAssets: List<CachedReleaseAsset> = emptyList(),
        verifyHash: Boolean = true,
        requireHash: Boolean = false,
        attemptId: Long? = null
    ): DownloadState = withContext(Dispatchers.IO) {
        if (!asset.downloadUrl.startsWith("https://", ignoreCase = true)) {
            val err = DownloadState.Failed("Blocked non-HTTPS download URL.")
            updateDownloadStateIfActive(repoId, attemptId, err)
            return@withContext err
        }

        val safeName = sanitizeApkFileName(asset.name)
        val tempToken = attemptId ?: attemptSequence.incrementAndGet()
        val destFile = File(apkDirectory(), "${repoId}_$safeName")
        val partFile = File(apkDirectory(), "${repoId}_${safeName}.${tempToken}.tmp.apk")

        try {
            val expectedHash: ExpectedHashLookup.Found? = if (verifyHash) {
                updateDownloadStateIfActive(repoId, attemptId, DownloadState.Verifying("Checking SHA-256 checksum…"))
                when (val lookup = resolveExpectedHash(asset, releaseAssets)) {
                    is ExpectedHashLookup.Found -> lookup
                    is ExpectedHashLookup.NotPublished -> {
                        if (requireHash) {
                            val err = DownloadState.Failed(
                                "Blocked: no SHA-256 checksum is published for this release. Disable \"Require checksum\" in Settings to allow unverified downloads."
                            )
                            updateDownloadStateIfActive(repoId, attemptId, err)
                            return@withContext err
                        }
                        null
                    }
                    is ExpectedHashLookup.FetchFailed -> {
                        if (requireHash) {
                            val err = DownloadState.Failed("Blocked: ${lookup.reason}")
                            updateDownloadStateIfActive(repoId, attemptId, err)
                            return@withContext err
                        }
                        null
                    }
                }
            } else {
                null
            }

            currentCoroutineContext().ensureActive()
            updateDownloadStateIfActive(repoId, attemptId, DownloadState.Downloading(0f, 0L, asset.size))
            val request = Request.Builder()
                .url(asset.downloadUrl)
                .header("User-Agent", GitHubClient.USER_AGENT)
                .build()

            val digest = if (verifyHash) MessageDigest.getInstance("SHA-256") else null

            client.downloadClient.newCall(request).execute().use { response ->
                if (!allHopsHttps(response)) {
                    val err = DownloadState.Failed("Blocked insecure HTTP redirect during download.")
                    updateDownloadStateIfActive(repoId, attemptId, err)
                    return@withContext err
                }
                if (!response.isSuccessful) {
                    val err = DownloadState.Failed("Download failed (HTTP ${response.code})")
                    updateDownloadStateIfActive(repoId, attemptId, err)
                    return@withContext err
                }
                val body = response.body ?: run {
                    val err = DownloadState.Failed("Empty response from GitHub")
                    updateDownloadStateIfActive(repoId, attemptId, err)
                    return@withContext err
                }

                val total = if (body.contentLength() > 0) body.contentLength() else asset.size
                var readTotal = 0L
                var lastEmit = 0L
                var lastPct = -1
                val buffer = ByteArray(64 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest?.update(buffer, 0, read)
                            readTotal += read
                            val now = System.currentTimeMillis()
                            val pct = if (total > 0) ((readTotal * 100L) / total).toInt().coerceIn(0, 100) else -1
                            if ((now - lastEmit >= 100L && (pct != lastPct || total <= 0)) || (total > 0 && readTotal == total)) {
                                lastEmit = now
                                lastPct = pct
                                val progress = if (total > 0) {
                                    (readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                updateDownloadStateIfActive(
                                    repoId,
                                    attemptId,
                                    DownloadState.Downloading(progress, readTotal, total)
                                )
                            }
                        }
                        output.flush()
                    }
                }
            }

            currentCoroutineContext().ensureActive()
            if (verifyHash) {
                updateDownloadStateIfActive(repoId, attemptId, DownloadState.Verifying("Verifying SHA-256 integrity…"))
            }

            val actualSha256 = digest?.let { ApkChecksumVerifier.toHexString(it.digest()) }
            val verificationStatus: ApkVerificationStatus
            val verificationSource: String?

            if (expectedHash != null && actualSha256 != null) {
                if (!ApkChecksumVerifier.matchesConstantTime(expectedHash.sha256, actualSha256)) {
                    runCatching { partFile.delete() }
                    val err = DownloadState.Failed(
                        "SHA-256 mismatch against ${expectedHash.source}! Download was deleted for your safety."
                    )
                    updateDownloadStateIfActive(repoId, attemptId, err)
                    return@withContext err
                }
                verificationStatus = ApkVerificationStatus.VERIFIED
                verificationSource = expectedHash.source
            } else if (verifyHash) {
                verificationStatus = ApkVerificationStatus.UNAVAILABLE
                verificationSource = null
            } else {
                verificationStatus = ApkVerificationStatus.SKIPPED
                verificationSource = null
            }

            val parsed = parseApkArchive(partFile.absolutePath)
            if (parsed == null) {
                runCatching { partFile.delete() }
                val err = DownloadState.Failed("Downloaded file is not a valid Android APK. Please try again.")
                updateDownloadStateIfActive(repoId, attemptId, err)
                return@withContext err
            }

            currentCoroutineContext().ensureActive()
            if (!isActiveAttempt(repoId, attemptId)) {
                runCatching { partFile.delete() }
                return@withContext DownloadState.Idle
            }

            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            // Remove older APK files downloaded for the same repo under a previous asset filename.
            val repoPrefix = "${repoId}_"
            apkDirectory().listFiles()?.forEach { candidate ->
                if (candidate.name.startsWith(repoPrefix) &&
                    candidate.absolutePath != destFile.absolutePath &&
                    !candidate.name.endsWith(".tmp.apk")
                ) {
                    runCatching { candidate.delete() }
                }
            }

            val existing = trackedApkDao.getForRepo(repoId)
            val resolvedPackage = parsed.packageName
            val installedNow = queryInstalledPackage(resolvedPackage)

            trackedApkDao.upsert(
                TrackedApkEntity(
                    repoId = repoId,
                    packageName = resolvedPackage,
                    installedVersionName = installedNow?.versionName ?: existing?.installedVersionName,
                    installedVersionCode = installedNow?.versionCode ?: existing?.installedVersionCode ?: -1L,
                    downloadedApkPath = destFile.absolutePath,
                    downloadedReleaseTag = releaseTag,
                    downloadedAssetName = asset.name,
                    downloadedVersionName = parsed.versionName,
                    downloadedFileSize = destFile.length(),
                    downloadedSha256 = actualSha256,
                    downloadedHashStatus = verificationStatus.id,
                    downloadedHashSource = verificationSource,
                    updatedAt = System.currentTimeMillis()
                )
            )

            val done = DownloadState.Downloaded(
                filePath = destFile.absolutePath,
                packageName = resolvedPackage,
                versionName = parsed.versionName,
                sha256 = actualSha256,
                verificationStatus = verificationStatus,
                verificationSource = verificationSource
            )
            updateDownloadStateIfActive(repoId, attemptId, done)
            done
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            updateDownloadStateIfActive(repoId, attemptId, DownloadState.Idle)
            throw ce
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            val err = DownloadState.Failed(e.message ?: "Download interrupted")
            updateDownloadStateIfActive(repoId, attemptId, err)
            err
        }
    }

    private fun resolveExpectedHash(
        apkAsset: CachedReleaseAsset,
        releaseAssets: List<CachedReleaseAsset>
    ): ExpectedHashLookup {
        val apiHash = ApkChecksumVerifier.parseApiDigest(apkAsset.digest)
        if (apiHash != null) {
            return ExpectedHashLookup.Found(apiHash, "GitHub API digest")
        }

        val candidates = ApkChecksumVerifier.findChecksumCandidates(apkAsset.name, releaseAssets)
        if (candidates.isEmpty()) {
            return ExpectedHashLookup.NotPublished
        }

        var sawFetchFailure = false
        for (candidate in candidates) {
            val content = fetchSmallChecksumFile(candidate.asset.downloadUrl)
            if (content == null) {
                sawFetchFailure = true
                continue
            }
            val parsed = ApkChecksumVerifier.extractExpectedSha256(
                content = content,
                targetAssetName = apkAsset.name,
                isPerFileSidecar = candidate.isPerFileSidecar
            )
            if (parsed != null) {
                return ExpectedHashLookup.Found(parsed, candidate.asset.name)
            }
        }
        return if (sawFetchFailure) {
            ExpectedHashLookup.FetchFailed("Could not download release checksum file to verify APK.")
        } else {
            ExpectedHashLookup.NotPublished
        }
    }

    private fun fetchSmallChecksumFile(url: String): String? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", GitHubClient.USER_AGENT)
                .build()
            checksumClient.newCall(req).execute().use { resp ->
                if (!allHopsHttps(resp) || !resp.isSuccessful) return null
                val body = resp.body ?: return null
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0L
                body.byteStream().use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n == -1) break
                        total += n
                        if (total > ApkChecksumVerifier.MAX_CHECKSUM_FILE_BYTES) return null
                        out.write(buf, 0, n)
                    }
                }
                out.toString(Charsets.UTF_8.name())
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Re-verifies the downloaded APK file on disk against its stored SHA-256 hash before launch.
     * Deletes the file and clears database metadata if post-download tampering is detected.
     */
    suspend fun verifyLocalApkBeforeInstall(
        filePath: String,
        requireHash: Boolean = false
    ): LocalApkVerificationResult = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext LocalApkVerificationResult.OK
        val tracked = trackedApkDao.getAll().firstOrNull { it.downloadedApkPath == filePath }
            ?: return@withContext if (requireHash) {
                LocalApkVerificationResult.MISSING_REQUIRED_HASH
            } else {
                LocalApkVerificationResult.OK
            }

        if (requireHash && tracked.downloadedHashStatus != ApkVerificationStatus.VERIFIED.id) {
            return@withContext LocalApkVerificationResult.MISSING_REQUIRED_HASH
        }

        val recordedHash = tracked.downloadedSha256?.takeIf { it.isNotBlank() }
            ?: return@withContext if (requireHash) {
                LocalApkVerificationResult.MISSING_REQUIRED_HASH
            } else {
                LocalApkVerificationResult.OK
            }

        val actualHash = runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    md.update(buf, 0, read)
                }
            }
            ApkChecksumVerifier.toHexString(md.digest())
        }.getOrNull() ?: return@withContext LocalApkVerificationResult.TAMPERED

        if (!ApkChecksumVerifier.matchesConstantTime(recordedHash, actualHash)) {
            runCatching { file.delete() }
            trackedApkDao.upsert(
                tracked.copy(
                    downloadedApkPath = null,
                    downloadedReleaseTag = null,
                    downloadedAssetName = null,
                    downloadedVersionName = null,
                    downloadedFileSize = 0L,
                    downloadedSha256 = null,
                    downloadedHashStatus = null,
                    downloadedHashSource = null
                )
            )
            return@withContext LocalApkVerificationResult.TAMPERED
        }
        LocalApkVerificationResult.OK
    }

    fun cancelDownload(repoId: Long) {
        activeAttempts.remove(repoId)
        activeJobs.remove(repoId)?.cancel()
        _downloads.update { it + (repoId to DownloadState.Idle) }
    }

    fun clearDownloadState(repoId: Long) {
        _downloads.update { it - repoId }
    }

    suspend fun refreshAllInstalledVersions() = withContext(Dispatchers.IO) {
        val tracked = trackedApkDao.getAll()
        for (item in tracked) {
            val fileExists = item.downloadedApkPath?.let { File(it).exists() } == true
            val pkg = item.packageName
            val installed = if (!pkg.isNullOrBlank()) queryInstalledPackage(pkg) else null
            val updated = item.copy(
                installedVersionName = installed?.versionName,
                installedVersionCode = installed?.versionCode ?: -1L,
                downloadedApkPath = if (fileExists) item.downloadedApkPath else null,
                downloadedReleaseTag = if (fileExists) item.downloadedReleaseTag else null,
                downloadedAssetName = if (fileExists) item.downloadedAssetName else null,
                downloadedVersionName = if (fileExists) item.downloadedVersionName else null,
                downloadedFileSize = if (fileExists) item.downloadedFileSize else 0L,
                downloadedSha256 = if (fileExists) item.downloadedSha256 else null,
                downloadedHashStatus = if (fileExists) item.downloadedHashStatus else null,
                downloadedHashSource = if (fileExists) item.downloadedHashSource else null
            )
            if (updated != item) {
                trackedApkDao.upsert(updated)
            }
        }
    }

    suspend fun getAllTracked(): List<TrackedApkEntity> = withContext(Dispatchers.IO) {
        trackedApkDao.getAll()
    }

    suspend fun getLaunchableInstalledApps(): List<DeviceInstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val selfPkg = context.packageName
        resolveInfos
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == selfPkg) return@mapNotNull null
                val info = queryInstalledPackage(pkg) ?: return@mapNotNull null
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                DeviceInstalledApp(
                    packageName = pkg,
                    appLabel = label,
                    versionName = info.versionName,
                    versionCode = info.versionCode
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.appLabel.lowercase() }
    }

    suspend fun autoMatchAndRefreshInstalled(repos: List<RepoEntity>): Int = withContext(Dispatchers.IO) {
        cleanupOrphanedTempFiles()
        val reposById = repos.associateBy { it.id }

        // 0) Self-heal legacy wrong auto-matches where a non-APK repo (e.g. a Web repo like "Serpentis")
        //    claimed an installed Android app package belonging to its APK sibling (e.g. "SerpentisAndroid").
        if (repos.isNotEmpty()) {
            val apkReposByNorm = repos
                .filter { it.hasApkAsset }
                .mapNotNull { repo ->
                    val norm = normalizeForMatch(repo.name)
                    if (norm.length >= 3 && norm !in GENERIC_MATCH_NAMES) norm to repo else null
                }
                .groupBy({ it.first }, { it.second })

            if (apkReposByNorm.isNotEmpty()) {
                val initialTracked = trackedApkDao.getAll()
                for (item in initialTracked) {
                    val pkg = item.packageName?.takeIf { it.isNotBlank() } ?: continue
                    if (item.downloadedApkPath != null) continue
                    val repo = reposById[item.repoId] ?: continue
                    if (repo.hasApkAsset) continue

                    val norm = normalizeForMatch(repo.name)
                    val matchingApkRepos = apkReposByNorm[norm].orEmpty().filter { it.id != repo.id }
                    if (matchingApkRepos.size != 1) continue

                    val target = matchingApkRepos.first()
                    val targetExisting = trackedApkDao.getForRepo(target.id)
                    when {
                        targetExisting == null || targetExisting.packageName.isNullOrBlank() -> {
                            trackedApkDao.upsert(
                                TrackedApkEntity(
                                    repoId = target.id,
                                    packageName = pkg,
                                    installedVersionName = item.installedVersionName,
                                    installedVersionCode = item.installedVersionCode,
                                    downloadedApkPath = targetExisting?.downloadedApkPath,
                                    downloadedReleaseTag = targetExisting?.downloadedReleaseTag,
                                    downloadedAssetName = targetExisting?.downloadedAssetName,
                                    downloadedVersionName = targetExisting?.downloadedVersionName,
                                    downloadedFileSize = targetExisting?.downloadedFileSize ?: 0L,
                                    downloadedSha256 = targetExisting?.downloadedSha256,
                                    downloadedHashStatus = targetExisting?.downloadedHashStatus,
                                    downloadedHashSource = targetExisting?.downloadedHashSource,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                            trackedApkDao.deleteForRepo(repo.id)
                        }
                        targetExisting.packageName == pkg -> {
                            trackedApkDao.deleteForRepo(repo.id)
                        }
                    }
                }
            }
        }

        val existingAll = trackedApkDao.getAll()
        val existingByRepo = existingAll.associateBy { it.repoId }
        val claimedPackages = existingAll.mapNotNull { it.packageName?.takeIf(String::isNotBlank) }.toMutableSet()
        var matchedCount = 0

        // 1) Refresh already-tracked packages directly (fast targeted PackageManager lookup; no label parsing).
        val liveByPkg = HashMap<String, InstalledPackageInfo?>(claimedPackages.size)
        for (item in existingAll) {
            val fileExists = item.downloadedApkPath?.let { File(it).exists() } == true
            val pkg = item.packageName?.takeIf { it.isNotBlank() }
            val installed = if (pkg != null) {
                liveByPkg.getOrPut(pkg) { queryInstalledPackage(pkg) }
            } else null
            if (installed != null) matchedCount++

            val updated = item.copy(
                installedVersionName = installed?.versionName,
                installedVersionCode = installed?.versionCode ?: -1L,
                downloadedApkPath = if (fileExists) item.downloadedApkPath else null,
                downloadedReleaseTag = if (fileExists) item.downloadedReleaseTag else null,
                downloadedAssetName = if (fileExists) item.downloadedAssetName else null,
                downloadedVersionName = if (fileExists) item.downloadedVersionName else null,
                downloadedFileSize = if (fileExists) item.downloadedFileSize else 0L,
                downloadedSha256 = if (fileExists) item.downloadedSha256 else null,
                downloadedHashStatus = if (fileExists) item.downloadedHashStatus else null,
                downloadedHashSource = if (fileExists) item.downloadedHashSource else null
            )
            if (updated != item) {
                trackedApkDao.upsert(updated.copy(updatedAt = System.currentTimeMillis()))
            }
        }

        val selfPkg = context.packageName

        // 1b) Support in-app self-update detection once DoctorLestrange itself is published on GitHub.
        val selfRepo = repos.firstOrNull { repo ->
            repo.hasApkAsset && repo.name.equals("DoctorLestrange", ignoreCase = true)
        }
        if (selfRepo != null && selfPkg !in claimedPackages) {
            val selfExisting = existingByRepo[selfRepo.id]
            if (selfExisting == null || selfExisting.packageName.isNullOrBlank()) {
                val selfInfo = queryInstalledPackage(selfPkg)
                if (selfInfo != null) {
                    claimedPackages += selfPkg
                    matchedCount++
                    trackedApkDao.upsert(
                        TrackedApkEntity(
                            repoId = selfRepo.id,
                            packageName = selfPkg,
                            installedVersionName = selfInfo.versionName,
                            installedVersionCode = selfInfo.versionCode,
                            downloadedApkPath = selfExisting?.downloadedApkPath,
                            downloadedReleaseTag = selfExisting?.downloadedReleaseTag,
                            downloadedAssetName = selfExisting?.downloadedAssetName,
                            downloadedVersionName = selfExisting?.downloadedVersionName,
                            downloadedFileSize = selfExisting?.downloadedFileSize ?: 0L,
                            downloadedSha256 = selfExisting?.downloadedSha256,
                            downloadedHashStatus = selfExisting?.downloadedHashStatus,
                            downloadedHashSource = selfExisting?.downloadedHashSource,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        // 2) Only auto-match repositories that actually publish Android APK releases so web-only
        //    companion repos never hijack an installed app's package name.
        val unmatchedRepos = repos
            .filter { repo ->
                if (!repo.hasApkAsset) return@filter false
                if (repo.id == selfRepo?.id) return@filter false
                val existing = existingByRepo[repo.id]
                existing == null || existing.packageName.isNullOrBlank()
            }
            .sortedWith(
                compareByDescending<RepoEntity> { hasAndroidPlatformSuffix(it.name) }
                    .thenBy { it.isWebApp }
                    .thenByDescending { it.pushedAt }
            )
            .mapNotNull { repo ->
                val norm = normalizeForMatch(repo.name)
                if (norm.length >= 3 && norm !in GENERIC_MATCH_NAMES) repo to norm else null
            }
        if (unmatchedRepos.isEmpty()) return@withContext matchedCount

        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        // Fast index by package tail segment first; call expensive ri.loadLabel(pm) lazily only if needed.
        val candidateInfos = resolveInfos
            .distinctBy { it.activityInfo?.packageName }
            .filter { ri ->
                val pkg = ri.activityInfo?.packageName
                !pkg.isNullOrBlank() && pkg != selfPkg && pkg !in claimedPackages
            }
        if (candidateInfos.isEmpty()) return@withContext matchedCount

        val pkgTailIndex = HashMap<String, android.content.pm.ResolveInfo>(candidateInfos.size)
        for (ri in candidateInfos) {
            val tailNorm = normalizeForMatch(ri.activityInfo.packageName.substringAfterLast("."))
            if (tailNorm.length >= 3 && tailNorm !in GENERIC_MATCH_NAMES && tailNorm !in pkgTailIndex) {
                pkgTailIndex[tailNorm] = ri
            }
        }
        var labelIndex: Map<String, android.content.pm.ResolveInfo>? = null

        for ((repo, repoNorm) in unmatchedRepos) {
            var matchedRi = pkgTailIndex[repoNorm]?.takeIf { it.activityInfo.packageName !in claimedPackages }
            if (matchedRi == null) {
                if (labelIndex == null) {
                    val map = HashMap<String, android.content.pm.ResolveInfo>(candidateInfos.size)
                    for (ri in candidateInfos) {
                        val pkg = ri.activityInfo.packageName
                        if (pkg in claimedPackages) continue
                        val labelNorm = normalizeForMatch(runCatching { ri.loadLabel(pm).toString() }.getOrDefault(""))
                        if (labelNorm.isNotEmpty() && labelNorm !in map) {
                            map[labelNorm] = ri
                        }
                    }
                    labelIndex = map
                }
                matchedRi = labelIndex[repoNorm]?.takeIf { it.activityInfo.packageName !in claimedPackages }
            }
            val pkg = matchedRi?.activityInfo?.packageName ?: continue
            val live = queryInstalledPackage(pkg) ?: continue
            // Re-read row so we never overwrite a link/unlink or download made mid-scan.
            val freshExisting = trackedApkDao.getForRepo(repo.id)
            if (freshExisting != null && !freshExisting.packageName.isNullOrBlank()) continue
            claimedPackages += pkg
            matchedCount++
            trackedApkDao.upsert(
                TrackedApkEntity(
                    repoId = repo.id,
                    packageName = pkg,
                    installedVersionName = live.versionName,
                    installedVersionCode = live.versionCode,
                    downloadedApkPath = freshExisting?.downloadedApkPath,
                    downloadedReleaseTag = freshExisting?.downloadedReleaseTag,
                    downloadedAssetName = freshExisting?.downloadedAssetName,
                    downloadedVersionName = freshExisting?.downloadedVersionName,
                    downloadedFileSize = freshExisting?.downloadedFileSize ?: 0L,
                    downloadedSha256 = freshExisting?.downloadedSha256,
                    downloadedHashStatus = freshExisting?.downloadedHashStatus,
                    downloadedHashSource = freshExisting?.downloadedHashSource,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        matchedCount
    }

    /**
     * Dynamically matches installed launcher apps on the device against fetched GitHub
     * repositories using normalized names/package segments — zero hardcoded repo data.
     * Preserves any existing manually linked or APK-verified entries.
     */
    suspend fun autoMatchInstalledApps(repos: List<RepoEntity>): Int =
        autoMatchAndRefreshInstalled(repos)

    private fun cleanupOrphanedTempFiles() {
        val activeIds = activeAttempts.values.toSet()
        apkDirectory().listFiles()?.forEach { file ->
            if (file.name.endsWith(".tmp.apk")) {
                val isOwnedByActiveDownload = activeIds.any { id -> file.name.endsWith(".$id.tmp.apk") }
                if (!isOwnedByActiveDownload) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    internal companion object {
        private val PACKAGE_NAME_REGEX = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$""")
        private val PLATFORM_SUFFIX_SEPARATED_REGEX = Regex("""([_-]|\s)+(android|app|mobile|apk|client)$""")
        private val PLATFORM_SUFFIX_COMPACT_REGEX = Regex("""(android|mobile|apk|client|app)$""")
        private val GENERIC_MATCH_NAMES = setOf(
            "app", "android", "mobile", "client", "main", "web", "core", "demo", "test", "release", "stable"
        )

        internal fun hasAndroidPlatformSuffix(raw: String): Boolean {
            val lower = raw.lowercase().trim()
            return lower.endsWith("android") || lower.endsWith("apk")
        }

        internal fun normalizeForMatch(raw: String): String {
            var cleaned = raw.lowercase().trim()
            val strippedSeparated = cleaned.replace(PLATFORM_SUFFIX_SEPARATED_REGEX, "")
            if (strippedSeparated.replace(Regex("[^a-z0-9]"), "").length >= 3) {
                cleaned = strippedSeparated
            }
            val alnum = cleaned.replace(Regex("[^a-z0-9]"), "")
            val strippedCompact = alnum.replace(PLATFORM_SUFFIX_COMPACT_REGEX, "")
            return if (strippedCompact.length >= 3 && strippedCompact !in GENERIC_MATCH_NAMES) {
                strippedCompact
            } else {
                alnum
            }
        }

        internal fun sanitizeApkFileName(rawName: String): String {
            val cleaned = rawName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .trim('.')
            if (cleaned.isEmpty()) return "release.apk"
            val hasApkExt = cleaned.endsWith(".apk", ignoreCase = true)
            val maxLen = 120
            return when {
                cleaned.length <= maxLen && hasApkExt -> cleaned
                cleaned.length <= maxLen -> "$cleaned.apk"
                hasApkExt -> cleaned.take(maxLen - 4) + ".apk"
                else -> cleaned.take(maxLen - 4) + ".apk"
            }
        }

        internal fun isValidPackageName(packageName: String): Boolean =
            PACKAGE_NAME_REGEX.matches(packageName.trim())

        private fun allHopsHttps(response: okhttp3.Response): Boolean {
            var current: okhttp3.Response? = response
            while (current != null) {
                if (!current.request.url.isHttps) return false
                current = current.priorResponse
            }
            return true
        }
    }

    suspend fun linkPackageManually(repoId: Long, packageName: String): Result<InstalledPackageInfo?> =
        withContext(Dispatchers.IO) {
            val cleanPkg = packageName.trim()
            if (!isValidPackageName(cleanPkg)) {
                return@withContext Result.failure(
                    IllegalArgumentException("Enter a valid package ID (e.g. com.doctorlestrange.store.app)")
                )
            }
            val installed = queryInstalledPackage(cleanPkg)
            val existing = trackedApkDao.getForRepo(repoId)
            trackedApkDao.upsert(
                TrackedApkEntity(
                    repoId = repoId,
                    packageName = cleanPkg,
                    installedVersionName = installed?.versionName,
                    installedVersionCode = installed?.versionCode ?: -1L,
                    downloadedApkPath = existing?.downloadedApkPath,
                    downloadedReleaseTag = existing?.downloadedReleaseTag,
                    downloadedAssetName = existing?.downloadedAssetName,
                    downloadedVersionName = existing?.downloadedVersionName,
                    downloadedFileSize = existing?.downloadedFileSize ?: 0L,
                    downloadedSha256 = existing?.downloadedSha256,
                    downloadedHashStatus = existing?.downloadedHashStatus,
                    downloadedHashSource = existing?.downloadedHashSource,
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(installed)
        }

    suspend fun unlinkPackage(repoId: Long) = withContext(Dispatchers.IO) {
        trackedApkDao.deleteForRepo(repoId)
    }

    fun installApk(filePath: String): InstallLaunchResult {
        val file = File(filePath)
        if (!file.exists()) {
            return InstallLaunchResult.Failed("Downloaded APK file not found. Please download again.")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return InstallLaunchResult.NeedsUnknownSourcesPermission
        }
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallLaunchResult.Launched
        } catch (e: Exception) {
            InstallLaunchResult.Failed(e.message ?: "Unable to launch package installer.")
        }
    }

    fun openUnknownSourcesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri()
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun launchInstalledApp(packageName: String): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun queryInstalledPackage(packageName: String): InstalledPackageInfo? {
        if (packageName.isBlank()) return null
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            InstalledPackageInfo(
                packageName = info.packageName,
                versionName = info.versionName ?: "1.0",
                versionCode = code
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseApkArchive(path: String): InstalledPackageInfo? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    path,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(path, 0)
            } ?: return null
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            InstalledPackageInfo(
                packageName = info.packageName,
                versionName = info.versionName ?: "1.0",
                versionCode = code
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getDownloadedCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        val dir = apkDirectory()
        dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    suspend fun clearDownloadedApks() = withContext(Dispatchers.IO) {
        val jobsToCancel = activeJobs.values.toList()
        activeAttempts.clear()
        activeJobs.clear()
        jobsToCancel.forEach { it.cancel() }
        apkDirectory().listFiles()?.forEach { runCatching { it.delete() } }
        trackedApkDao.clearDownloadedPaths()
        _downloads.value = emptyMap()
    }
}
