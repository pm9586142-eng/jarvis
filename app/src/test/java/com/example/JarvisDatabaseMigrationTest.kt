package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AgentTaskEntity
import com.example.data.db.ChatSessionEntity
import com.example.data.db.CommandHistoryEntity
import com.example.data.db.ConversationEntity
import com.example.data.db.CustomAgentEntity
import com.example.data.db.JarvisDatabase
import com.example.data.db.LocalModelEntity
import com.example.data.db.MemoryEntity
import com.example.data.db.NoteEntity
import com.example.data.db.SavedPlaceEntity
import com.example.data.db.TaskEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisDatabaseMigrationTest {

    private lateinit var context: Context
    private var db: JarvisDatabase? = null

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        db?.close()
    }

    @Test
    fun inMemoryDatabase_readsAndWritesAllDaosIncludingCustomAgents() = runBlocking {
        val memDb = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db = memDb

        memDb.chatSessionDao().insert(ChatSessionEntity(id = "s_test", title = "Test Session", agentName = "JARVIS"))
        memDb.conversationDao().insert(
            ConversationEntity(
                sessionId = "s_test",
                role = "jarvis",
                text = "Attachment analyzed",
                attachmentName = "spec.pdf",
                attachmentMimeType = "application/pdf"
            )
        )
        memDb.memoryDao().insert(MemoryEntity(key = "Device", category = "FACT", content = "Pixel 9 Pro"))
        memDb.taskDao().insert(TaskEntity(title = "Run checks", triggerAtMillis = 1_800_000_000_000L))
        memDb.customAgentDao().upsert(
            CustomAgentEntity(
                id = "ca_devops",
                name = "DevOps Sentinel",
                codename = "DEVOPS",
                systemPrompt = "Focus on Cloud Run & CI/CD.",
                colorHex = 0xFF38BDF8L,
                keywords = "docker,cloud run,deploy"
            )
        )

        assertEquals(1, memDb.chatSessionDao().getAll().first().size)
        assertEquals("spec.pdf", memDb.conversationDao().getAll().first().first().attachmentName)
        assertEquals(1, memDb.memoryDao().getAll().first().size)
        assertEquals(1, memDb.taskDao().getAll().first().size)
        val agents = memDb.customAgentDao().getAll().first()
        assertEquals(1, agents.size)
        assertEquals("DEVOPS", agents.first().codename)
    }

    @Test
    fun explicitMigrations_upgradeV1SchemaThroughV5PreservingData() = runBlocking {
        val dbName = "jarvis_migration_test.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create authentic Room v1 schema tables and seed sample rows
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `memories` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `key` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `importance` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `conversations` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `sessionId` TEXT NOT NULL,
                `role` TEXT NOT NULL,
                `text` TEXT NOT NULL,
                `agentName` TEXT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `isVoice` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tasks` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `title` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `dueTime` TEXT NOT NULL,
                `isCompleted` INTEGER NOT NULL,
                `priority` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `security_logs` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `eventType` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `severity` TEXT NOT NULL,
                `sourceAgent` TEXT NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            "INSERT INTO `memories` (`key`, `category`, `content`, `importance`, `createdAt`) VALUES ('Preferred Stack', 'PROJECT', 'Kotlin Compose & Express', 5, 123456)"
        )
        sqlite.execSQL(
            "INSERT INTO `conversations` (`sessionId`, `role`, `text`, `agentName`, `timestamp`, `isVoice`) VALUES ('default_session', 'user', 'Legacy boot ping', 'Sir', 1000, 0)"
        )
        sqlite.execSQL(
            "INSERT INTO `tasks` (`title`, `description`, `dueTime`, `isCompleted`, `priority`, `category`, `createdAt`) VALUES ('Legacy task', 'Keep me', 'Today', 0, 'HIGH', 'TASK', 1000)"
        )
        sqlite.version = 1
        sqlite.close()

        val migratedDb = Room.databaseBuilder(context, JarvisDatabase::class.java, dbName)
            .addMigrations(
                JarvisDatabase.MIGRATION_1_2,
                JarvisDatabase.MIGRATION_2_3,
                JarvisDatabase.MIGRATION_3_4,
                JarvisDatabase.MIGRATION_4_5,
                JarvisDatabase.MIGRATION_5_6,
                JarvisDatabase.MIGRATION_6_7,
                JarvisDatabase.MIGRATION_7_8,
                JarvisDatabase.MIGRATION_8_9,
                JarvisDatabase.MIGRATION_9_10,
                JarvisDatabase.MIGRATION_10_11,
                JarvisDatabase.MIGRATION_11_12,
                JarvisDatabase.MIGRATION_12_13,
                JarvisDatabase.MIGRATION_13_14,
                JarvisDatabase.MIGRATION_14_15
            )
            .allowMainThreadQueries()
            .build()
        db = migratedDb

        val sessions = migratedDb.chatSessionDao().getAll().first()
        assertTrue(sessions.any { it.id == "default_session" && !it.isSaved })

        migratedDb.chatSessionDao().setSaved("default_session", true, System.currentTimeMillis())
        assertTrue(migratedDb.chatSessionDao().getById("default_session")?.isSaved == true)

        val migratedMemories = migratedDb.memoryDao().getRecentlyUpdated().first()
        assertEquals(1, migratedMemories.size)
        assertEquals("Preferred Stack", migratedMemories.first().key)
        assertEquals(123456L, migratedMemories.first().createdAt)
        assertEquals(123456L, migratedMemories.first().updatedAt)

        migratedDb.conversationDao().insert(
            ConversationEntity(
                sessionId = "default_session",
                role = "jarvis",
                text = "Playing media inline",
                mediaVideoId = "dQw4w9WgXcQ",
                mediaTitle = "Sample Cosmic Track",
                mediaChannel = "AM Studio"
            )
        )
        val msgs = migratedDb.conversationDao().getAll().first()
        assertEquals(2, msgs.size)
        assertEquals("Legacy boot ping", msgs.first().text)
        assertEquals(false, msgs.first().isError)
        assertEquals(null, msgs.first().providerName)
        assertEquals("dQw4w9WgXcQ", msgs.last().mediaVideoId)

        val tasks = migratedDb.taskDao().getAll().first()
        assertEquals(1, tasks.size)
        assertEquals("Legacy task", tasks.first().title)

        migratedDb.customAgentDao().upsert(
            CustomAgentEntity("id_1", "Researcher", "RESEARCH", "Cite sources", 0xFF10B981L, "study")
        )
        assertEquals(1, migratedDb.customAgentDao().getAll().first().size)

        migratedDb.noteDao().insert(NoteEntity(title = "AM Brief", content = "Verify v8 vault"))
        assertEquals(1, migratedDb.noteDao().getAll().first().size)

        migratedDb.localModelDao().upsert(LocalModelEntity(id = "gemma2_2b_q4", name = "Gemma 2 2B Q4", filePath = "/tmp/m.bin"))
        assertEquals("Gemma 2 2B Q4", migratedDb.localModelDao().getById("gemma2_2b_q4")?.name)

        migratedDb.commandHistoryDao().insert(CommandHistoryEntity(rawText = "open notes", intent = "OPEN_SCREEN", engine = "Offline Command Engine", resultSummary = "Opened"))
        assertEquals(1, migratedDb.commandHistoryDao().getRecent().first().size)

        migratedDb.mediaItemDao().insert(
            com.example.data.db.MediaItemEntity(
                videoId = "test_vid_123",
                title = "AM Player Cosmic Test",
                channelTitle = "AM AI",
                itemType = "FAVORITE"
            )
        )
        assertEquals(1, migratedDb.mediaItemDao().getFavorites().first().size)

        migratedDb.conversationDao().insert(
            ConversationEntity(
                sessionId = "default_session",
                role = "jarvis",
                text = "Grounded cafe list",
                groundingPlacesJson = "[{\"title\":\"Cosmic Espresso\",\"uri\":\"https://maps.google.com/?q=1\"}]"
            )
        )
        assertTrue(
            migratedDb.conversationDao().getAll().first().any {
                !it.groundingPlacesJson.isNullOrBlank()
            }
        )

        val placeId = migratedDb.savedPlaceDao().insert(
            SavedPlaceEntity(
                placeId = "places/test_1",
                title = "Surat Science Centre",
                address = "City Light Road, Surat",
                category = "Museum",
                latitude = 21.1591,
                longitude = 72.7905
            )
        )
        assertTrue(placeId > 0L)
        assertEquals(1, migratedDb.savedPlaceDao().getAllActive().first().size)

        migratedDb.agentTaskDao().upsertTask(
            AgentTaskEntity(
                id = "agent_task_migration_1",
                rawCommand = "Open YouTube",
                language = "en",
                status = "COMPLETED",
                activeApp = "YouTube",
                resultSummary = "Opened YouTube",
                stepsJson = "[]",
                stepCount = 1,
                startedAt = 1_700_000_000_000L,
                finishedAt = 1_700_000_002_000L
            )
        )
        val agentTasks = migratedDb.agentTaskDao().observeRecentTasks().first()
        assertEquals(1, agentTasks.size)
        assertEquals("agent_task_migration_1", agentTasks.first().id)

        migratedDb.agentCheckpointDao().upsert(
            com.example.data.db.AgentCheckpointEntity(
                taskId = "cp_mig_1",
                rawCommand = "Open Chrome",
                language = "en",
                stepIndex = 0,
                planJson = "{\"steps\":[]}",
                activeApp = "Chrome",
                pauseReason = "User switched app",
                updatedAt = 1_700_000_003_000L
            )
        )
        assertEquals(1, migratedDb.agentCheckpointDao().observeCheckpoints().first().size)

        migratedDb.agentEpisodeDao().insert(
            com.example.data.db.AgentEpisodeEntity(
                id = "ep_mig_1",
                taskId = "agent_task_migration_1",
                appPackage = "com.google.android.youtube",
                commandSummary = "Open YouTube",
                status = "SUCCEEDED",
                errorKind = "",
                planSource = "rules",
                durationMs = 2000L,
                verifiedSteps = 1,
                totalSteps = 1,
                timestamp = 1_700_000_004_000L
            )
        )
        assertEquals(1, migratedDb.agentEpisodeDao().observeRecentEpisodes().first().size)

        migratedDb.agentLearnedWorkflowDao().upsert(
            com.example.data.db.AgentLearnedWorkflowEntity(
                id = "wf_mig_1",
                triggerNormalized = "open youtube",
                displayTitle = "Open YouTube",
                targetPackage = "com.google.android.youtube",
                stepsJson = "{\"steps\":[]}",
                successCount = 1,
                failureCount = 0,
                confidence = 0.85f,
                enabled = true,
                lastUsedAt = 1_700_000_005_000L
            )
        )
        assertEquals(1, migratedDb.agentLearnedWorkflowDao().observeWorkflows().first().size)

        val memId = migratedDb.unifiedMemoryDao().upsert(
            com.example.data.db.UnifiedMemoryEntity(
                syncId = "umem_mig_test_1",
                memoryKey = "favorite_editor",
                category = "PREFERENCE",
                content = "Prefers Kotlin DSL and Jetpack Compose",
                importance = 4,
                embeddingModel = "hashed-ngram-v1",
                embeddingBlob = ByteArray(16) { it.toByte() },
                expiresAtMillis = null
            )
        )
        assertTrue(memId > 0L)
        assertEquals(1, migratedDb.unifiedMemoryDao().activeCount())
    }

    @Test
    fun migration14To15_preservesExistingV14RowsAndCreatesUnifiedMemories() = runBlocking {
        val dbName = "jarvis_migration_14_15_test.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `memories` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `key` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `importance` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            "INSERT INTO `memories` (`key`, `category`, `content`, `importance`, `createdAt`, `updatedAt`) VALUES ('City', 'FACT', 'Surat', 4, 1000, 1000)"
        )
        sqlite.execSQL(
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
        sqlite.execSQL(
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
        sqlite.execSQL(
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
        sqlite.execSQL(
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
        sqlite.version = 14
        sqlite.close()

        val reopened = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE)
        val helperConfig = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(15) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                    JarvisDatabase.MIGRATION_14_15.migrate(db)
                }
            })
            .build()
        reopened.close()

        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(helperConfig)
        val supportDb = helper.writableDatabase

        // Ensure v14 data remained intact
        supportDb.query("SELECT `key`, `content` FROM `memories`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("City", c.getString(0))
            assertEquals("Surat", c.getString(1))
        }

        // Verify all 4 unified_memories indexes exist
        val indexNames = mutableSetOf<String>()
        supportDb.query("PRAGMA index_list(`unified_memories`)").use { c ->
            while (c.moveToNext()) {
                indexNames.add(c.getString(c.getColumnIndexOrThrow("name")))
            }
        }
        assertTrue(indexNames.contains("index_unified_memories_syncId"))
        assertTrue(indexNames.contains("index_unified_memories_category"))
        assertTrue(indexNames.contains("index_unified_memories_expiresAtMillis"))
        assertTrue(indexNames.contains("index_unified_memories_deleted"))

        // Verify insert + TTL expire query on unified_memories
        val now = 2_000_000L
        supportDb.execSQL(
            "INSERT INTO `unified_memories` (`syncId`, `memoryKey`, `category`, `content`, `source`, `importance`, `userApproved`, `version`, `embeddingModel`, `embeddingBlob`, `expiresAtMillis`, `createdAt`, `updatedAt`, `deleted`, `syncStatus`) VALUES ('umem_keep', 'lang', 'PREFERENCE', 'English and Hinglish', 'USER', 3, 1, 1, 'hashed-ngram-v1', NULL, ${now + 10_000L}, $now, $now, 0, 'LOCAL_ONLY')"
        )
        supportDb.execSQL(
            "INSERT INTO `unified_memories` (`syncId`, `memoryKey`, `category`, `content`, `source`, `importance`, `userApproved`, `version`, `embeddingModel`, `embeddingBlob`, `expiresAtMillis`, `createdAt`, `updatedAt`, `deleted`, `syncStatus`) VALUES ('umem_expire', 'temp', 'SHORT_TERM', 'Temporary note', 'USER', 2, 1, 1, 'hashed-ngram-v1', NULL, ${now - 1L}, $now, $now, 0, 'LOCAL_ONLY')"
        )
        supportDb.execSQL("DELETE FROM `unified_memories` WHERE `expiresAtMillis` IS NOT NULL AND `expiresAtMillis` <= $now")
        supportDb.query("SELECT `syncId` FROM `unified_memories` WHERE `deleted` = 0").use { c ->
            assertEquals(1, c.count)
            assertTrue(c.moveToFirst())
            assertEquals("umem_keep", c.getString(0))
        }
        helper.close()
    }
}
