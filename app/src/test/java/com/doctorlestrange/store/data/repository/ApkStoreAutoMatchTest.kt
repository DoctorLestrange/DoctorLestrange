package com.doctorlestrange.store.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.doctorlestrange.store.data.local.AppDatabase
import com.doctorlestrange.store.data.local.RepoEntity
import com.doctorlestrange.store.data.local.TrackedApkEntity
import com.doctorlestrange.store.data.remote.GitHubClient
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApkStoreAutoMatchTest {

    private lateinit var db: AppDatabase
    private lateinit var manager: ApkStoreManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        manager = ApkStoreManager(context, GitHubClient(), db.trackedApkDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun repo(id: Long, name: String, hasPages: Boolean, hasApk: Boolean) = RepoEntity(
        id = id,
        name = name,
        fullName = "DoctorLestrange/$name",
        description = "",
        language = if (hasApk) "Kotlin" else "TypeScript",
        topicsCsv = "",
        stargazersCount = 0,
        forksCount = 0,
        openIssuesCount = 0,
        sizeKb = 100,
        licenseName = "MIT",
        defaultBranch = "main",
        htmlUrl = "https://github.com/DoctorLestrange/$name",
        homepage = "",
        hasPages = hasPages,
        pagesUrl = if (hasPages) "https://doctorlestrange.github.io/$name/" else null,
        isFork = false,
        isArchived = false,
        pushedAt = "2026-12-01T00:00:00Z",
        updatedAt = "2026-12-01T00:00:00Z",
        createdAt = "2026-01-01T00:00:00Z",
        hasApkAsset = hasApk
    )

    @Test
    fun migratesLegacyWebRepoMatchesToApkSiblingReposAndRemovesDuplicates() = runTest {
        val repos = listOf(
            repo(1, "Serpentis", hasPages = true, hasApk = false),
            repo(2, "SerpentisAndroid", hasPages = false, hasApk = true),
            repo(3, "Billuminati", hasPages = true, hasApk = false),
            repo(4, "Billuminati-Android", hasPages = false, hasApk = true),
            repo(5, "Marksheet", hasPages = true, hasApk = false),
            repo(6, "MarksheetAndroid", hasPages = false, hasApk = true),
            repo(7, "OnlyWebTool", hasPages = true, hasApk = false)
        )

        // Simulate existing bad auto-matches stored by an earlier build.
        val dao = db.trackedApkDao()
        dao.upsert(TrackedApkEntity(repoId = 1, packageName = "com.doctorlestrange.serpentis", installedVersionName = "0.1.1"))
        dao.upsert(TrackedApkEntity(repoId = 3, packageName = "com.doctorlestrange.billuminati", installedVersionName = "0.2.1"))
        dao.upsert(TrackedApkEntity(repoId = 5, packageName = "com.doctorlestrange.marksheet", installedVersionName = "1.0.0"))
        // Manual link on a repo with NO APK sibling must be preserved.
        dao.upsert(TrackedApkEntity(repoId = 7, packageName = "com.doctorlestrange.onlyweb", installedVersionName = "1.0.0"))

        manager.autoMatchAndRefreshInstalled(repos)

        assertNull(dao.getForRepo(1))
        assertEquals("com.doctorlestrange.serpentis", dao.getForRepo(2)?.packageName)
        assertNull(dao.getForRepo(3))
        assertEquals("com.doctorlestrange.billuminati", dao.getForRepo(4)?.packageName)
        assertNull(dao.getForRepo(5))
        assertEquals("com.doctorlestrange.marksheet", dao.getForRepo(6)?.packageName)
        assertEquals("com.doctorlestrange.onlyweb", dao.getForRepo(7)?.packageName)
    }

    @Test
    fun detectsSelfRepoForInAppUpdateTracking() = runTest {
        val selfRepo = repo(99, "DoctorLestrange", hasPages = false, hasApk = true)
        manager.autoMatchAndRefreshInstalled(listOf(selfRepo))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tracked = db.trackedApkDao().getForRepo(99)
        assertEquals(context.packageName, tracked?.packageName)
    }
}
