package com.doctorlestrange.store.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.doctorlestrange.store.data.local.ProfileEntity
import com.doctorlestrange.store.data.local.ReleaseEntity
import com.doctorlestrange.store.data.local.RepoEntity
import com.doctorlestrange.store.data.local.TrackedApkEntity
import com.doctorlestrange.store.data.preferences.SettingsStore
import com.doctorlestrange.store.data.preferences.UserSettings
import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import com.doctorlestrange.store.data.remote.RateLimitState
import com.doctorlestrange.store.data.repository.ApkStoreManager
import com.doctorlestrange.store.data.repository.DeviceInstalledApp
import com.doctorlestrange.store.data.repository.GitHubRepository
import com.doctorlestrange.store.data.repository.InstallLaunchResult
import com.doctorlestrange.store.data.repository.LocalApkVerificationResult
import com.doctorlestrange.store.data.repository.SyncOutcome
import com.doctorlestrange.store.domain.ApkVerificationStatus
import com.doctorlestrange.store.domain.AppInstallStatus
import com.doctorlestrange.store.domain.DownloadState
import com.doctorlestrange.store.domain.HomeStats
import com.doctorlestrange.store.domain.RepoSortOrder
import com.doctorlestrange.store.domain.RepoWithMeta
import com.doctorlestrange.store.domain.SemVer
import com.doctorlestrange.store.domain.StoreFilter
import com.doctorlestrange.store.domain.SyncBannerState
import com.doctorlestrange.store.ui.theme.AppAccentPreset
import com.doctorlestrange.store.ui.theme.AppThemeMode
import com.doctorlestrange.store.ui.theme.CardDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class ApkDownloaded(val message: String, val filePath: String) : UiEvent
    data object ShowUnknownSourcesDialog : UiEvent
}

@Immutable
data class RepoFilterState(
    val query: String = "",
    val selectedLanguage: String? = null,
    val onlyWithPages: Boolean = false,
    val onlyWithReleases: Boolean = false,
    val sortOrder: RepoSortOrder = RepoSortOrder.UPDATED
)

@Immutable
data class HomeUiState(
    val profile: ProfileEntity? = null,
    val webApps: List<RepoWithMeta> = emptyList(),
    val recentRepos: List<RepoWithMeta> = emptyList(),
    val homeStats: HomeStats = HomeStats(),
    val isEmpty: Boolean = true,
    val isSyncing: Boolean = false,
    val syncBanner: SyncBannerState = SyncBannerState.None
)

@Immutable
data class StoreUiState(
    val storeApps: List<RepoWithMeta> = emptyList(),
    val filteredStoreApps: List<RepoWithMeta> = emptyList(),
    val homeStats: HomeStats = HomeStats(),
    val storeFilter: StoreFilter = StoreFilter.ALL,
    val isCheckingReleases: Boolean = false,
    val isScanningApps: Boolean = false,
    val syncBanner: SyncBannerState = SyncBannerState.None,
    val verifyApkHash: Boolean = true
)

@Immutable
data class WebAppsUiState(
    val webApps: List<RepoWithMeta> = emptyList(),
    val recentlyLaunched: List<RepoWithMeta> = emptyList()
)

@Immutable
data class ReposUiState(
    val filteredRepos: List<RepoWithMeta> = emptyList(),
    val availableLanguages: List<String> = emptyList(),
    val totalRepos: Int = 0,
    val allReposEmpty: Boolean = true,
    val isSyncing: Boolean = false,
    val repoFilter: RepoFilterState = RepoFilterState(),
    val cardDensity: CardDensity = CardDensity.COMFORTABLE
)

@Immutable
data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val rateLimit: RateLimitState = RateLimitState(),
    val downloadedCacheBytes: Long = 0L,
    val isVerifyingToken: Boolean = false
)

