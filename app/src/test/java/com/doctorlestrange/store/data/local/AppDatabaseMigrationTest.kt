package com.doctorlestrange.store.data.local

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppDatabaseMigrationTest {

    @Test
    fun `migration 2 to 3 adds repoId index and preserves rows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_2_3_test.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS releases (
                            id INTEGER NOT NULL PRIMARY KEY,
                            repoId INTEGER NOT NULL,
                            tagName TEXT NOT NULL,
                            name TEXT NOT NULL,
                            body TEXT NOT NULL,
                            publishedAt TEXT NOT NULL,
                            isPrerelease INTEGER NOT NULL,
                            htmlUrl TEXT NOT NULL,
                            assetsJson TEXT NOT NULL,
                            fetchedAt INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO releases (id, repoId, tagName, name, body, publishedAt, isPrerelease, htmlUrl, assetsJson, fetchedAt)
                        VALUES (100, 42, 'v0.1.0', 'Release 0.1.0', 'Notes', '2026-12-26T00:00:00Z', 0, 'https://github.com/DoctorLestrange/DoctorLestrange/releases/tag/v0.1.0', '[]', 123456)
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val db = helper.writableDatabase
        try {
            AppDatabase.MIGRATION_2_3.migrate(db)

            val indexNames = mutableListOf<String>()
            db.query("PRAGMA index_list('releases')").use { cursor ->
                val nameCol = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameCol >= 0) indexNames.add(cursor.getString(nameCol))
                }
            }
            assertTrue(
                "Expected index_releases_repoId in $indexNames",
                indexNames.contains("index_releases_repoId")
            )

            db.query("SELECT id, repoId, tagName FROM releases WHERE repoId = 42").use { cursor ->
                assertTrue("Expected migrated row to be preserved", cursor.moveToFirst())
                assertEquals(100L, cursor.getLong(0))
                assertEquals(42L, cursor.getLong(1))
                assertEquals("v0.1.0", cursor.getString(2))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }
}
