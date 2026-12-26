package com.doctorlestrange.store.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.doctorlestrange.store.R
import com.doctorlestrange.store.domain.RepoSortOrder
import com.doctorlestrange.store.domain.RepoWithMeta
import com.doctorlestrange.store.ui.components.EmptyStateView
import com.doctorlestrange.store.ui.components.LanguageDotLabel
import com.doctorlestrange.store.ui.components.LoadingRepoListSkeleton
import com.doctorlestrange.store.ui.components.StatusPill
import com.doctorlestrange.store.ui.components.StudioCard
import com.doctorlestrange.store.ui.theme.LocalStudioColors
import com.doctorlestrange.store.ui.theme.rememberStudioHaptics
import com.doctorlestrange.store.ui.viewmodel.ReposUiState
import com.doctorlestrange.store.util.Formatters

@Composable
fun ReposScreen(
    uiState: ReposUiState,
    onQueryChange: (String) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onToggleHasPages: () -> Unit,
    onToggleHasReleases: () -> Unit,
    onSelectSort: (RepoSortOrder) -> Unit,
    onClearFilters: () -> Unit,
    onOpenRepo: (Long) -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val haptics = rememberStudioHaptics()
    val filter = uiState.repoFilter
    val hasActiveFilters = filter.query.isNotBlank() ||
        filter.selectedLanguage != null ||
        filter.onlyWithPages ||
        filter.onlyWithReleases

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("repos_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                Column {
                    Text(
                        text = "Repositories",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${uiState.filteredRepos.size} of ${uiState.totalRepos} shown",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(
                        onClick = {
                            haptics.tap()
                            sortMenuExpanded = true
                        },
                        modifier = Modifier.testTag("repos_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort repositories",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        RepoSortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = order.label,
                                        color = if (filter.sortOrder == order) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                onClick = {
                                    haptics.tick()
                                    onSelectSort(order)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = filter.query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text("Search name, topic, or language…", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (filter.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.content_desc_clear_search),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = LocalStudioColors.current.hairline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .testTag("repos_search_input")
            )
        }

        // Filter chips row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = filter.onlyWithPages,
                    onClick = {
                        haptics.tick()
                        onToggleHasPages()
                    },
                    label = { Text("Web App") }
                )
                FilterChip(
                    selected = filter.onlyWithReleases,
                    onClick = {
                        haptics.tick()
                        onToggleHasReleases()
                    },
                    label = { Text("Has Release") }
                )
                uiState.availableLanguages.forEach { lang ->
                    FilterChip(
                        selected = filter.selectedLanguage.equals(lang, ignoreCase = true),
                        onClick = {
                            haptics.tick()
                            onSelectLanguage(lang)
                        },
                        label = { Text(lang) }
                    )
                }
                if (hasActiveFilters) {
                    TextButton(onClick = {
                        haptics.tap()
                        onClearFilters()
                    }) {
                        Text("Reset")
                    }
                }
            }
        }

        if (uiState.allReposEmpty && uiState.isSyncing) {
            item {
                LoadingRepoListSkeleton(modifier = Modifier.widthIn(max = 840.dp))
            }
        } else if (uiState.filteredRepos.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Outlined.SearchOff,
                    title = "No matching repositories",
                    subtitle = "Try adjusting your search or clearing the active filters.",
                    actionLabel = if (hasActiveFilters) "Clear Filters" else null,
                    onActionClick = if (hasActiveFilters) onClearFilters else null
                )
            }
        } else {
            items(
                items = uiState.filteredRepos,
                key = { it.repo.id },
                contentType = { "repo" }
            ) { item ->
                RepoExplorerCard(
                    item = item,
                    compact = uiState.cardDensity == com.doctorlestrange.store.ui.theme.CardDensity.COMPACT,
                    onClick = { onOpenRepo(item.repo.id) },
                    modifier = Modifier
                        .animateItem()
                        .widthIn(max = 840.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepoExplorerCard(
    item: RepoWithMeta,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    val r = item.repo

    StudioCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("repo_card_${r.name}"),
        onClick = onClick,
        contentPadding = PaddingValues(if (compact) 12.dp else 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = r.name,
                style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (r.isArchived) StatusPill("ARCHIVED", studio.statusArchived)
                if (r.isFork) StatusPill("FORK", studio.statusArchived)
                if (r.isWebApp) StatusPill("WEB", studio.statusLive, leadingDot = true)
                if (item.hasApkRelease) {
                    StatusPill("APK", MaterialTheme.colorScheme.primary)
                } else if (item.hasAnyRelease) {
                    StatusPill("REL", MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (r.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))
            Text(
                text = r.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!compact && item.topics.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item.topics.take(4).forEach { topic ->
                    StatusPill(text = topic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(modifier = Modifier.height(if (compact) 8.dp else 12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LanguageDotLabel(r.language)
            if (r.stargazersCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.Star, null, tint = studio.statusUpdate, modifier = Modifier.size(13.dp))
                    Text(
                        text = Formatters.formatCount(r.stargazersCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (r.forksCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.ForkRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                    Text(
                        text = Formatters.formatCount(r.forksCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            r.latestReleaseTag?.let { tag ->
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = Formatters.formatRelativeTime(r.pushedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
