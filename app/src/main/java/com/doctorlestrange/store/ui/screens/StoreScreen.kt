package com.doctorlestrange.store.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import com.doctorlestrange.store.data.repository.DeviceInstalledApp
import com.doctorlestrange.store.domain.ApkChecksumVerifier
import com.doctorlestrange.store.domain.ApkVerificationStatus
import com.doctorlestrange.store.domain.AppInstallStatus
import com.doctorlestrange.store.domain.DownloadState
import com.doctorlestrange.store.domain.RepoWithMeta
import com.doctorlestrange.store.domain.SemVer
import com.doctorlestrange.store.domain.StoreFilter
import com.doctorlestrange.store.domain.SyncBannerState
import com.doctorlestrange.store.ui.components.EmptyStateView
import com.doctorlestrange.store.ui.components.InstalledAppPickerDialog
import com.doctorlestrange.store.ui.components.StatusPill
import com.doctorlestrange.store.ui.components.StudioCard
import com.doctorlestrange.store.ui.components.SyncBanner
import com.doctorlestrange.store.ui.theme.LocalStudioColors
import com.doctorlestrange.store.ui.theme.StudioMotion
import com.doctorlestrange.store.ui.theme.rememberStudioHaptics
import com.doctorlestrange.store.ui.viewmodel.StoreUiState
import com.doctorlestrange.store.util.Formatters

