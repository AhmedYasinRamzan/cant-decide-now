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
        DiscoveredGroupEntity::class,
        AcademicSourceRecordEntity::class,
        AcademicItemEntity::class,
        AcademicItemSourceEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun capturedNotificationDao(): CapturedNotificationDao
    abstract fun diagnosticLogDao(): DiagnosticLogDao
    abstract fun captureStatsDao(): CaptureStatsDao
    abstract fun discoveredGroupDao(): DiscoveredGroupDao
    abstract fun academicSourceRecordDao(): AcademicSourceRecordDao
    abstract fun academicItemDao(): AcademicItemDao
    abstract fun academicItemSourceDao(): AcademicItemSourceDao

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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `academic_source_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `notificationId` INTEGER,
                        `notificationFingerprint` TEXT,
                        `groupName` TEXT NOT NULL,
                        `groupNormalizedName` TEXT NOT NULL,
                        `senderName` TEXT NOT NULL,
                        `messageText` TEXT NOT NULL,
                        `messageTimestamp` INTEGER NOT NULL,
                        `isTruncatedSource` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_academic_source_records_notificationFingerprint` ON `academic_source_records` (`notificationFingerprint`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_source_records_notificationId` ON `academic_source_records` (`notificationId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_source_records_groupNormalizedName` ON `academic_source_records` (`groupNormalizedName`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_source_records_messageTimestamp` ON `academic_source_records` (`messageTimestamp`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `academic_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dedupKey` TEXT NOT NULL,
                        `originType` TEXT NOT NULL,
                        `primarySourceRecordId` INTEGER,
                        `itemType` TEXT NOT NULL,
                        `isActionableTask` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `details` TEXT,
                        `courseOrGroupName` TEXT NOT NULL,
                        `groupNormalizedName` TEXT NOT NULL,
                        `anchorKey` TEXT,
                        `dueDateLocal` TEXT,
                        `dueTimeLocal` TEXT,
                        `dueDateKind` TEXT NOT NULL,
                        `dueTextRaw` TEXT,
                        `sourceTimezoneId` TEXT,
                        `priority` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `completedAt` INTEGER,
                        `confidence` TEXT NOT NULL,
                        `needsReview` INTEGER NOT NULL,
                        `reviewReason` TEXT,
                        `isUserEdited` INTEGER NOT NULL,
                        `userEditedFieldsMask` INTEGER NOT NULL,
                        `extractorId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`primarySourceRecordId`) REFERENCES `academic_source_records`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_academic_items_dedupKey` ON `academic_items` (`dedupKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_items_primarySourceRecordId` ON `academic_items` (`primarySourceRecordId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_items_status` ON `academic_items` (`status`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_items_isActionableTask` ON `academic_items` (`isActionableTask`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_items_dueDateLocal` ON `academic_items` (`dueDateLocal`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_items_groupNormalizedName` ON `academic_items` (`groupNormalizedName`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_items_needsReview` ON `academic_items` (`needsReview`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `academic_item_sources` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `academicItemId` INTEGER NOT NULL,
                        `sourceRecordId` INTEGER NOT NULL,
                        `relationType` TEXT NOT NULL,
                        `extractedSnippet` TEXT,
                        `linkedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`academicItemId`) REFERENCES `academic_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`sourceRecordId`) REFERENCES `academic_source_records`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_academic_item_sources_academicItemId_sourceRecordId_relationType` ON `academic_item_sources` (`academicItemId`, `sourceRecordId`, `relationType`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_item_sources_academicItemId` ON `academic_item_sources` (`academicItemId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_academic_item_sources_sourceRecordId` ON `academic_item_sources` (`sourceRecordId`)"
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
