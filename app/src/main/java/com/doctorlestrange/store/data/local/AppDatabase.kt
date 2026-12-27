package com.doctorlestrange.store.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProfileEntity::class,
        RepoEntity::class,
        ReleaseEntity::class,
        TrackedApkEntity::class,
        ReadmeCacheEntity::class,
        SyncMetaEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun repoDao(): RepoDao
    abstract fun releaseDao(): ReleaseDao
    abstract fun trackedApkDao(): TrackedApkDao
    abstract fun readmeDao(): ReadmeDao
    abstract fun syncMetaDao(): SyncMetaDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracked_apks ADD COLUMN downloadedSha256 TEXT")
                db.execSQL("ALTER TABLE tracked_apks ADD COLUMN downloadedHashStatus TEXT")
                db.execSQL("ALTER TABLE tracked_apks ADD COLUMN downloadedHashSource TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_releases_repoId ON releases(repoId)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "doctorlestrange_cache.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
