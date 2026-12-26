package com.doctorlestrange.store.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.doctorlestrange.store.R
import com.doctorlestrange.store.data.repository.GitHubRepository
import com.doctorlestrange.store.domain.DownloadState
import com.doctorlestrange.store.ui.screens.HomeScreen
import com.doctorlestrange.store.ui.screens.RepoDetailScreen
import com.doctorlestrange.store.ui.screens.ReposScreen
import com.doctorlestrange.store.ui.screens.SettingsScreen
import com.doctorlestrange.store.ui.screens.StoreScreen
import com.doctorlestrange.store.ui.screens.WebAppViewerScreen
import com.doctorlestrange.store.ui.screens.WebAppsScreen
import com.doctorlestrange.store.ui.screens.isSafeHttpsUrl
import com.doctorlestrange.store.ui.screens.isSafeOpenLinkUrl
import com.doctorlestrange.store.ui.theme.LocalStudioColors
import com.doctorlestrange.store.ui.theme.rememberStudioHaptics
import com.doctorlestrange.store.ui.viewmodel.MainViewModel
import com.doctorlestrange.store.ui.viewmodel.RepoDetailViewModel
import com.doctorlestrange.store.ui.viewmodel.UiEvent
import kotlinx.coroutines.launch

object AppRoutes {
    const val HOME = "home"
    const val STORE = "store"
    const val WEB = "web"
    const val REPOS = "repos"
    const val SETTINGS = "settings"
    const val REPO_DETAIL = "repo_detail/{repoId}"
    const val WEB_VIEW = "webview?url={url}&title={title}"

    fun repoDetail(repoId: Long) = "repo_detail/$repoId"
    fun webView(url: String, title: String): String {
        val encUrl = Uri.encode(url)
        val encTitle = Uri.encode(title)
        return "webview?url=$encUrl&title=$encTitle"
    }
}

