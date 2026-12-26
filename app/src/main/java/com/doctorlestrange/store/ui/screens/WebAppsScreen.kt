package com.doctorlestrange.store.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.doctorlestrange.store.R
import com.doctorlestrange.store.data.remote.GitHubClient
import com.doctorlestrange.store.domain.RepoWithMeta
import com.doctorlestrange.store.ui.components.EmptyStateView
import com.doctorlestrange.store.ui.components.LanguageDotLabel
import com.doctorlestrange.store.ui.components.SectionHeader
import com.doctorlestrange.store.ui.components.StatusPill
import com.doctorlestrange.store.ui.components.StudioCard
import com.doctorlestrange.store.ui.theme.LocalStudioColors
import com.doctorlestrange.store.ui.theme.StatusLiveDark
import com.doctorlestrange.store.ui.theme.rememberStudioHaptics
import com.doctorlestrange.store.ui.viewmodel.WebAppsUiState
import com.doctorlestrange.store.util.Formatters

@Composable
fun WebAppsScreen(
    uiState: WebAppsUiState,
    onLaunchWebApp: (Long?, String, String) -> Unit,
    onTogglePin: (Long, Boolean) -> Unit,
    onOpenRepo: (Long) -> Unit,
    onRefresh: () -> Unit
) {
    val studio = LocalStudioColors.current
    val haptics = rememberStudioHaptics()
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_hero)
    } else null

    val recentlyLaunched = uiState.recentlyLaunched

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("web_apps_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
            ) {
                Text(
                    text = "Web Apps",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Chromeless full-screen GitHub Pages launcher",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Featured Studio Portfolio Site
        item {
            val shape = RoundedCornerShape(20.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .clip(shape),
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, studio.statusLive.copy(alpha = 0.35f))
            ) {
                Box {
                    AsyncImage(
                        model = R.drawable.img_studio_hero,
                        contentDescription = stringResource(R.string.content_desc_hero_bg),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFF0E1319).copy(alpha = 0.94f),
                                        Color(0xFF0E1319).copy(alpha = 0.72f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusPill(text = "OFFICIAL HUB", color = StatusLiveDark, leadingDot = true)
                        Text(
                            text = stringResource(R.string.studio_site_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color(0xFFF0F3F8)
                        )
                        Text(
                            text = stringResource(R.string.studio_site_subtitle),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFB7C2D1)
                        )
                        Button(
                            onClick = {
                                haptics.confirm()
                                onLaunchWebApp(null, "DoctorLestrange", GitHubClient.PORTFOLIO_URL)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = studio.statusLive,
                                contentColor = studio.onStatusLive
                            ),
                            modifier = Modifier.testTag("launch_official_site_button")
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Launch Native View")
                        }
                    }
                }
            }
        }

        // Recently Launched strip
        if (recentlyLaunched.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recently Launched",
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }
            item {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(recentlyLaunched, key = { "recent_${it.repo.id}" }) { item ->
                        StudioCard(
                            onClick = {
                                item.repo.pagesUrl?.let { url ->
                                    onLaunchWebApp(item.repo.id, item.repo.name, url)
                                }
                            },
                            modifier = Modifier.width(164.dp),
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Text(
                                text = item.repo.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = Formatters.formatRelativeMillis(item.repo.lastLaunchedAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "All Live Sites",
                subtitle = "${uiState.webApps.size} GitHub Pages & hosted apps",
                modifier = Modifier.widthIn(max = 840.dp)
            )
        }

        if (uiState.webApps.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Outlined.Public,
                    title = "No GitHub Pages apps yet",
                    subtitle = "Pull or tap Refresh to fetch repositories with GitHub Pages enabled.",
                    actionLabel = "Refresh",
                    onActionClick = onRefresh
                )
            }
        } else {
            items(
                items = uiState.webApps,
                key = { it.repo.id },
                contentType = { "web_app" }
            ) { item ->
                WebAppItemCard(
                    item = item,
                    onLaunch = {
                        item.repo.pagesUrl?.let { url ->
                            onLaunchWebApp(item.repo.id, item.repo.name, url)
                        }
                    },
                    onTogglePin = {
                        haptics.toggle(!item.repo.isPinned)
                        onTogglePin(item.repo.id, item.repo.isPinned)
                    },
                    onOpenRepo = { onOpenRepo(item.repo.id) },
                    modifier = Modifier
                        .animateItem()
                        .widthIn(max = 840.dp)
                )
            }
        }
    }
}

@Composable
private fun WebAppItemCard(
    item: RepoWithMeta,
    onLaunch: () -> Unit,
    onTogglePin: () -> Unit,
    onOpenRepo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    val displayHost = (item.repo.pagesUrl ?: "").removePrefix("https://").removePrefix("http://").trimEnd('/')

    StudioCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("web_app_card_${item.repo.name}"),
        onClick = onLaunch,
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 6.dp, bottom = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(studio.statusLive.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = studio.statusLive,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.repo.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = displayHost,
                    style = MaterialTheme.typography.labelSmall,
                    color = studio.statusLive,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (item.repo.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(R.string.content_desc_pin),
                    tint = if (item.repo.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (item.repo.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.repo.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LanguageDotLabel(item.repo.language)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onOpenRepo,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                Surface(
                    onClick = onLaunch,
                    shape = RoundedCornerShape(10.dp),
                    color = studio.statusLive.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Launch",
                        style = MaterialTheme.typography.labelLarge,
                        color = studio.statusLive,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}
