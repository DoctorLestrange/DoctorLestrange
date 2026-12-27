package com.doctorlestrange.store.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.doctorlestrange.store.R
import com.doctorlestrange.store.data.remote.GitHubClient
import com.doctorlestrange.store.domain.AppInstallStatus
import com.doctorlestrange.store.domain.RepoWithMeta
import com.doctorlestrange.store.domain.StoreFilter
import com.doctorlestrange.store.ui.components.EmptyStateView
import com.doctorlestrange.store.ui.components.LanguageDotLabel
import com.doctorlestrange.store.ui.components.LoadingRepoListSkeleton
import com.doctorlestrange.store.ui.components.SectionHeader
import com.doctorlestrange.store.ui.components.StatusPill
import com.doctorlestrange.store.ui.components.StudioCard
import com.doctorlestrange.store.ui.components.SyncBanner
import com.doctorlestrange.store.ui.theme.JetBrainsMonoFontFamily
import com.doctorlestrange.store.ui.theme.LocalStudioColors
import com.doctorlestrange.store.ui.theme.rememberStudioHaptics
import com.doctorlestrange.store.ui.viewmodel.HomeUiState
import com.doctorlestrange.store.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRepo: (Long) -> Unit,
    onLaunchWebApp: (Long?, String, String) -> Unit,
    onOpenExternal: (String) -> Unit,
    onNavigateToStore: (StoreFilter) -> Unit,
    onNavigateToWeb: () -> Unit,
    onNavigateToRepos: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val studio = LocalStudioColors.current
    val haptics = rememberStudioHaptics()
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_hero)
    } else null

    PullToRefreshBox(
        isRefreshing = uiState.isSyncing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (uiState.isSyncing) {
                                    "Syncing with GitHub…"
                                } else {
                                    uiState.profile?.let { "Synced ${Formatters.formatRelativeMillis(it.lastSyncedAt)}" }
                                        ?: "github.com/DoctorLestrange"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onRefresh()
                            },
                            enabled = !uiState.isSyncing,
                            modifier = Modifier.testTag("home_refresh_button")
                        ) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.action_refresh),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Sync banner
            if (uiState.syncBanner !is com.doctorlestrange.store.domain.SyncBannerState.None) {
                item {
                    SyncBanner(
                        state = uiState.syncBanner,
                        onOpenSettings = onOpenSettings,
                        onRetry = onRefresh,
                        onDismiss = onDismissBanner,
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }
            }

            // Hero Studio Profile Card
            item {
                val heroShape = RoundedCornerShape(22.dp)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .clip(heroShape),
                    shape = heroShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, studio.hairline)
                ) {
                    Box {
                        AsyncImage(
                            model = R.drawable.img_studio_hero,
                            contentDescription = stringResource(R.string.content_desc_hero_bg),
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .clip(heroShape)
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = if (studio.isDark) {
                                            listOf(
                                                Color(0xFF0E1117).copy(alpha = 0.72f),
                                                Color(0xFF0E1117).copy(alpha = 0.90f)
                                            )
                                        } else {
                                            listOf(
                                                Color(0xFF141923).copy(alpha = 0.80f),
                                                Color(0xFF141923).copy(alpha = 0.93f)
                                            )
                                        }
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val heroAccent = if (studio.isDark) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                lerp(MaterialTheme.colorScheme.primary, Color.White, 0.52f)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1E2430))
                                        .border(1.5.dp, heroAccent.copy(alpha = 0.75f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = uiState.profile?.avatarUrl?.takeIf { it.isNotBlank() }
                                            ?: R.drawable.ic_doctor_emblem,
                                        contentDescription = stringResource(R.string.content_desc_avatar),
                                        placeholder = painterResource(R.drawable.ic_doctor_emblem),
                                        error = painterResource(R.drawable.ic_doctor_emblem),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = uiState.profile?.name ?: "DoctorLestrange",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color(0xFFF0F3F8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${uiState.profile?.login ?: GitHubClient.GITHUB_USERNAME}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = heroAccent
                                    )
                                    val profileLocation = uiState.profile?.location?.takeIf { it.isNotBlank() }
                                    if (profileLocation != null) {
                                        Text(
                                            text = profileLocation,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFB5BECC),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Text(
                                text = uiState.profile?.bio?.takeIf { it.isNotBlank() }
                                    ?: if (uiState.isSyncing) "Loading profile from GitHub…" else "GitHub profile loaded on demand.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFD0D6E1),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptics.confirm()
                                        onLaunchWebApp(null, "DoctorLestrange", GitHubClient.PORTFOLIO_URL)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("launch_portfolio_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RocketLaunch,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Launch Site", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        onOpenExternal(GitHubClient.GITHUB_PROFILE_URL)
                                    },
                                    modifier = Modifier.weight(1f),
                                    border = BorderStroke(1.dp, Color(0xFF475166)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = Color(0xFFE6E9EF)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("GitHub", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Stats Strip (2x2 grid so every number breathes nicely on compact phones)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(
                            label = "Repositories",
                            value = Formatters.formatCount(uiState.homeStats.totalRepos),
                            icon = Icons.Outlined.FolderCopy,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onNavigateToRepos,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Live Web Apps",
                            value = Formatters.formatCount(uiState.homeStats.liveWebApps),
                            icon = Icons.Outlined.Public,
                            tint = studio.statusLive,
                            onClick = onNavigateToWeb,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(
                            label = "Android Apps",
                            value = Formatters.formatCount(uiState.homeStats.apkAppsCount),
                            icon = Icons.Outlined.Android,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = { onNavigateToStore(StoreFilter.ALL) },
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "GitHub Stars",
                            value = Formatters.formatCount(uiState.homeStats.totalStars),
                            icon = Icons.Outlined.StarBorder,
                            tint = studio.statusUpdate,
                            onClick = onNavigateToRepos,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Updates Available Banner
            if (uiState.homeStats.updatesCount > 0) {
                item {
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        StudioCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 840.dp)
                                .testTag("updates_alert_banner"),
                            onClick = { onNavigateToStore(StoreFilter.UPDATES) },
                            containerColor = studio.statusUpdate.copy(alpha = 0.12f),
                            borderColor = studio.statusUpdate.copy(alpha = 0.42f),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(studio.statusUpdate.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = studio.statusUpdate,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${uiState.homeStats.updatesCount} app update${if (uiState.homeStats.updatesCount > 1) "s" else ""} ready",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Newer GitHub releases detected for your installed apps.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = studio.statusUpdate,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Initial Loading Skeleton
            if (uiState.isEmpty && uiState.isSyncing) {
                item {
                    LoadingRepoListSkeleton(modifier = Modifier.widthIn(max = 840.dp))
                }
            } else if (uiState.isEmpty && !uiState.isSyncing) {
                item {
                    EmptyStateView(
                        icon = Icons.Outlined.FolderCopy,
                        title = "No repositories loaded yet",
                        subtitle = "Connect to the internet and tap Retry to fetch DoctorLestrange's live GitHub repositories.",
                        actionLabel = "Retry Sync",
                        onActionClick = onRefresh
                    )
                }
            } else {
                // Live Web Apps Quick Launch Strip
                if (uiState.webApps.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Live Web Apps",
                            subtitle = "Launch natively without browser bars",
                            actionLabel = "See all",
                            onActionClick = onNavigateToWeb,
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    item {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 840.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = uiState.webApps.take(8),
                                key = { it.repo.id },
                                contentType = { "quick_web" }
                            ) { item ->
                                QuickWebAppCard(
                                    item = item,
                                    onLaunch = {
                                        item.repo.pagesUrl?.let { url ->
                                            onLaunchWebApp(
                                                item.repo.id,
                                                item.repo.name,
                                                url
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Recently Updated Repositories
                item {
                    SectionHeader(
                        title = "Recently Updated",
                        subtitle = "Fresh commits across DoctorLestrange repos",
                        actionLabel = "Browse",
                        onActionClick = onNavigateToRepos,
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }

                items(
                    items = uiState.recentRepos,
                    key = { it.repo.id },
                    contentType = { "compact_repo" }
                ) { item ->
                    CompactRepoRowCard(
                        item = item,
                        onClick = { onOpenRepo(item.repo.id) },
                        modifier = Modifier
                            .animateItem()
                            .widthIn(max = 840.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    StudioCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickWebAppCard(
    item: RepoWithMeta,
    onLaunch: () -> Unit
) {
    val studio = LocalStudioColors.current
    StudioCard(
        modifier = Modifier
            .width(196.dp)
            .testTag("quick_web_${item.repo.name}"),
        onClick = onLaunch,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
            StatusPill(text = "LIVE", color = studio.statusLive, leadingDot = true)
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = item.repo.name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = item.repo.description.ifBlank { "GitHub Pages web app" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.heightIn(min = 32.dp)
        )
    }
}

@Composable
private fun CompactRepoRowCard(
    item: RepoWithMeta,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    StudioCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.repo.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.repo.isWebApp) {
                    StatusPill(text = "WEB", color = studio.statusLive)
                }
                if (item.hasApkRelease) {
                    val color = if (item.installStatus is AppInstallStatus.UpdateAvailable) {
                        studio.statusUpdate
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    StatusPill(text = "APK", color = color)
                }
            }
        }
        if (item.repo.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.repo.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LanguageDotLabel(item.repo.language)
            if (item.repo.stargazersCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = studio.statusUpdate,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = Formatters.formatCount(item.repo.stargazersCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = Formatters.formatRelativeTime(item.repo.pushedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
