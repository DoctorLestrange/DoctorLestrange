package com.doctorlestrange.store.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.doctorlestrange.store.R
import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import com.doctorlestrange.store.data.repository.DeviceInstalledApp
import com.doctorlestrange.store.domain.ApkChecksumVerifier
import com.doctorlestrange.store.domain.ApkVerificationStatus
import com.doctorlestrange.store.domain.AppInstallStatus
import com.doctorlestrange.store.domain.DownloadState
import com.doctorlestrange.store.domain.RepoWithMeta
import com.doctorlestrange.store.domain.SemVer
import com.doctorlestrange.store.domain.selectPreferredApkAsset
import kotlinx.coroutines.launch
import com.doctorlestrange.store.ui.components.EmptyStateView
import com.doctorlestrange.store.ui.components.InstalledAppPickerDialog
import com.doctorlestrange.store.ui.components.LanguageDotLabel
import com.doctorlestrange.store.ui.components.MarkdownView
import com.doctorlestrange.store.ui.components.ShimmerBlock
import com.doctorlestrange.store.ui.components.StatusPill
import com.doctorlestrange.store.ui.components.StudioCard
import com.doctorlestrange.store.ui.theme.JetBrainsMonoFontFamily
import com.doctorlestrange.store.ui.theme.LocalStudioColors
import com.doctorlestrange.store.ui.theme.StudioMotion
import com.doctorlestrange.store.ui.theme.rememberStudioHaptics
import com.doctorlestrange.store.ui.viewmodel.ReleaseWithAssets
import com.doctorlestrange.store.ui.viewmodel.RepoDetailState
import com.doctorlestrange.store.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepoDetailScreen(
    detailState: RepoDetailState,
    meta: RepoWithMeta?,
    downloadState: DownloadState,
    deviceApps: List<DeviceInstalledApp>,
    isScanningApps: Boolean,
    onLoadDeviceApps: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onTogglePin: (Long, Boolean) -> Unit,
    onLaunchWebApp: (Long, String, String) -> Unit,
    onOpenExternal: (String) -> Unit,
    onDownloadApk: (Long, String, CachedReleaseAsset, List<CachedReleaseAsset>) -> Unit,
    onCancelDownload: (Long) -> Unit,
    onInstallApk: (String) -> Unit,
    onLaunchApp: (String) -> Unit,
    onLinkPackage: (Long, String) -> Unit,
    onUnlinkPackage: (Long) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val studio = LocalStudioColors.current
    val haptics = rememberStudioHaptics()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var pkgInput by remember(meta?.trackedApk?.packageName) {
        mutableStateOf(meta?.trackedApk?.packageName.orEmpty())
    }

    val repo = detailState.repo ?: meta?.repo

    if (repo == null) {
        if (!detailState.isRepoLoaded) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            EmptyStateView(
                icon = Icons.Outlined.Description,
                title = "Repository not found",
                subtitle = "It may have been removed or cleared from the cache.",
                actionLabel = "Go Back",
                onActionClick = onBack
            )
        }
        return
    }

    val (latestApkRelease, primaryApk) = remember(detailState.releases) {
        val rel = detailState.releases.firstOrNull { r ->
            !r.release.isPrerelease && r.assets.any { it.isApk }
        } ?: detailState.releases.firstOrNull { r -> r.assets.any { it.isApk } }
        rel to rel?.assets?.let(::selectPreferredApkAsset)
    }

    val handleDocLink: (String) -> Unit = remember(repo.id, repo.name, onLaunchWebApp, onOpenExternal) {
        { link ->
            val host = runCatching {
                link.toUri().host?.lowercase().orEmpty()
            }.getOrDefault("")
            if (link.startsWith("https://", ignoreCase = true) &&
                host == "doctorlestrange.github.io"
            ) {
                onLaunchWebApp(repo.id, repo.name, link)
            } else {
                onOpenExternal(link)
            }
        }
    }

    if (showAppPicker) {
        InstalledAppPickerDialog(
            title = "Select Installed App",
            installedApps = deviceApps,
            isLoading = isScanningApps,
            linkedPackage = meta?.trackedApk?.packageName,
            onSelect = { app ->
                onLinkPackage(repo.id, app.packageName)
                pkgInput = app.packageName
                showAppPicker = false
                showLinkDialog = false
            },
            onDismiss = { showAppPicker = false }
        )
    }

    if (showLinkDialog) {
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("Link Installed Package") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Pick an app already installed on your device or enter its package ID so update checks compare against the installed version.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            onLoadDeviceApps()
                            showAppPicker = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Android, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick from Installed Apps")
                    }
                    OutlinedTextField(
                        value = pkgInput,
                        onValueChange = { pkgInput = it },
                        label = { Text("Package name") },
                        placeholder = { Text("e.g. com.doctorlestrange.myapp") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pkgInput.isNotBlank(),
                    onClick = {
                        onLinkPackage(repo.id, pkgInput.trim())
                        showLinkDialog = false
                    }
                ) {
                    Text("Save Link")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!meta?.trackedApk?.packageName.isNullOrBlank()) {
                        TextButton(onClick = {
                            onUnlinkPackage(repo.id)
                            showLinkDialog = false
                        }) {
                            Text("Unlink", color = studio.statusError)
                        }
                    }
                    TextButton(onClick = { showLinkDialog = false }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("repo_detail_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.content_desc_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = repo.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                haptics.toggle(!repo.isPinned)
                onTogglePin(repo.id, repo.isPinned)
            }) {
                Icon(
                    imageVector = if (repo.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(R.string.content_desc_pin),
                    tint = if (repo.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        Intent.EXTRA_TEXT,
                        if (repo.isWebApp && !repo.pagesUrl.isNullOrBlank()) repo.pagesUrl else repo.htmlUrl
                    )
                }
                runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share ${repo.name}")) }
            }) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.action_share),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onRefresh) {
                if (detailState.isLoadingReadme || detailState.isLoadingReleases) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Overview Card
            item {
                StudioCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (repo.isWebApp) {
                            StatusPill("LIVE WEB", studio.statusLive, leadingDot = true)
                        }
                        if (primaryApk != null || repo.hasApkAsset) {
                            StatusPill("ANDROID APK", MaterialTheme.colorScheme.primary)
                        } else if (!repo.latestReleaseTag.isNullOrBlank()) {
                            StatusPill("RELEASE", MaterialTheme.colorScheme.tertiary)
                        }
                        if (repo.isArchived) StatusPill("ARCHIVED", studio.statusArchived)
                        if (repo.isFork) StatusPill("FORK", studio.statusArchived)
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = repo.description.ifBlank { "No description provided on GitHub." },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (repo.topics.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            repo.topics.forEach { topic ->
                                StatusPill(text = topic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LanguageDotLabel(repo.language)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Star, null, tint = studio.statusUpdate, modifier = Modifier.size(14.dp))
                            Text(
                                "${repo.stargazersCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.ForkRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            Text(
                                "${repo.forksCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = Formatters.formatRepoSizeKb(repo.sizeKb),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = repo.licenseName ?: "No license",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Updated ${Formatters.formatRelativeTime(repo.pushedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Primary Action Buttons
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val pagesUrl = repo.pagesUrl
                    if (repo.isWebApp && !pagesUrl.isNullOrBlank()) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                onLaunchWebApp(repo.id, repo.name, pagesUrl)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = studio.statusLive,
                                contentColor = studio.onStatusLive
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_launch_web_button"),
                            contentPadding = PaddingValues(vertical = 13.dp)
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, null, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Launch Web App (Native View)")
                        }
                    }

                    if (downloadState is DownloadState.Verifying) {
                        StudioCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    downloadState.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(100.dp))
                                )
                            }
                        }
                    } else if (downloadState is DownloadState.Downloading) {
                        val hasKnownTotal = downloadState.totalBytes > 0L
                        StudioCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    if (hasKnownTotal) {
                                        "Downloading APK… ${(downloadState.progress * 100).toInt()}%"
                                    } else {
                                        "Downloading APK… ${Formatters.formatBytes(downloadState.bytesRead)}"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(onClick = { onCancelDownload(repo.id) }) {
                                    Icon(Icons.Rounded.Close, "Cancel download", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (hasKnownTotal) {
                                LinearProgressIndicator(
                                    progress = { downloadState.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(100.dp))
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(100.dp))
                                )
                            }
                        }
                    } else if (primaryApk != null ||
                        meta?.installStatus is AppInstallStatus.InstalledUpToDate ||
                        meta?.installStatus is AppInstallStatus.DownloadedReady ||
                        meta?.installStatus is AppInstallStatus.UpdateAvailable
                    ) {
                        if (downloadState is DownloadState.Failed) {
                            StudioCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = studio.statusError.copy(alpha = 0.12f),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = downloadState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = studio.statusError
                                )
                            }
                        }
                        val status = meta?.installStatus
                        when (status) {
                            is AppInstallStatus.UpdateAvailable -> {
                                val canAct = status.downloadedFilePath != null || (primaryApk != null && latestApkRelease != null)
                                Button(
                                    enabled = canAct,
                                    onClick = {
                                        if (status.downloadedFilePath != null) {
                                            onInstallApk(status.downloadedFilePath)
                                        } else if (primaryApk != null && latestApkRelease != null) {
                                            onDownloadApk(repo.id, latestApkRelease.release.tagName, primaryApk, latestApkRelease.assets)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = studio.statusUpdate,
                                        contentColor = studio.onStatusUpdate
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 13.dp)
                                ) {
                                    Icon(Icons.Rounded.SystemUpdate, null, modifier = Modifier.size(19.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (canAct) {
                                            "Update v${SemVer.normalize(status.installedVersion)} → ${status.latestTag}"
                                        } else {
                                            "No APK asset for ${status.latestTag}"
                                        }
                                    )
                                }
                            }

                            is AppInstallStatus.DownloadedReady -> Button(
                                onClick = { onInstallApk(status.filePath) },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 13.dp)
                            ) {
                                Icon(Icons.Rounded.InstallMobile, null, modifier = Modifier.size(19.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Install ${status.latestTag}")
                            }

                            is AppInstallStatus.InstalledUpToDate -> {
                                val isSelf = status.packageName == context.packageName
                                Button(
                                    onClick = { if (!isSelf) onLaunchApp(status.packageName) },
                                    enabled = !isSelf,
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 13.dp)
                                ) {
                                    Icon(Icons.Rounded.Android, null, modifier = Modifier.size(19.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (isSelf) {
                                            "Current App (v${SemVer.normalize(status.installedVersion)})"
                                        } else {
                                            "Open Installed App (v${SemVer.normalize(status.installedVersion)})"
                                        }
                                    )
                                }
                            }

                            else -> if (primaryApk != null && latestApkRelease != null) {
                                Button(
                                    onClick = { onDownloadApk(repo.id, latestApkRelease.release.tagName, primaryApk, latestApkRelease.assets) },
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 13.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(19.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Download ${latestApkRelease.release.tagName} (${Formatters.formatBytes(primaryApk.size)})")
                                }
                            }
                        }

                        val readySha = when (status) {
                            is AppInstallStatus.DownloadedReady -> Triple(status.verificationStatus, status.verificationSource, status.sha256)
                            is AppInstallStatus.UpdateAvailable -> if (status.downloadedFilePath != null) Triple(status.verificationStatus, status.verificationSource, status.sha256) else null
                            else -> null
                        }
                        if (readySha != null && readySha.first != null) {
                            val (vStatus, vSource, vHash) = readySha
                            StudioCard(
                                onClick = if (!vHash.isNullOrBlank()) {
                                    {
                                        scope.launch {
                                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("SHA-256", vHash)))
                                        }
                                        onMessage("SHA-256 copied")
                                    }
                                } else null,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        tint = when (vStatus) {
                                            ApkVerificationStatus.VERIFIED -> studio.statusLive
                                            ApkVerificationStatus.UNAVAILABLE -> studio.statusUpdate
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when (vStatus) {
                                                ApkVerificationStatus.VERIFIED ->
                                                    "SHA-256 Verified · ${vSource ?: "GitHub"}"
                                                ApkVerificationStatus.UNAVAILABLE ->
                                                    "No SHA-256 checksum published for this release"
                                                else ->
                                                    "SHA-256 verification skipped in Settings"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (!vHash.isNullOrBlank()) {
                                            Text(
                                                text = "sha256:${ApkChecksumVerifier.shortDigest(vHash)} (tap to copy)",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val externalHomepage = repo.homepage.trim().takeIf {
                        !repo.isWebApp &&
                            (it.startsWith("https://", ignoreCase = true) ||
                                it.startsWith("http://", ignoreCase = true)) &&
                            !it.equals(repo.htmlUrl, ignoreCase = true)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenExternal(repo.htmlUrl) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GitHub")
                        }
                        if (externalHomepage != null) {
                            OutlinedButton(
                                onClick = { onOpenExternal(externalHomepage) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_open_website_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Website")
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Clone URL", "${repo.htmlUrl}.git")))
                                    }
                                    onMessage("Clone URL copied")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy URL")
                            }
                        }
                    }

                    // Optional package linking bar for APK / Android repos
                    if (primaryApk != null || repo.hasApkAsset || !meta?.trackedApk?.packageName.isNullOrBlank()) {
                        StudioCard(
                            onClick = {
                                pkgInput = meta?.trackedApk?.packageName.orEmpty()
                                showLinkDialog = true
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = meta?.trackedApk?.packageName?.takeIf { it.isNotBlank() }
                                            ?: "Link installed Android package",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = meta?.trackedApk?.installedVersionName?.let { "Detected v${SemVer.normalize(it)} on device" }
                                            ?: "Tap to connect an already-installed APK for update tracking",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Segmented Tabs: README / Releases
            item {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                ) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = {
                            if (selectedTab != 0) haptics.tick()
                            selectedTab = 0
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = { Icon(Icons.Outlined.Description, null, modifier = Modifier.size(16.dp)) }
                    ) {
                        Text("README")
                    }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = {
                            if (selectedTab != 1) haptics.tick()
                            selectedTab = 1
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = { Icon(Icons.Outlined.NewReleases, null, modifier = Modifier.size(16.dp)) }
                    ) {
                        Text("Releases (${detailState.releases.size})")
                    }
                }
            }

            if (selectedTab == 0) {
                item {
                    StudioCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp)
                    ) {
                        when {
                            detailState.isLoadingReadme && detailState.readmeMarkdown.isBlank() -> {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ShimmerBlock(modifier = Modifier.fillMaxWidth(0.6f), height = 22.dp)
                                    ShimmerBlock(modifier = Modifier.fillMaxWidth(), height = 14.dp)
                                    ShimmerBlock(modifier = Modifier.fillMaxWidth(0.9f), height = 14.dp)
                                    ShimmerBlock(modifier = Modifier.fillMaxWidth(0.75f), height = 14.dp)
                                }
                            }
                            detailState.readmeError != null && detailState.readmeMarkdown.isBlank() -> {
                                Text(
                                    text = detailState.readmeError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = studio.statusError
                                )
                            }
                            detailState.readmeMarkdown.isBlank() -> {
                                Text(
                                    text = "No README found in this repository.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            else -> {
                                MarkdownView(
                                    markdown = detailState.readmeMarkdown,
                                    onLinkClick = handleDocLink
                                )
                            }
                        }
                    }
                }
            } else {
                if (detailState.releasesError != null) {
                    item {
                        StudioCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 840.dp),
                            containerColor = studio.statusError.copy(alpha = 0.12f),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = detailState.releasesError,
                                style = MaterialTheme.typography.bodySmall,
                                color = studio.statusError
                            )
                        }
                    }
                }
                if (detailState.releases.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Outlined.NewReleases,
                            title = if (detailState.isLoadingReleases) "Checking releases…" else "No published releases",
                            subtitle = detailState.releasesError
                                ?: "This repository doesn't have any GitHub Releases published yet."
                        )
                    }
                } else {
                    items(detailState.releases, key = { it.release.id }) { rel ->
                        ReleaseItemCard(
                            releaseWithAssets = rel,
                            onDownloadApk = { asset -> onDownloadApk(repo.id, rel.release.tagName, asset, rel.assets) },
                            onOpenAsset = { asset -> onOpenExternal(asset.downloadUrl) },
                            onOpenReleasePage = { onOpenExternal(rel.release.htmlUrl) },
                            onLinkClick = handleDocLink,
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseItemCard(
    releaseWithAssets: ReleaseWithAssets,
    onDownloadApk: (CachedReleaseAsset) -> Unit,
    onOpenAsset: (CachedReleaseAsset) -> Unit,
    onOpenReleasePage: () -> Unit,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val rel = releaseWithAssets.release
    val studio = LocalStudioColors.current
    var expanded by remember { mutableStateOf(false) }

    val haptics = rememberStudioHaptics()
    StudioCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = StudioMotion.SizeSpring)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptics.tick()
                    expanded = !expanded
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = rel.tagName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    if (rel.isPrerelease) {
                        StatusPill("PRE-RELEASE", studio.statusUpdate)
                    }
                }
                Text(
                    text = "${rel.name} · ${Formatters.formatDateShort(rel.publishedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse release notes" else "Expand release notes",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (releaseWithAssets.assets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                releaseWithAssets.assets.forEach { asset ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        onClick = { if (asset.isApk) onDownloadApk(asset) else onOpenAsset(asset) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (asset.isApk) Icons.Rounded.Android else Icons.Rounded.Download,
                                contentDescription = null,
                                tint = if (asset.isApk) studio.statusLive else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = asset.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val hasHash = remember(asset, releaseWithAssets.assets) {
                                    asset.isApk && ApkChecksumVerifier.hasPotentialChecksum(asset, releaseWithAssets.assets)
                                }
                                Text(
                                    text = "${Formatters.formatBytes(asset.size)} · ${Formatters.formatCount(asset.downloadCount)} dl" +
                                        if (hasHash) " · SHA-256" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasHash) studio.statusLive else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (asset.isApk) "GET" else "OPEN",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = expanded && rel.body.isNotBlank()) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                Spacer(modifier = Modifier.height(10.dp))
                MarkdownView(markdown = rel.body, onLinkClick = onLinkClick)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        TextButton(
            onClick = onOpenReleasePage,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("View on GitHub", style = MaterialTheme.typography.labelLarge)
        }
    }
}