@OptIn(FlowPreview::class)
class MainViewModel(
    private val repository: GitHubRepository,
    private val apkStoreManager: ApkStoreManager,
    private val settingsStore: SettingsStore
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)
    private val _isCheckingReleases = MutableStateFlow(false)
    private val _isScanningApps = MutableStateFlow(false)
    private val _isVerifyingToken = MutableStateFlow(false)
    private val _deviceApps = MutableStateFlow<List<DeviceInstalledApp>>(emptyList())
    private val _syncBanner = MutableStateFlow<SyncBannerState>(SyncBannerState.None)
    private val _storeFilter = MutableStateFlow(StoreFilter.ALL)
    private val _repoQuery = MutableStateFlow("")
    private val _repoFilter = MutableStateFlow(RepoFilterState())
    private val _downloadedCacheBytes = MutableStateFlow(0L)

    @Volatile
    private var lastResumeCheckAt = 0L
    @Volatile
    private var pendingInstallRefresh = false

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    val downloads: StateFlow<Map<Long, DownloadState>> = apkStoreManager.downloads
    val deviceApps: StateFlow<List<DeviceInstalledApp>> = _deviceApps.asStateFlow()
    val isScanningApps: StateFlow<Boolean> = _isScanningApps.asStateFlow()

    private val bootSettings: UserSettings = settingsStore.getBootUserSettings()
    val settings: StateFlow<UserSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, bootSettings)

    private val visibilityFlags = settings
        .map { it.showForks to it.showArchived }
        .distinctUntilChanged()

    // Heavy Moshi JSON parsing, topic splitting, and sorting run ONCE per DB/visibility change off the main thread.
    // Rate-limit updates, cache size scans, search typing, and store filter taps never re-run this block.
    private val baseSnapshot: StateFlow<BaseRepoSnapshot> = combine(
        repository.observeProfile(),
        repository.observeRepos(),
        repository.observeAllReleases(),
        repository.observeTrackedApks(),
        visibilityFlags
    ) { profile, repos, releases, tracked, (showForks, showArchived) ->
        val releasesByRepo = releases.groupBy { it.repoId }
        val trackedByRepo = tracked.associateBy { it.repoId }

        val enriched = repos.map { repo ->
            val repoReleases = releasesByRepo[repo.id].orEmpty()
            var preferredRelease: ReleaseEntity? = null
            var preferredAssets: List<CachedReleaseAsset> = emptyList()
            for (rel in repoReleases) {
                if (!rel.isPrerelease) {
                    val parsed = repository.parseAssets(rel.assetsJson)
                    if (parsed.any { it.isApk }) {
                        preferredRelease = rel
                        preferredAssets = parsed
                        break
                    } else if (preferredRelease == null) {
                        preferredRelease = rel
                        preferredAssets = parsed
                    }
                }
            }
            if (preferredRelease == null && repoReleases.isNotEmpty()) {
                preferredRelease = repoReleases.first()
                preferredAssets = repository.parseAssets(preferredRelease.assetsJson)
            }

            val track = trackedByRepo[repo.id]
            val status = deriveInstallStatus(repo, preferredRelease, preferredAssets, track)
            RepoWithMeta(
                repo = repo,
                latestRelease = preferredRelease,
                latestAssets = preferredAssets,
                trackedApk = track,
                installStatus = status,
                topics = repo.topics
            )
        }

        val visibleForHome = enriched.filter {
            (showForks || !it.repo.isFork) && (showArchived || !it.repo.isArchived)
        }

        val recentRepos = visibleForHome.take(6)

        val webApps = visibleForHome
            .filter { it.repo.isWebApp }
            .sortedWith(
                compareByDescending<RepoWithMeta> { it.repo.isPinned }
                    .thenByDescending { it.repo.lastLaunchedAt }
                    .thenByDescending { it.repo.stargazersCount }
                    .thenBy { it.repo.name.lowercase() }
            )

        val recentlyLaunchedWebApps = webApps
            .filter { it.repo.lastLaunchedAt > 0L }
            .sortedByDescending { it.repo.lastLaunchedAt }
            .take(5)

        // Strictly list only repositories that actually publish Android APK releases.
        val storeAppsRaw = visibleForHome
            .filter { it.hasApkRelease }
            .sortedWith(
                compareByDescending<RepoWithMeta> {
                    when (it.installStatus) {
                        is AppInstallStatus.UpdateAvailable -> 4
                        is AppInstallStatus.DownloadedReady -> 3
                        is AppInstallStatus.InstalledUpToDate -> 2
                        is AppInstallStatus.Available -> 1
                        AppInstallStatus.NotAvailable -> 0
                    }
                }.thenByDescending { it.repo.pushedAt }
            )

        // Defense-in-depth: if two APK repos ever claim the same installed package name,
        // keep only the highest-priority entry.
        val seenPackages = HashSet<String>()
        val storeApps = storeAppsRaw.filter { item ->
            val pkg = item.trackedApk?.packageName?.takeIf { it.isNotBlank() }?.lowercase()
            if (pkg == null) true else seenPackages.add(pkg)
        }

        val languages = visibleForHome
            .mapNotNull { it.repo.language?.takeIf { lang -> lang.isNotBlank() } }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }

        val stats = HomeStats(
            totalRepos = visibleForHome.size,
            totalStars = visibleForHome.sumOf { it.repo.stargazersCount },
            liveWebApps = webApps.size,
            apkAppsCount = storeApps.size,
            updatesCount = storeApps.count { it.installStatus is AppInstallStatus.UpdateAvailable },
            installedCount = storeApps.count {
                it.installStatus is AppInstallStatus.InstalledUpToDate ||
                    it.installStatus is AppInstallStatus.UpdateAvailable
            },
            availableCount = storeApps.count {
                it.installStatus is AppInstallStatus.Available ||
                    it.installStatus is AppInstallStatus.DownloadedReady
            }
        )

        BaseRepoSnapshot(
            profile = profile,
            allReposWithMeta = enriched,
            visibleForHome = visibleForHome,
            recentRepos = recentRepos,
            webApps = webApps,
            recentlyLaunchedWebApps = recentlyLaunchedWebApps,
            storeApps = storeApps,
            availableLanguages = languages,
            homeStats = stats
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BaseRepoSnapshot())

    val updatesCount: StateFlow<Int> = baseSnapshot
        .map { it.homeStats.updatesCount }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val allReposWithMeta: StateFlow<List<RepoWithMeta>> = baseSnapshot
        .map { it.allReposWithMeta }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val homeState: StateFlow<HomeUiState> = combine(
        baseSnapshot,
        _isSyncing,
        _syncBanner
    ) { snap, syncing, banner ->
        HomeUiState(
            profile = snap.profile,
            webApps = snap.webApps,
            recentRepos = snap.recentRepos,
            homeStats = snap.homeStats,
            isEmpty = snap.allReposWithMeta.isEmpty(),
            isSyncing = syncing,
            syncBanner = banner
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    val webAppsState: StateFlow<WebAppsUiState> = baseSnapshot
        .map { snap ->
            WebAppsUiState(
                webApps = snap.webApps,
                recentlyLaunched = snap.recentlyLaunchedWebApps
            )
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WebAppsUiState())

    private val storeControl = combine(
        _storeFilter,
        _isCheckingReleases,
        _isScanningApps,
        _syncBanner,
        settings.map { it.verifyApkHash }.distinctUntilChanged()
    ) { filter, checking, scanning, banner, verifyHash ->
        StoreControl(filter, checking, scanning, banner, verifyHash)
    }

    val storeState: StateFlow<StoreUiState> = combine(
        baseSnapshot,
        storeControl
    ) { snap, ctrl ->
        val filteredStore = when (ctrl.storeFilter) {
            StoreFilter.ALL -> snap.storeApps
            StoreFilter.UPDATES -> snap.storeApps.filter { it.installStatus is AppInstallStatus.UpdateAvailable }
            StoreFilter.INSTALLED -> snap.storeApps.filter {
                it.installStatus is AppInstallStatus.InstalledUpToDate ||
                    it.installStatus is AppInstallStatus.UpdateAvailable
            }
            StoreFilter.AVAILABLE -> snap.storeApps.filter {
                it.installStatus is AppInstallStatus.Available ||
                    it.installStatus is AppInstallStatus.DownloadedReady
            }
        }
        StoreUiState(
            storeApps = snap.storeApps,
            filteredStoreApps = filteredStore,
            homeStats = snap.homeStats,
            storeFilter = ctrl.storeFilter,
            isCheckingReleases = ctrl.isCheckingReleases,
            isScanningApps = ctrl.isScanningApps,
            syncBanner = ctrl.syncBanner,
            verifyApkHash = ctrl.verifyApkHash
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StoreUiState())

    // Debounce only the heavy list filtering query; the text field itself reads immediate _repoQuery.
    private val debouncedQuery = _repoQuery
        .debounce { q -> if (q.isEmpty()) 0L else 90L }
        .distinctUntilChanged()

    private val filteredReposFlow = combine(
        baseSnapshot,
        debouncedQuery,
        _repoFilter
    ) { snap, queryRaw, filter ->
        val query = queryRaw.trim().lowercase()
        snap.visibleForHome
            .filter { item ->
                val r = item.repo
                val matchesQuery = query.isEmpty() ||
                    r.name.lowercase().contains(query) ||
                    r.description.lowercase().contains(query) ||
                    (r.language?.lowercase()?.contains(query) == true) ||
                    item.topics.any { it.lowercase().contains(query) }
                val matchesLang = filter.selectedLanguage == null ||
                    r.language.equals(filter.selectedLanguage, ignoreCase = true)
                val matchesPages = !filter.onlyWithPages || r.isWebApp
                val matchesRel = !filter.onlyWithReleases || item.hasAnyRelease
                matchesQuery && matchesLang && matchesPages && matchesRel
            }
            .let { list ->
                when (filter.sortOrder) {
                    RepoSortOrder.UPDATED -> list
                    RepoSortOrder.STARS -> list.sortedWith(
                        compareByDescending<RepoWithMeta> { it.repo.stargazersCount }
                            .thenByDescending { it.repo.pushedAt }
                    )
                    RepoSortOrder.NAME -> list.sortedBy { it.repo.name.lowercase() }
                    RepoSortOrder.SIZE -> list.sortedByDescending { it.repo.sizeKb }
                }
            }
    }.flowOn(Dispatchers.Default)

    val reposState: StateFlow<ReposUiState> = combine(
        baseSnapshot,
        filteredReposFlow,
        combine(_repoQuery, _repoFilter) { q, f -> f.copy(query = q) },
        _isSyncing,
        settings.map { it.cardDensity }.distinctUntilChanged()
    ) { snap, filtered, activeFilter, syncing, density ->
        ReposUiState(
            filteredRepos = filtered,
            availableLanguages = snap.availableLanguages,
            totalRepos = snap.homeStats.totalRepos,
            allReposEmpty = snap.allReposWithMeta.isEmpty(),
            isSyncing = syncing,
            repoFilter = activeFilter,
            cardDensity = density
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReposUiState())

    val settingsState: StateFlow<SettingsUiState> = combine(
        settings,
        repository.rateLimit,
        _downloadedCacheBytes,
        _isVerifyingToken
    ) { userSettings, rateLimit, cacheBytes, verifyingToken ->
        SettingsUiState(
            settings = userSettings,
            rateLimit = rateLimit,
            downloadedCacheBytes = cacheBytes,
            isVerifyingToken = verifyingToken
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        SettingsUiState(settings = bootSettings)
    )

    init {
        viewModelScope.launch {
            val initial = settingsStore.getCurrent()
            settingsStore.syncBootPrefs(initial)
            repository.applyToken(initial.githubToken)
            // Start GitHub sync immediately without waiting for local PackageManager / disk scans
            sync(forceRefresh = false, checkOnLaunch = true)
            launch { refreshCacheSize() }
        }
    }

    @Volatile
    private var pendingForceRefresh = false

    fun sync(forceRefresh: Boolean, checkOnLaunch: Boolean = false) {
        if (_isSyncing.value) {
            if (forceRefresh) pendingForceRefresh = true
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                var currentForce = forceRefresh
                var currentCheckOnLaunch = checkOnLaunch
                while (true) {
                    // Always read persisted settings so an early manual refresh before init finishes
                    // never clobbers a saved GitHub token with empty boot defaults.
                    val cfg = settingsStore.getCurrent()
                    repository.applyToken(cfg.githubToken)
                    val outcome = repository.syncAll(
                        forceRefresh = currentForce,
                        cacheTtlMinutes = cfg.cacheTtlMinutes,
                        checkOnLaunch = currentCheckOnLaunch
                    )
                    _syncBanner.value = repository.outcomeToBanner(outcome)
                    lastResumeCheckAt = System.currentTimeMillis()
                    apkStoreManager.autoMatchAndRefreshInstalled(repository.getCachedRepos())
                    refreshCacheSize()

                    if (pendingForceRefresh) {
                        pendingForceRefresh = false
                        currentForce = true
                        currentCheckOnLaunch = false
                    } else {
                        break
                    }
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun checkAllReleases() {
        scanInstalledAndCheckUpdates()
    }

    fun scanInstalledAndCheckUpdates() {
        if (_isCheckingReleases.value || _isScanningApps.value) return
        if (_isSyncing.value) {
            _events.tryEmit(UiEvent.ShowMessage("Sync already in progress…"))
            return
        }
        viewModelScope.launch {
            _isCheckingReleases.value = true
            _isScanningApps.value = true
            try {
                val cfg = settingsStore.getCurrent()
                val cachedRepos = repository.getCachedRepos()
                apkStoreManager.autoMatchAndRefreshInstalled(cachedRepos)
                val outcome = repository.syncReleasesSmart(forceAll = true)
                _syncBanner.value = repository.outcomeToBanner(outcome)
                lastResumeCheckAt = System.currentTimeMillis()

                // Re-run matching after release scan so newly discovered APK repos migrate/claim immediately.
                val freshReposAll = repository.getCachedRepos()
                apkStoreManager.autoMatchAndRefreshInstalled(freshReposAll)

                // Count only visible Android APK repos so the summary toast matches the Apps section & badge.
                val freshRepos = freshReposAll.filter {
                    it.hasApkAsset &&
                        (cfg.showForks || !it.isFork) &&
                        (cfg.showArchived || !it.isArchived)
                }
                val trackedByRepo = apkStoreManager.getAllTracked().associateBy { it.repoId }
                var visibleInstalled = 0
                var visibleUpdates = 0
                for (repo in freshRepos) {
                    val track = trackedByRepo[repo.id]
                    val installedVer = track?.installedVersionName
                    if (!track?.packageName.isNullOrBlank() && !installedVer.isNullOrBlank()) {
                        visibleInstalled++
                        val latestTag = repo.latestReleaseTag
                        if (!latestTag.isNullOrBlank() && SemVer.isNewer(latestTag, installedVer)) {
                            visibleUpdates++
                        }
                    }
                }
                val installedCount = visibleInstalled
                if (outcome is SyncOutcome.Success) {
                    val summary = when {
                        visibleUpdates > 0 -> "$installedCount installed · $visibleUpdates update${if (visibleUpdates > 1) "s" else ""} available"
                        installedCount > 0 -> "$installedCount installed · All up to date"
                        else -> "Checked releases · No matching apps detected on device"
                    }
                    _events.emit(UiEvent.ShowMessage(summary))
                }
            } finally {
                _isCheckingReleases.value = false
                _isScanningApps.value = false
            }
        }
    }

    fun loadDeviceApps() {
        if (_isScanningApps.value) return
        viewModelScope.launch {
            _isScanningApps.value = true
            try {
                _deviceApps.value = apkStoreManager.getLaunchableInstalledApps()
            } finally {
                _isScanningApps.value = false
            }
        }
    }

    fun dismissBanner() {
        _syncBanner.value = SyncBannerState.None
    }

    fun onAppResumed() {
        val now = System.currentTimeMillis()
        if (!pendingInstallRefresh && now - lastResumeCheckAt < RESUME_CHECK_COOLDOWN_MS) return
        pendingInstallRefresh = false
        lastResumeCheckAt = now
        viewModelScope.launch {
            apkStoreManager.autoMatchAndRefreshInstalled(repository.getCachedRepos())
            refreshCacheSize()
        }
    }

    fun setStoreFilter(filter: StoreFilter) {
        _storeFilter.value = filter
    }

    fun updateSearchQuery(query: String) {
        _repoQuery.value = query
    }

    fun selectLanguage(language: String?) {
        _repoFilter.value = _repoFilter.value.copy(
            selectedLanguage = if (_repoFilter.value.selectedLanguage == language) null else language
        )
    }

    fun toggleOnlyWithPages() {
        _repoFilter.value = _repoFilter.value.copy(onlyWithPages = !_repoFilter.value.onlyWithPages)
    }

    fun toggleOnlyWithReleases() {
        _repoFilter.value = _repoFilter.value.copy(onlyWithReleases = !_repoFilter.value.onlyWithReleases)
    }

    fun setSortOrder(order: RepoSortOrder) {
        _repoFilter.value = _repoFilter.value.copy(sortOrder = order)
    }

    fun clearRepoFilters() {
        _repoQuery.value = ""
        _repoFilter.value = RepoFilterState()
    }

    fun togglePin(repoId: Long, currentlyPinned: Boolean) {
        viewModelScope.launch {
            repository.setPinned(repoId, !currentlyPinned)
        }
    }

    fun recordLaunch(repoId: Long) {
        viewModelScope.launch {
            repository.recordLaunch(repoId)
        }
    }

    fun startApkDownload(
        repoId: Long,
        releaseTag: String,
        asset: CachedReleaseAsset,
        releaseAssets: List<CachedReleaseAsset> = emptyList()
    ) {
        val attemptId = apkStoreManager.beginDownloadAttempt(repoId)
        val job = viewModelScope.launch {
            val cfg = settingsStore.getCurrent()
            val result = apkStoreManager.downloadApk(
                repoId = repoId,
                releaseTag = releaseTag,
                asset = asset,
                releaseAssets = releaseAssets,
                verifyHash = cfg.verifyApkHash,
                requireHash = cfg.requireApkHash,
                attemptId = attemptId
            )
            refreshCacheSize()
            when (result) {
                is DownloadState.Downloaded -> {
                    val msg = when (result.verificationStatus) {
                        ApkVerificationStatus.VERIFIED ->
                            "Downloaded ${asset.name} · SHA-256 verified"
                        ApkVerificationStatus.UNAVAILABLE ->
                            "Downloaded ${asset.name} · No SHA-256 checksum published"
                        ApkVerificationStatus.SKIPPED ->
                            "Downloaded ${asset.name}"
                    }
                    _events.emit(UiEvent.ApkDownloaded(msg, result.filePath))
                }
                is DownloadState.Failed -> {
                    _events.emit(UiEvent.ShowMessage(result.message))
                }
                else -> Unit
            }
        }
        apkStoreManager.attachDownloadJob(repoId, attemptId, job)
    }

    fun cancelApkDownload(repoId: Long) {
        apkStoreManager.cancelDownload(repoId)
    }

    fun installApk(filePath: String) {
        viewModelScope.launch {
            val cfg = settingsStore.getCurrent()
            if (cfg.verifyApkHash || cfg.requireApkHash) {
                when (apkStoreManager.verifyLocalApkBeforeInstall(filePath, requireHash = cfg.requireApkHash)) {
                    LocalApkVerificationResult.OK -> Unit
                    LocalApkVerificationResult.TAMPERED -> {
                        refreshCacheSize()
                        _events.emit(UiEvent.ShowMessage("Local APK changed after download and was deleted. Please re-download."))
                        return@launch
                    }
                    LocalApkVerificationResult.MISSING_REQUIRED_HASH -> {
                        _events.emit(UiEvent.ShowMessage("Blocked: this APK lacks a verified SHA-256 checksum. Re-download with checksum verification or disable \"Require checksum\" in Settings."))
                        return@launch
                    }
                }
            }
            when (val result = apkStoreManager.installApk(filePath)) {
                InstallLaunchResult.Launched -> pendingInstallRefresh = true
                InstallLaunchResult.NeedsUnknownSourcesPermission -> {
                    pendingInstallRefresh = true
                    _events.emit(UiEvent.ShowUnknownSourcesDialog)
                }
                is InstallLaunchResult.Failed -> {
                    _events.emit(UiEvent.ShowMessage(result.message))
                }
            }
        }
    }

    fun openUnknownSourcesSettings() {
        pendingInstallRefresh = true
        apkStoreManager.openUnknownSourcesSettings()
    }

    fun launchInstalledApp(packageName: String) {
        if (!apkStoreManager.launchInstalledApp(packageName)) {
            _events.tryEmit(UiEvent.ShowMessage("App could not be launched."))
        }
    }

    fun linkPackage(repoId: Long, packageName: String) {
        viewModelScope.launch {
            val res = apkStoreManager.linkPackageManually(repoId, packageName)
            res.onSuccess { info ->
                if (info != null) {
                    _events.emit(UiEvent.ShowMessage("Linked ${info.packageName} (v${info.versionName})"))
                } else {
                    _events.emit(UiEvent.ShowMessage("Package saved (not currently installed on device)"))
                }
            }.onFailure { err ->
                _events.emit(UiEvent.ShowMessage(err.message ?: "Invalid package name"))
            }
        }
    }

    fun unlinkPackage(repoId: Long) {
        viewModelScope.launch {
            apkStoreManager.unlinkPackage(repoId)
            _events.emit(UiEvent.ShowMessage("Package link removed"))
        }
    }

    // Settings actions
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { settingsStore.setThemeMode(mode) }
    fun setAccentPreset(preset: AppAccentPreset) = viewModelScope.launch { settingsStore.setAccentPreset(preset) }
    fun setCardDensity(density: CardDensity) = viewModelScope.launch { settingsStore.setCardDensity(density) }
    fun setStartTab(tab: String) = viewModelScope.launch { settingsStore.setStartTab(tab) }
    fun setShowForks(show: Boolean) = viewModelScope.launch { settingsStore.setShowForks(show) }
    fun setShowArchived(show: Boolean) = viewModelScope.launch { settingsStore.setShowArchived(show) }
    fun setWebViewKeepScreenOn(enabled: Boolean) = viewModelScope.launch { settingsStore.setWebViewKeepScreenOn(enabled) }
    fun setWebViewShowHandle(enabled: Boolean) = viewModelScope.launch { settingsStore.setWebViewShowHandle(enabled) }
    fun setWebViewForceDark(enabled: Boolean) = viewModelScope.launch { settingsStore.setWebViewForceDark(enabled) }
    fun setCacheTtlMinutes(minutes: Int) = viewModelScope.launch { settingsStore.setCacheTtlMinutes(minutes) }
    fun setVerifyApkHash(enabled: Boolean) = viewModelScope.launch { settingsStore.setVerifyApkHash(enabled) }
    fun setRequireApkHash(enabled: Boolean) = viewModelScope.launch { settingsStore.setRequireApkHash(enabled) }

    fun saveAndVerifyToken(token: String) {
        if (_isVerifyingToken.value) return
        viewModelScope.launch {
            val trimmed = token.trim()
            if (trimmed.isEmpty()) {
                settingsStore.setGithubToken("")
                repository.applyToken("")
                repository.clearTokenMeta()
                _events.emit(UiEvent.ShowMessage("GitHub token cleared"))
                return@launch
            }
            _isVerifyingToken.value = true
            try {
                val res = repository.verifyToken(trimmed)
                res.onSuccess { login ->
                    settingsStore.setGithubToken(trimmed)
                    _events.emit(UiEvent.ShowMessage("Verified token for @$login"))
                    sync(forceRefresh = true)
                }.onFailure { err ->
                    _events.emit(UiEvent.ShowMessage(err.message ?: "Token verification failed"))
                }
            } finally {
                _isVerifyingToken.value = false
            }
        }
    }

    fun clearGitHubToken() {
        viewModelScope.launch {
            settingsStore.setGithubToken("")
            repository.applyToken("")
            repository.clearTokenMeta()
            _events.emit(UiEvent.ShowMessage("Token removed · Using public API"))
        }
    }

    fun clearGitHubCache() {
        viewModelScope.launch {
            if (_isSyncing.value) {
                _events.emit(UiEvent.ShowMessage("Please wait for the current sync to finish."))
                return@launch
            }
            repository.clearAllCaches()
            _events.emit(UiEvent.ShowMessage("GitHub cache cleared · Syncing fresh data"))
            sync(forceRefresh = true)
        }
    }

    fun clearDownloadedApks() {
        viewModelScope.launch {
            apkStoreManager.clearDownloadedApks()
            refreshCacheSize()
            _events.emit(UiEvent.ShowMessage("Downloaded APKs deleted"))
        }
    }

    private suspend fun refreshCacheSize() {
        _downloadedCacheBytes.value = apkStoreManager.getDownloadedCacheSizeBytes()
    }

    private fun deriveInstallStatus(
        repo: RepoEntity,
        latestRelease: ReleaseEntity?,
        assets: List<CachedReleaseAsset>,
        tracked: TrackedApkEntity?
    ): AppInstallStatus {
        val latestTag = latestRelease?.tagName ?: repo.latestReleaseTag
        val hasApk = assets.any { it.isApk } || repo.hasApkAsset
        val localFileReady = tracked?.downloadedApkPath?.takeIf { File(it).exists() }
        val localTagMatches = localFileReady != null &&
            (latestTag == null || tracked.downloadedReleaseTag == latestTag)

        val pkg = tracked?.packageName
        val installedVersion = tracked?.installedVersionName

        val localHashStatus = ApkVerificationStatus.fromId(tracked?.downloadedHashStatus)
        val localHashSource = tracked?.downloadedHashSource
        val localSha256 = tracked?.downloadedSha256

        if (!pkg.isNullOrBlank() && !installedVersion.isNullOrBlank()) {
            return if (!latestTag.isNullOrBlank() && SemVer.isNewer(latestTag, installedVersion)) {
                AppInstallStatus.UpdateAvailable(
                    installedVersion = installedVersion,
                    latestTag = latestTag,
                    packageName = pkg,
                    downloadedFilePath = if (localTagMatches) localFileReady else null,
                    verificationStatus = if (localTagMatches) localHashStatus else null,
                    verificationSource = if (localTagMatches) localHashSource else null,
                    sha256 = if (localTagMatches) localSha256 else null
                )
            } else {
                AppInstallStatus.InstalledUpToDate(
                    installedVersion = installedVersion,
                    latestTag = latestTag,
                    packageName = pkg
                )
            }
        }

        if (localFileReady != null && localTagMatches && latestTag != null) {
            return AppInstallStatus.DownloadedReady(
                filePath = localFileReady,
                latestTag = latestTag,
                parsedVersion = tracked.downloadedVersionName,
                verificationStatus = localHashStatus,
                verificationSource = localHashSource,
                sha256 = localSha256
            )
        }

        if (hasApk && !latestTag.isNullOrBlank()) {
            return AppInstallStatus.Available(latestTag)
        }

        return AppInstallStatus.NotAvailable
    }

    private data class BaseRepoSnapshot(
        val profile: ProfileEntity? = null,
        val allReposWithMeta: List<RepoWithMeta> = emptyList(),
        val visibleForHome: List<RepoWithMeta> = emptyList(),
        val recentRepos: List<RepoWithMeta> = emptyList(),
        val webApps: List<RepoWithMeta> = emptyList(),
        val recentlyLaunchedWebApps: List<RepoWithMeta> = emptyList(),
        val storeApps: List<RepoWithMeta> = emptyList(),
        val availableLanguages: List<String> = emptyList(),
        val homeStats: HomeStats = HomeStats()
    )

    private data class StoreControl(
        val storeFilter: StoreFilter,
        val isCheckingReleases: Boolean,
        val isScanningApps: Boolean,
        val syncBanner: SyncBannerState,
        val verifyApkHash: Boolean
    )

    companion object {
        private const val RESUME_CHECK_COOLDOWN_MS = 15_000L
    }

    class Factory(
        private val repository: GitHubRepository,
        private val apkStoreManager: ApkStoreManager,
        private val settingsStore: SettingsStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, apkStoreManager, settingsStore) as T
        }
    }
}
