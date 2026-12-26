package com.doctorlestrange.store

import android.content.Context
import com.doctorlestrange.store.data.local.AppDatabase
import com.doctorlestrange.store.data.preferences.SettingsStore
import com.doctorlestrange.store.data.remote.GitHubClient
import com.doctorlestrange.store.data.repository.ApkStoreManager
import com.doctorlestrange.store.data.repository.GitHubRepository

/**
 * Process-scoped dependency container so configuration changes never split
 * [com.doctorlestrange.store.ui.viewmodel.MainViewModel] and [com.doctorlestrange.store.ui.viewmodel.RepoDetailViewModel]
 * across separate [GitHubClient] / [GitHubRepository] instances.
 */
class AppContainer private constructor(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase = AppDatabase.getInstance(appContext)
    val gitHubClient: GitHubClient = GitHubClient()
    val settingsStore: SettingsStore = SettingsStore(appContext)
    val apkStoreManager: ApkStoreManager = ApkStoreManager(
        context = appContext,
        client = gitHubClient,
        trackedApkDao = database.trackedApkDao()
    )
    val repository: GitHubRepository = GitHubRepository(database, gitHubClient)

    companion object {
        @Volatile
        private var INSTANCE: AppContainer? = null

        fun getInstance(context: Context): AppContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppContainer(context).also { INSTANCE = it }
            }
        }
    }
}
