package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MemoryEntity::class,
        ConversationEntity::class,
        ChatSessionEntity::class,
        TaskEntity::class,
        SecurityLogEntity::class,
        CustomAgentEntity::class,
        NoteEntity::class,
        LocalModelEntity::class,
        CommandHistoryEntity::class,
        MediaItemEntity::class,
        SavedPlaceEntity::class,
        AgentTaskEntity::class,
        AgentCheckpointEntity::class,
        AgentEpisodeEntity::class,
        AgentLearnedWorkflowEntity::class,
        UnifiedMemoryEntity::class
    ],
    version = 15,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun memoryDao(): MemoryDao
    abstract fun conversationDao(): ConversationDao
    abstract fun chatSessionDao(): ChatSessionDao
    abstract fun taskDao(): TaskDao
    abstract fun securityLogDao(): SecurityLogDao
    abstract fun customAgentDao(): CustomAgentDao
    abstract fun noteDao(): NoteDao
    abstract fun localModelDao(): LocalModelDao
    abstract fun commandHistoryDao(): CommandHistoryDao
    abstract fun mediaItemDao(): MediaItemDao
    abstract fun savedPlaceDao(): SavedPlaceDao
    abstract fun agentTaskDao(): AgentTaskDao
    abstract fun agentCheckpointDao(): AgentCheckpointDao
    abstract fun agentEpisodeDao(): AgentEpisodeDao
    abstract fun agentLearnedWorkflowDao(): AgentLearnedWorkflowDao
    abstract fun unifiedMemoryDao(): UnifiedMemoryDao

    companion object {
        @Volatile
        private var INSTANCE: JarvisDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_sessions` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `agentName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "ALTER TABLE `conversations` ADD COLUMN `isError` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `chat_sessions` (`id`, `title`, `agentName`, `createdAt`, `updatedAt`)
                    SELECT 'default_session', 'Primary Neural Link', 'JARVIS',
                           COALESCE(MIN(timestamp), 0), COALESCE(MAX(timestamp), 0)
                    FROM `conversations` WHERE `sessionId` = 'default_session'
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `triggerAtMillis` INTEGER"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `attachmentName` TEXT")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `attachmentMimeType` TEXT")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `attachmentUri` TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_agents` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `codename` TEXT NOT NULL,
                        `systemPrompt` TEXT NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `keywords` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `memories` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE `memories` SET `updatedAt` = `createdAt` WHERE `updatedAt` = 0"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `ownerUid` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'PENDING_UPSERT'"
                )
                db.execSQL(
                    "UPDATE `tasks` SET `syncId` = 'task_legacy_' || `id` || '_' || `createdAt` WHERE `syncId` = ''"
                )
                db.execSQL(
                    "UPDATE `tasks` SET `updatedAt` = `createdAt` WHERE `updatedAt` = 0"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_tasks_syncId` ON `tasks` (`syncId`)"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `syncId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `pinned` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_notes_syncId` ON `notes` (`syncId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_models` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `version` TEXT NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `backend` TEXT NOT NULL,
                        `installedAt` INTEGER NOT NULL,
                        `lastUsedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `command_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `rawText` TEXT NOT NULL,
                        `intent` TEXT NOT NULL,
                        `engine` TEXT NOT NULL,
                        `resultSummary` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `providerName` TEXT")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `modelName` TEXT")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `ttftMs` INTEGER")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `totalMs` INTEGER")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `videoId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `channelTitle` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `durationText` TEXT NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `itemType` TEXT NOT NULL,
                        `playlistName` TEXT NOT NULL,
                        `addedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_itemType_playlistName` ON `media_items` (`itemType`, `playlistName`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_media_items_videoId_itemType` ON `media_items` (`videoId`, `itemType`)")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `chat_sessions` ADD COLUMN `isSaved` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `mediaVideoId` TEXT")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `mediaTitle` TEXT")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `mediaChannel` TEXT")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `mediaThumbnailUrl` TEXT")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `mediaDurationText` TEXT")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_places` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `syncId` TEXT NOT NULL,
                        `placeId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `googleMapsUri` TEXT NOT NULL,
                        `rating` REAL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_saved_places_syncId` ON `saved_places` (`syncId`)"
                )
                db.execSQL(
                    "ALTER TABLE `conversations` ADD COLUMN `groundingPlacesJson` TEXT"
                )
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_tasks` (
                        `id` TEXT NOT NULL,
                        `rawCommand` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `activeApp` TEXT NOT NULL,
                        `resultSummary` TEXT NOT NULL,
                        `stepsJson` TEXT NOT NULL,
                        `stepCount` INTEGER NOT NULL,
                        `startedAt` INTEGER NOT NULL,
                        `finishedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_checkpoints` (
                        `taskId` TEXT NOT NULL,
                        `rawCommand` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `stepIndex` INTEGER NOT NULL,
                        `planJson` TEXT NOT NULL,
                        `activeApp` TEXT NOT NULL,
                        `pauseReason` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`taskId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_episodes` (
                        `id` TEXT NOT NULL,
                        `taskId` TEXT NOT NULL,
                        `appPackage` TEXT NOT NULL,
                        `commandSummary` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorKind` TEXT NOT NULL,
                        `planSource` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `verifiedSteps` INTEGER NOT NULL,
                        `totalSteps` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_learned_workflows` (
                        `id` TEXT NOT NULL,
                        `triggerNormalized` TEXT NOT NULL,
                        `displayTitle` TEXT NOT NULL,
                        `targetPackage` TEXT NOT NULL,
                        `stepsJson` TEXT NOT NULL,
                        `successCount` INTEGER NOT NULL,
                        `failureCount` INTEGER NOT NULL,
                        `confidence` REAL NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `lastUsedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `unified_memories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `syncId` TEXT NOT NULL,
                        `memoryKey` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `importance` INTEGER NOT NULL,
                        `userApproved` INTEGER NOT NULL,
                        `version` INTEGER NOT NULL,
                        `embeddingModel` TEXT NOT NULL,
                        `embeddingBlob` BLOB,
                        `expiresAtMillis` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deleted` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_unified_memories_syncId` ON `unified_memories` (`syncId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_unified_memories_category` ON `unified_memories` (`category`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_unified_memories_expiresAtMillis` ON `unified_memories` (`expiresAtMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_unified_memories_deleted` ON `unified_memories` (`deleted`)"
                )
            }
        }

        fun getDatabase(context: Context): JarvisDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    "jarvis_core.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