@Composable
fun StoreScreen(
    uiState: StoreUiState,
    downloads: Map<Long, DownloadState>,
    deviceApps: List<DeviceInstalledApp>,
    isScanningApps: Boolean,
    onSelectFilter: (StoreFilter) -> Unit,
    onCheckReleases: () -> Unit,
    onLoadDeviceApps: () -> Unit,
    onLinkPackage: (Long, String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    onOpenRepo: (Long) -> Unit,
    onDownloadApk: (Long, String, CachedReleaseAsset, List<CachedReleaseAsset>) -> Unit,
    onCancelDownload: (Long) -> Unit,
    onInstallApk: (String) -> Unit,
    onLaunchApp: (String) -> Unit
) {
    val studio = LocalStudioColors.current
    val haptics = rememberStudioHaptics()
    var showChooseRepoDialog by remember { mutableStateOf(false) }
    var repoToLink by remember { mutableStateOf<RepoWithMeta?>(null) }

    if (showChooseRepoDialog) {
        val candidates = remember(uiState.storeApps) {
            uiState.storeApps.sortedBy { it.repo.name.lowercase() }
        }
        AlertDialog(
            onDismissRequest = { showChooseRepoDialog = false },
            title = { Text("Select Android App to Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (candidates.isEmpty()) {
                            "No Android APK repositories found yet. Tap Check Updates to scan GitHub releases."
                        } else {
                            "Choose which Android app repository matches an app installed on your device so updates are tracked."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (candidates.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                            items(candidates, key = { it.repo.id }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            showChooseRepoDialog = false
                                            repoToLink = item
                                            onLoadDeviceApps()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = item.repo.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!item.trackedApk?.packageName.isNullOrBlank()) {
                                        StatusPill("LINKED", studio.statusLive)
                                    }
                                }
                                HorizontalDivider(color = studio.hairline, thickness = 0.5.dp)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showChooseRepoDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    repoToLink?.let { target ->
        InstalledAppPickerDialog(
            title = "Link App to ${target.repo.name}",
            installedApps = deviceApps,
            isLoading = isScanningApps,
            linkedPackage = target.trackedApk?.packageName,
            onSelect = { app ->
                onLinkPackage(target.repo.id, app.packageName)
                repoToLink = null
            },
            onDismiss = { repoToLink = null }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("store_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Store",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${uiState.homeStats.apkAppsCount} apps · ${uiState.homeStats.installedCount} installed · ${uiState.homeStats.updatesCount} updates",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onCheckReleases,
                    enabled = !uiState.isCheckingReleases,
                    modifier = Modifier.testTag("store_check_releases_button")
                ) {
                    if (uiState.isCheckingReleases) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Check releases for updates",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Check Updates & Link Installed App quick actions
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        haptics.confirm()
                        onCheckReleases()
                    },
                    enabled = !uiState.isCheckingReleases && !isScanningApps,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("store_scan_updates_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (uiState.isCheckingReleases || isScanningApps) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Check Updates", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        showChooseRepoDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("store_link_app_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Link Installed", maxLines = 1)
                }
            }
        }

        if (uiState.syncBanner !is SyncBannerState.None) {
            item {
                SyncBanner(
                    state = uiState.syncBanner,
                    onOpenSettings = onOpenSettings,
                    onRetry = onCheckReleases,
                    onDismiss = onDismissBanner,
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StoreFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        StoreFilter.ALL -> uiState.storeApps.size
                        StoreFilter.UPDATES -> uiState.homeStats.updatesCount
                        StoreFilter.INSTALLED -> uiState.homeStats.installedCount
                        StoreFilter.AVAILABLE -> uiState.homeStats.availableCount
                    }
                    val selected = uiState.storeFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics.tick()
                            onSelectFilter(filter)
                        },
                        label = {
                            Text(
                                text = "${filter.label} ($count)",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (filter == StoreFilter.UPDATES && uiState.homeStats.updatesCount > 0) {
                                studio.statusUpdate.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            selectedLabelColor = if (filter == StoreFilter.UPDATES && uiState.homeStats.updatesCount > 0) {
                                studio.statusUpdate
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        ),
                        modifier = Modifier.testTag("store_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        // App list
        if (uiState.filteredStoreApps.isEmpty()) {
            item {
                val (title, subtitle) = when (uiState.storeFilter) {
                    StoreFilter.UPDATES -> "Everything is up to date" to "All tracked apps installed on your device match their latest GitHub release."
                    StoreFilter.INSTALLED -> "No tracked installs yet" to "Install an APK from here or link an already-installed app's package ID from its Repo Detail page."
                    StoreFilter.AVAILABLE -> "No new apps available" to "Tap refresh to scan GitHub releases for new .apk builds."
                    StoreFilter.ALL -> "No Android APK releases found" to "Tap the refresh button to scan repositories for published .apk release assets. If API quota is low, add a token in Settings."
                }
                EmptyStateView(
                    icon = Icons.Outlined.Android,
                    title = title,
                    subtitle = subtitle,
                    actionLabel = if (uiState.storeFilter == StoreFilter.ALL) "Check Releases" else "Show All",
                    onActionClick = {
                        if (uiState.storeFilter == StoreFilter.ALL) onCheckReleases()
                        else onSelectFilter(StoreFilter.ALL)
                    }
                )
            }
        } else {
            items(
                items = uiState.filteredStoreApps,
                key = { it.repo.id },
                contentType = { "store_app" }
            ) { item ->
                StoreAppCard(
                    item = item,
                    verifyHashEnabled = uiState.verifyApkHash,
                    downloadState = downloads[item.repo.id] ?: DownloadState.Idle,
                    onOpenRepo = { onOpenRepo(item.repo.id) },
                    onDownload = {
                        val asset = item.primaryApkAsset
                        val tag = item.latestRelease?.tagName
                        if (asset != null && tag != null) {
                            haptics.confirm()
                            onDownloadApk(item.repo.id, tag, asset, item.latestAssets)
                        }
                    },
                    onCancel = {
                        haptics.tap()
                        onCancelDownload(item.repo.id)
                    },
                    onInstall = { path ->
                        haptics.confirm()
                        onInstallApk(path)
                    },
                    onLaunch = { pkg ->
                        haptics.confirm()
                        onLaunchApp(pkg)
                    },
                    modifier = Modifier
                        .animateItem()
                        .widthIn(max = 840.dp)
                )
            }
        }

        // Transparent note about sideload detection
        item {
            StudioCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = "Downloaded APKs are checked against GitHub SHA-256 digests or release .sha256 files when enabled in Settings, and Android always verifies APK signing certificates before install.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun StoreAppCard(
    item: RepoWithMeta,
    verifyHashEnabled: Boolean,
    downloadState: DownloadState,
    onOpenRepo: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onInstall: (String) -> Unit,
    onLaunch: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    val selfPackage = LocalContext.current.packageName
    val apkAsset = item.primaryApkAsset
    val status = item.installStatus

    StudioCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = StudioMotion.SizeSpring)
            .testTag("store_app_${item.repo.name}"),
        onClick = onOpenRepo,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        when (status) {
                            is AppInstallStatus.UpdateAvailable -> studio.statusUpdate.copy(alpha = 0.16f)
                            is AppInstallStatus.InstalledUpToDate -> studio.statusLive.copy(alpha = 0.16f)
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = null,
                    tint = when (status) {
                        is AppInstallStatus.UpdateAvailable -> studio.statusUpdate
                        is AppInstallStatus.InstalledUpToDate -> studio.statusLive
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.repo.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (status) {
                        is AppInstallStatus.UpdateAvailable -> StatusPill(
                            text = "v${SemVer.normalize(status.installedVersion)} → ${status.latestTag}",
                            color = studio.statusUpdate,
                            icon = Icons.Rounded.SystemUpdate
                        )
                        is AppInstallStatus.InstalledUpToDate -> StatusPill(
                            text = "Installed · v${SemVer.normalize(status.installedVersion)}",
                            color = studio.statusLive,
                            icon = Icons.Rounded.CheckCircle
                        )
                        is AppInstallStatus.DownloadedReady -> StatusPill(
                            text = "Ready · ${status.latestTag}",
                            color = MaterialTheme.colorScheme.primary,
                            icon = Icons.Rounded.InstallMobile
                        )
                        is AppInstallStatus.Available -> StatusPill(
                            text = status.latestTag,
                            color = MaterialTheme.colorScheme.primary
                        )
                        AppInstallStatus.NotAvailable -> Unit
                    }

                    val dlHashStatus = when (status) {
                        is AppInstallStatus.DownloadedReady -> status.verificationStatus
                        is AppInstallStatus.UpdateAvailable -> if (status.downloadedFilePath != null) status.verificationStatus else null
                        else -> null
                    }
                    when (dlHashStatus) {
                        ApkVerificationStatus.VERIFIED -> StatusPill(
                            text = "SHA-256",
                            color = studio.statusLive,
                            icon = Icons.Rounded.VerifiedUser
                        )
                        ApkVerificationStatus.UNAVAILABLE -> StatusPill(
                            text = "NO HASH",
                            color = studio.statusUpdate
                        )
                        else -> if (verifyHashEnabled && apkAsset != null &&
                            ApkChecksumVerifier.hasPotentialChecksum(apkAsset, item.latestAssets)
                        ) {
                            StatusPill(
                                text = "SHA-256",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                icon = Icons.Rounded.Shield
                            )
                        }
                    }
                }
            }
        }

        if (item.repo.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = item.repo.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Metadata line
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (apkAsset != null) {
                Text(
                    text = Formatters.formatBytes(apkAsset.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (apkAsset.downloadCount > 0) {
                    val dlCount = apkAsset.downloadCount
                    Text(
                        text = "${Formatters.formatCount(dlCount)} ${if (dlCount == 1) "download" else "downloads"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            item.latestRelease?.publishedAt?.let { date ->
                Text(
                    text = Formatters.formatDateShort(date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Active Download / Verification Progress
        if (downloadState is DownloadState.Verifying) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = downloadState.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(100.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
        } else if (downloadState is DownloadState.Downloading) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val hasKnownTotal = downloadState.totalBytes > 0L
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (hasKnownTotal) {
                            "Downloading ${(downloadState.progress * 100).toInt()}% · ${Formatters.formatBytes(downloadState.bytesRead)}"
                        } else {
                            "Downloading · ${Formatters.formatBytes(downloadState.bytesRead)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel download",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (hasKnownTotal) {
                    LinearProgressIndicator(
                        progress = { downloadState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(100.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(100.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }
        } else {
            if (downloadState is DownloadState.Failed) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = downloadState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = studio.statusError
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (status) {
                    is AppInstallStatus.UpdateAvailable -> {
                        val isSelf = status.packageName == selfPackage
                        if (status.downloadedFilePath != null) {
                            Button(
                                onClick = { onInstall(status.downloadedFilePath) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = studio.statusUpdate,
                                    contentColor = studio.onStatusUpdate
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.InstallMobile, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Install Update")
                            }
                        } else if (apkAsset != null) {
                            Button(
                                onClick = onDownload,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = studio.statusUpdate,
                                    contentColor = studio.onStatusUpdate
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.SystemUpdate, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Update")
                            }
                        }
                        if (!isSelf) {
                            OutlinedButton(onClick = { onLaunch(status.packageName) }) {
                                Text("Open")
                            }
                        }
                    }

                    is AppInstallStatus.InstalledUpToDate -> {
                        val isSelf = status.packageName == selfPackage
                        Button(
                            onClick = { if (!isSelf) onLaunch(status.packageName) },
                            enabled = !isSelf,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = studio.statusLive,
                                contentColor = studio.onStatusLive
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                if (isSelf) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.OpenInNew,
                                null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSelf) "Current App" else "Open App")
                        }
                        OutlinedButton(onClick = onOpenRepo) {
                            Text("Notes")
                        }
                    }

                    is AppInstallStatus.DownloadedReady -> {
                        Button(
                            onClick = { onInstall(status.filePath) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.InstallMobile, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Install APK")
                        }
                        OutlinedButton(onClick = onDownload) {
                            Text("Re-download")
                        }
                    }

                    is AppInstallStatus.Available -> {
                        Button(
                            onClick = onDownload,
                            enabled = apkAsset != null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (downloadState is DownloadState.Failed) "Retry Download" else "Download APK")
                        }
                        OutlinedButton(onClick = onOpenRepo) {
                            Text("Details")
                        }
                    }

                    AppInstallStatus.NotAvailable -> {
                        OutlinedButton(onClick = onOpenRepo, modifier = Modifier.weight(1f)) {
                            Text("View Repository")
                        }
                    }
                }
            }
        }
    }
}
