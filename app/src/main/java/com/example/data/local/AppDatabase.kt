package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CapturedNotificationEntity::class,
        DiagnosticLogEntity::class,
        CaptureStatsEntity::class,
        DiscoveredGroupEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun capturedNotificationDao(): CapturedNotificationDao
    abstract fun diagnosticLogDao(): DiagnosticLogDao
    abstract fun captureStatsDao(): CaptureStatsDao
    abstract fun discoveredGroupDao(): DiscoveredGroupDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `discovered_groups` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `normalizedName` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `isSelected` INTEGER NOT NULL,
                        `firstDiscoveredAt` INTEGER NOT NULL,
                        `lastSeenAt` INTEGER NOT NULL,
                        `seenNotificationCount` INTEGER NOT NULL,
                        `shortcutIdHash` TEXT,
                        `tagHash` TEXT,
                        `lastDiscoverySource` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_discovered_groups_normalizedName` ON `discovered_groups` (`normalizedName`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_discovered_groups_isSelected` ON `discovered_groups` (`isSelected`)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "notice_capture_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
