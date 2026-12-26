package com.doctorlestrange.store.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.doctorlestrange.store.data.local.ReleaseEntity
import com.doctorlestrange.store.data.local.RepoEntity
import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import com.doctorlestrange.store.data.repository.GitHubRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

data class ReleaseWithAssets(
    val release: ReleaseEntity,
    val assets: List<CachedReleaseAsset>
)

data class RepoDetailState(
    val repo: RepoEntity? = null,
    val isRepoLoaded: Boolean = false,
    val releases: List<ReleaseWithAssets> = emptyList(),
    val readmeMarkdown: String = "",
    val isLoadingReadme: Boolean = false,
    val isLoadingReleases: Boolean = false,
    val readmeError: String? = null
)

class RepoDetailViewModel(
    private val repoId: Long,
    private val repository: GitHubRepository
) : ViewModel() {

    private val _isLoadingReadme = MutableStateFlow(false)
    private val _isLoadingReleases = MutableStateFlow(false)
    private val _readmeError = MutableStateFlow<String?>(null)
    private val _state = MutableStateFlow(RepoDetailState())
    val state: StateFlow<RepoDetailState> = _state.asStateFlow()

    private var initialFetchDone = false
    private var releasesJob: kotlinx.coroutines.Job? = null
    private var readmeJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            combine(
                repository.observeRepo(repoId),
                repository.observeReleasesForRepo(repoId),
                repository.observeReadme(repoId),
                combine(_isLoadingReadme, _isLoadingReleases, _readmeError) { lr, lrel, err ->
                    Triple(lr, lrel, err)
                }
            ) { repo, releases, readme, (loadingReadme, loadingReleases, readmeErr) ->
                val relMapped = releases.map { r ->
                    ReleaseWithAssets(r, repository.parseAssets(r.assetsJson))
                }
                RepoDetailState(
                    repo = repo,
                    isRepoLoaded = true,
                    releases = relMapped,
                    readmeMarkdown = readme?.contentMarkdown.orEmpty(),
                    isLoadingReadme = loadingReadme,
                    isLoadingReleases = loadingReleases,
                    readmeError = readmeErr
                )
            }
                .flowOn(Dispatchers.Default)
                .collect { detail ->
                    _state.value = detail
                    if (!initialFetchDone && detail.repo != null) {
                        initialFetchDone = true
                        refreshDetails(detail.repo, force = false)
                    }
                }
        }
    }

    fun refreshDetails(repo: RepoEntity, force: Boolean = true) {
        releasesJob?.cancel()
        releasesJob = viewModelScope.launch {
            _isLoadingReleases.value = true
            try {
                repository.fetchReleasesForRepo(repo)
            } finally {
                _isLoadingReleases.value = false
            }
        }
        readmeJob?.cancel()
        readmeJob = viewModelScope.launch {
            _isLoadingReadme.value = true
            _readmeError.value = null
            try {
                val res = repository.fetchReadme(repo, force = force)
                res.onFailure { _readmeError.value = it.message }
            } finally {
                _isLoadingReadme.value = false
            }
        }
    }

    class Factory(
        private val repoId: Long,
        private val repository: GitHubRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RepoDetailViewModel(repoId, repository) as T
        }
    }
}