private data class TopTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val topTabs = listOf(
    TopTab(AppRoutes.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    TopTab(AppRoutes.STORE, R.string.nav_store, Icons.Rounded.Apps, Icons.Outlined.Apps),
    TopTab(AppRoutes.WEB, R.string.nav_web, Icons.Rounded.Public, Icons.Outlined.Public),
    TopTab(AppRoutes.REPOS, R.string.nav_repos, Icons.Rounded.FolderCopy, Icons.Outlined.FolderCopy),
    TopTab(AppRoutes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@Composable
fun DoctorLestrangeApp(
    mainViewModel: MainViewModel,
    repository: GitHubRepository
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Collect ONLY the lightweight badge counter at root so typing, filtering, downloads,
    // and API quota updates never recompose the entire app shell or unrelated tabs.
    val updatesCount by mainViewModel.updatesCount.collectAsStateWithLifecycle()
    var showUnknownSourcesDialog by remember { mutableStateOf(false) }
    var isWideWindow by remember { mutableStateOf(false) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route
    val isTopLevelRoute = topTabs.any { it.route == currentRoute }
    val isWebViewRoute = currentRoute?.startsWith("webview") == true
    val studio = LocalStudioColors.current
    val haptics = rememberStudioHaptics()

    LaunchedEffect(Unit) {
        mainViewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.ApkDownloaded -> {
                    val res = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Install",
                        duration = SnackbarDuration.Long
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        mainViewModel.installApk(event.filePath)
                    }
                }
                UiEvent.ShowUnknownSourcesDialog -> showUnknownSourcesDialog = true
            }
        }
    }

    val openExternal: (String) -> Unit = remember(context, scope, snackbarHostState) {
        { url ->
            if (!isSafeOpenLinkUrl(url)) {
                scope.launch { snackbarHostState.showSnackbar("Unsupported link type") }
            } else {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar("Unable to open link") }
                }
            }
        }
    }

    fun navigateTopTab(route: String) {
        if (currentRoute != route) {
            haptics.tick()
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun launchWebApp(repoId: Long?, title: String, url: String) {
        if (!isSafeHttpsUrl(url)) {
            scope.launch { snackbarHostState.showSnackbar("Only secure HTTPS web apps can be opened") }
            return
        }
        if (repoId != null) mainViewModel.recordLaunch(repoId)
        navController.navigate(AppRoutes.webView(url, title))
    }

    if (showUnknownSourcesDialog) {
        AlertDialog(
            onDismissRequest = { showUnknownSourcesDialog = false },
            title = { Text("Allow App Installs") },
            text = {
                Text(
                    "To install or update DoctorLestrange Android apps directly from GitHub Releases, enable \"Install unknown apps\" for DoctorLestrange in Android Settings, then return and tap Install again."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showUnknownSourcesDialog = false
                    mainViewModel.openUnknownSourcesSettings()
                }) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnknownSourcesDialog = false }) {
                    Text("Not Now")
                }
            }
        )
    }

    val startDestination = remember {
        when (mainViewModel.settings.value.startTab) {
            "store" -> AppRoutes.STORE
            "web" -> AppRoutes.WEB
            "repos" -> AppRoutes.REPOS
            "settings" -> AppRoutes.SETTINGS
            else -> AppRoutes.HOME
        }
    }

    val useRail = isWideWindow && isTopLevelRoute

    // Use onSizeChanged instead of BoxWithConstraints to avoid root-level subcomposition overhead.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                val wide = with(density) { size.width.toDp() } >= 600.dp
                if (wide != isWideWindow) isWideWindow = wide
            }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = if (isWebViewRoute) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = if (isWebViewRoute) {
                        Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    } else {
                        Modifier
                    }
                )
            },
            bottomBar = {
                if (isTopLevelRoute && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        topTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val showUpdateBadge = tab.route == AppRoutes.STORE && updatesCount > 0
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.route) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (showUpdateBadge) {
                                                Badge(
                                                    containerColor = studio.statusUpdate,
                                                    contentColor = studio.onStatusUpdate
                                                ) {
                                                    Text("$updatesCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        topTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val showUpdateBadge = tab.route == AppRoutes.STORE && updatesCount > 0
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.route) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (showUpdateBadge) {
                                                Badge(
                                                    containerColor = studio.statusUpdate,
                                                    contentColor = studio.onStatusUpdate
                                                ) {
                                                    Text("$updatesCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        enterTransition = { fadeIn(animationSpec = tween(140)) },
                        exitTransition = { fadeOut(animationSpec = tween(100)) }
                    ) {
                        composable(AppRoutes.HOME) {
                            val homeState by mainViewModel.homeState.collectAsStateWithLifecycle()
                            HomeScreen(
                                uiState = homeState,
                                onRefresh = { mainViewModel.sync(forceRefresh = true) },
                                onOpenSettings = { navigateTopTab(AppRoutes.SETTINGS) },
                                onOpenRepo = { id -> navController.navigate(AppRoutes.repoDetail(id)) },
                                onLaunchWebApp = ::launchWebApp,
                                onOpenExternal = openExternal,
                                onNavigateToStore = { filter ->
                                    mainViewModel.setStoreFilter(filter)
                                    navigateTopTab(AppRoutes.STORE)
                                },
                                onNavigateToWeb = { navigateTopTab(AppRoutes.WEB) },
                                onNavigateToRepos = { navigateTopTab(AppRoutes.REPOS) },
                                onDismissBanner = mainViewModel::dismissBanner
                            )
                        }

                        composable(AppRoutes.STORE) {
                            val storeState by mainViewModel.storeState.collectAsStateWithLifecycle()
                            val storeDownloads by mainViewModel.downloads.collectAsStateWithLifecycle()
                            val deviceApps by mainViewModel.deviceApps.collectAsStateWithLifecycle()
                            val isScanningApps by mainViewModel.isScanningApps.collectAsStateWithLifecycle()
                            StoreScreen(
                                uiState = storeState,
                                downloads = storeDownloads,
                                deviceApps = deviceApps,
                                isScanningApps = isScanningApps,
                                onSelectFilter = mainViewModel::setStoreFilter,
                                onCheckReleases = mainViewModel::scanInstalledAndCheckUpdates,
                                onLoadDeviceApps = mainViewModel::loadDeviceApps,
                                onLinkPackage = mainViewModel::linkPackage,
                                onOpenSettings = { navigateTopTab(AppRoutes.SETTINGS) },
                                onDismissBanner = mainViewModel::dismissBanner,
                                onOpenRepo = { id -> navController.navigate(AppRoutes.repoDetail(id)) },
                                onDownloadApk = mainViewModel::startApkDownload,
                                onCancelDownload = mainViewModel::cancelApkDownload,
                                onInstallApk = mainViewModel::installApk,
                                onLaunchApp = mainViewModel::launchInstalledApp
                            )
                        }

                        composable(AppRoutes.WEB) {
                            val webAppsState by mainViewModel.webAppsState.collectAsStateWithLifecycle()
                            WebAppsScreen(
                                uiState = webAppsState,
                                onLaunchWebApp = ::launchWebApp,
                                onTogglePin = mainViewModel::togglePin,
                                onOpenRepo = { id -> navController.navigate(AppRoutes.repoDetail(id)) },
                                onRefresh = { mainViewModel.sync(forceRefresh = true) }
                            )
                        }

                        composable(AppRoutes.REPOS) {
                            val reposState by mainViewModel.reposState.collectAsStateWithLifecycle()
                            ReposScreen(
                                uiState = reposState,
                                onQueryChange = mainViewModel::updateSearchQuery,
                                onSelectLanguage = mainViewModel::selectLanguage,
                                onToggleHasPages = mainViewModel::toggleOnlyWithPages,
                                onToggleHasReleases = mainViewModel::toggleOnlyWithReleases,
                                onSelectSort = mainViewModel::setSortOrder,
                                onClearFilters = mainViewModel::clearRepoFilters,
                                onOpenRepo = { id -> navController.navigate(AppRoutes.repoDetail(id)) }
                            )
                        }

                        composable(
                            route = AppRoutes.REPO_DETAIL,
                            arguments = listOf(navArgument("repoId") { type = NavType.LongType }),
                            enterTransition = {
                                slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, tween(190)) + fadeIn(tween(150))
                            },
                            exitTransition = {
                                slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, tween(160)) + fadeOut(tween(120))
                            }
                        ) { entry ->
                            val repoId = entry.arguments?.getLong("repoId") ?: return@composable
                            val detailVm: RepoDetailViewModel = viewModel(
                                key = "repo_detail_$repoId",
                                factory = RepoDetailViewModel.Factory(repoId, repository)
                            )
                            val detailState by detailVm.state.collectAsStateWithLifecycle()
                            val detailDownloads by mainViewModel.downloads.collectAsStateWithLifecycle()
                            val allRepos by mainViewModel.allReposWithMeta.collectAsStateWithLifecycle()
                            val deviceApps by mainViewModel.deviceApps.collectAsStateWithLifecycle()
                            val isScanningApps by mainViewModel.isScanningApps.collectAsStateWithLifecycle()
                            val meta = remember(allRepos, repoId) { allRepos.firstOrNull { it.repo.id == repoId } }

                            RepoDetailScreen(
                                detailState = detailState,
                                meta = meta,
                                downloadState = detailDownloads[repoId] ?: DownloadState.Idle,
                                deviceApps = deviceApps,
                                isScanningApps = isScanningApps,
                                onLoadDeviceApps = mainViewModel::loadDeviceApps,
                                onBack = { navController.popBackStack() },
                                onRefresh = { detailState.repo?.let { detailVm.refreshDetails(it, force = true) } },
                                onTogglePin = mainViewModel::togglePin,
                                onLaunchWebApp = { id, title, url -> launchWebApp(id, title, url) },
                                onOpenExternal = openExternal,
                                onDownloadApk = mainViewModel::startApkDownload,
                                onCancelDownload = mainViewModel::cancelApkDownload,
                                onInstallApk = mainViewModel::installApk,
                                onLaunchApp = mainViewModel::launchInstalledApp,
                                onLinkPackage = mainViewModel::linkPackage,
                                onUnlinkPackage = mainViewModel::unlinkPackage,
                                onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }

                        composable(route = AppRoutes.SETTINGS) {
                            val settingsState by mainViewModel.settingsState.collectAsStateWithLifecycle()
                            SettingsScreen(
                                uiState = settingsState,
                                onBack = null,
                                onSelectTheme = mainViewModel::setThemeMode,
                                onSelectAccent = mainViewModel::setAccentPreset,
                                onSelectDensity = mainViewModel::setCardDensity,
                                onSelectStartTab = mainViewModel::setStartTab,
                                onToggleShowForks = mainViewModel::setShowForks,
                                onToggleShowArchived = mainViewModel::setShowArchived,
                                onToggleKeepScreenOn = mainViewModel::setWebViewKeepScreenOn,
                                onToggleShowHandle = mainViewModel::setWebViewShowHandle,
                                onToggleForceDark = mainViewModel::setWebViewForceDark,
                                onToggleVerifyApkHash = mainViewModel::setVerifyApkHash,
                                onToggleRequireApkHash = mainViewModel::setRequireApkHash,
                                onSelectCacheTtl = mainViewModel::setCacheTtlMinutes,
                                onSaveToken = mainViewModel::saveAndVerifyToken,
                                onClearToken = mainViewModel::clearGitHubToken,
                                onClearCache = mainViewModel::clearGitHubCache,
                                onClearApks = mainViewModel::clearDownloadedApks,
                                onOpenExternal = openExternal
                            )
                        }

                        composable(
                            route = AppRoutes.WEB_VIEW,
                            arguments = listOf(
                                navArgument("url") { type = NavType.StringType; defaultValue = "" },
                                navArgument("title") { type = NavType.StringType; defaultValue = "Web App" }
                            ),
                            enterTransition = { EnterTransition.None },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { ExitTransition.None }
                        ) { entry ->
                            val settings by mainViewModel.settings.collectAsStateWithLifecycle()
                            // Navigation Compose already URL-decodes query arguments once; decoding again
                            // would corrupt URLs/titles containing literal '%' or encoded query chars.
                            val url = entry.arguments?.getString("url").orEmpty().trim()
                            val title = entry.arguments?.getString("title").orEmpty().ifBlank { "Web App" }
                            WebAppViewerScreen(
                                url = url,
                                title = title,
                                defaultKeepScreenOn = settings.webViewKeepScreenOn,
                                showFloatingHandle = settings.webViewShowHandle,
                                defaultForceDark = settings.webViewForceDark,
                                onExit = { navController.popBackStack() },
                                onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                    }
                }
            }
        }
    }
}
