package com.doctorlestrange.store.domain

import com.doctorlestrange.store.data.remote.CachedReleaseAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApkAssetSelectorTest {

    private fun asset(id: Long, name: String) = CachedReleaseAsset(
        id = id,
        name = name,
        contentType = if (name.endsWith(".apk")) "application/vnd.android.package-archive" else "text/plain",
        size = 1024L,
        downloadUrl = "https://github.com/DoctorLestrange/app/releases/download/v1/$name",
        downloadCount = 0
    )

    @Test
    fun selectsMatchingDeviceAbiBeforeUniversalAndFallback() {
        val assets = listOf(
            asset(1, "checksums.txt"),
            asset(2, "MyApp-armeabi-v7a.apk"),
            asset(3, "MyApp-universal.apk"),
            asset(4, "MyApp-arm64-v8a.apk")
        )
        assertEquals(
            "MyApp-arm64-v8a.apk",
            selectPreferredApkAsset(assets, arrayOf("arm64-v8a", "armeabi-v7a"))?.name
        )
        assertEquals(
            "MyApp-armeabi-v7a.apk",
            selectPreferredApkAsset(assets, arrayOf("armeabi-v7a"))?.name
        )
        assertEquals(
            "MyApp-universal.apk",
            selectPreferredApkAsset(assets, arrayOf("x86_64"))?.name
        )
    }

    @Test
    fun prefersAbiNeutralApkWhenNoExactMatchOrUniversalLabel() {
        val assets = listOf(
            asset(1, "MyApp-x86.apk"),
            asset(2, "MyApp-v1.0.0.apk")
        )
        assertEquals(
            "MyApp-v1.0.0.apk",
            selectPreferredApkAsset(assets, arrayOf("arm64-v8a"))?.name
        )
    }

    @Test
    fun handlesEmptyAndSingleApkLists() {
        assertNull(selectPreferredApkAsset(listOf(asset(1, "notes.txt")), arrayOf("arm64-v8a")))
        assertEquals(
            "Solo.apk",
            selectPreferredApkAsset(listOf(asset(1, "Solo.apk")), arrayOf("arm64-v8a"))?.name
        )
    }
}
