package com.example

import com.example.data.db.MemoryEntity
import com.example.data.db.NoteEntity
import com.example.data.db.TaskEntity
import com.example.data.sync.FirestoreDocMapper
import com.example.data.sync.FirestoreErrorHandler
import com.example.data.sync.FirestoreMacroDoc
import com.example.data.sync.FirestoreMemoryDoc
import com.example.data.sync.FirestoreNoteDoc
import com.example.data.sync.FirestoreTaskDoc
import com.example.data.sync.OperationType
import com.example.features.MacroStep
import com.example.features.MacroStepType
import com.example.features.VoiceMacro
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirestoreCloudSyncTest {

    @Test
    fun sanitizeDocId_and_memorySyncId_enforceFirestoreIdConstraints() {
        assertEquals("task_abc-123", FirestoreDocMapper.sanitizeDocId("task_abc-123"))
        val sanitized = FirestoreDocMapper.sanitizeDocId("bad/id with spaces!@#")
        assertTrue(Regex("^[a-zA-Z0-9_\\-]+$").matches(sanitized))
        assertTrue(sanitized.length in 1..128)

        val emptyFallback = FirestoreDocMapper.sanitizeDocId("///   ///", prefix = "note")
        assertTrue(emptyFallback.startsWith("note_"))
        assertTrue(Regex("^[a-zA-Z0-9_\\-]+$").matches(emptyFallback))

        val idA = FirestoreDocMapper.memorySyncId("PREFERENCE", "Preferred Language")
        val idB = FirestoreDocMapper.memorySyncId("preference", "  preferred language ")
        assertEquals(idA, idB)
        assertTrue(idA.startsWith("mem_"))
        assertTrue(idA.length in 1..128)
    }

    @Test
    fun taskCreateUpdateAndRoundTrip_matchFirestoreRulesSchema() {
        val task = TaskEntity(
            id = 42L,
            syncId = "task_alpha_1",
            ownerUid = "uid_123",
            title = "Deploy orbital telemetry",
            description = "Verify arc reactor cooling loop",
            dueTime = "Today 18:00",
            triggerAtMillis = null,
            isCompleted = false,
            priority = "urgent_custom",
            category = "unknown_cat",
            createdAt = 1700000000000L,
            updatedAt = 1700000005000L,
            isDeleted = false
        )

        val createMap = FirestoreDocMapper.toTaskCreateMap(task, "uid_123")
        assertFalse("Must never write @DocumentId 'id' into payload", createMap.containsKey("id"))
        assertFalse("Null optional triggerAtMillis must be omitted", createMap.containsKey("triggerAtMillis"))
        assertEquals("uid_123", createMap["userId"])
        assertEquals("MEDIUM", createMap["priority"])
        assertEquals("TASK", createMap["category"])
        assertEquals(false, createMap["completed"])
        assertEquals(false, createMap["deleted"])
        assertTrue(createMap["createdAt"] is FieldValue)
        assertTrue(createMap["updatedAt"] is FieldValue)

        val updateMap = FirestoreDocMapper.toTaskUpdateMap(task.copy(isCompleted = true, updatedAt = 1700000010000L))
        assertFalse("Update map must omit immutable userId", updateMap.containsKey("userId"))
        assertFalse("Update map must omit immutable createdAt", updateMap.containsKey("createdAt"))
        assertFalse("Update map must omit immutable clientCreatedAtMillis", updateMap.containsKey("clientCreatedAtMillis"))
        assertFalse("Active update must not write deleted=false redundantly", updateMap.containsKey("deleted"))
        assertEquals(true, updateMap["completed"])
        assertTrue(updateMap["updatedAt"] is FieldValue)

        val deleteMap = FirestoreDocMapper.toTaskUpdateMap(task.copy(isDeleted = true))
        assertEquals(true, deleteMap["deleted"])

        val dto = FirestoreTaskDoc(
            id = "task_alpha_1",
            userId = "uid_123",
            title = "Deploy orbital telemetry",
            description = "Verify arc reactor cooling loop",
            dueTime = "Today 18:00",
            triggerAtMillis = 1700009000000L,
            completed = true,
            deleted = false,
            priority = "HIGH",
            category = "REMINDER",
            clientCreatedAtMillis = 1700000000000L,
            clientUpdatedAtMillis = 1700000010000L
        )
        val restored = FirestoreDocMapper.toTaskEntity(dto, "uid_123")
        assertNotNull(restored)
        assertEquals("task_alpha_1", restored!!.syncId)
        assertEquals("uid_123", restored.ownerUid)
        assertEquals(1700009000000L, restored.triggerAtMillis)
        assertTrue(restored.isCompleted)
        assertEquals("HIGH", restored.priority)
        assertEquals("REMINDER", restored.category)
    }

    @Test
    fun noteMemoryAndMacroMappers_enforceRulesParityAndRoundTrips() {
        val note = NoteEntity(
            syncId = "note_1",
            title = "Lab Notes",
            content = "Calibrated beam emitters",
            category = "ENGINEERING",
            pinned = true,
            createdAt = 1000L,
            updatedAt = 2000L
        )
        val noteCreate = FirestoreDocMapper.toNoteCreateMap(note, "uid_1")
        assertFalse(noteCreate.containsKey("id"))
        assertEquals(true, noteCreate["pinned"])
        val noteUpdate = FirestoreDocMapper.toNoteUpdateMap(note.copy(pinned = false))
        assertFalse(noteUpdate.containsKey("userId"))
        assertFalse(noteUpdate.containsKey("createdAt"))
        val restoredNote = FirestoreDocMapper.toNoteEntity(
            FirestoreNoteDoc(
                id = "note_1",
                userId = "uid_1",
                title = "Lab Notes",
                content = "Calibrated beam emitters",
                category = "ENGINEERING",
                pinned = true,
                deleted = false,
                clientCreatedAtMillis = 1000L,
                clientUpdatedAtMillis = 2000L
            )
        )
        assertNotNull(restoredNote)
        assertEquals("Lab Notes", restoredNote!!.title)
        assertTrue(restoredNote.pinned)

        val mem = MemoryEntity(
            key = "Preferred Language",
            category = "invalid_cat",
            content = "Respond concisely in English",
            importance = 99,
            createdAt = 1000L,
            updatedAt = 3000L
        )
        val memCreate = FirestoreDocMapper.toMemoryCreateMap(mem, "uid_1", deleted = false)
        assertEquals("FACT", memCreate["category"])
        assertEquals(5, memCreate["importance"])
        assertEquals(false, memCreate["deleted"])
        val restoredMem = FirestoreDocMapper.toMemoryEntity(
            FirestoreMemoryDoc(
                id = "mem_abc",
                userId = "uid_1",
                key = "Preferred Language",
                category = "PREFERENCE",
                content = "Respond concisely in English",
                importance = 4,
                deleted = false,
                clientCreatedAtMillis = 1000L,
                clientUpdatedAtMillis = 3000L
            )
        )
        assertNotNull(restoredMem)
        assertEquals("PREFERENCE", restoredMem!!.first.category)
        assertFalse(restoredMem.second)

        val macro = VoiceMacro(
            id = "macro_focus",
            name = "Focus Routine",
            triggerKeyword = "focus mode",
            enabled = true,
            steps = listOf(
                MacroStep("s1", MacroStepType.OPEN_SCREEN, "Open Smart Home", "smart_home"),
                MacroStep("s2", MacroStepType.SMART_HOME_SCENE, "Set Lights to Focus", "LAB_FOCUS", param = "80%")
            ),
            createdAt = 1000L,
            updatedAt = 4000L,
            runCount = 3,
            lastRunAt = null
        )
        val macroCreate = FirestoreDocMapper.toMacroCreateMap(macro, "uid_1")
        assertFalse(macroCreate.containsKey("lastRunAtMillis"))
        @Suppress("UNCHECKED_CAST")
        val stepMaps = macroCreate["steps"] as List<Map<String, Any>>
        assertEquals(2, stepMaps.size)
        assertEquals(setOf("id", "type", "label", "target"), stepMaps[0].keys)
        assertEquals(setOf("id", "type", "label", "target", "param"), stepMaps[1].keys)

        val restoredMacro = FirestoreDocMapper.toVoiceMacro(
            FirestoreMacroDoc(
                id = "macro_focus",
                userId = "uid_1",
                name = "Focus Routine",
                triggerKeyword = "focus mode",
                enabled = true,
                deleted = false,
                steps = stepMaps,
                runCount = 3,
                clientCreatedAtMillis = 1000L,
                clientUpdatedAtMillis = 4000L
            )
        )
        assertNotNull(restoredMacro)
        assertEquals(2, restoredMacro!!.steps.size)
        assertEquals("LAB_FOCUS", restoredMacro.steps[1].target)
        assertEquals("80%", restoredMacro.steps[1].param)

        // Empty non-deleted macro docs are rejected safely
        assertNull(
            FirestoreDocMapper.toVoiceMacro(
                FirestoreMacroDoc(id = "bad", userId = "uid_1", name = "Empty", triggerKeyword = "k", steps = emptyList(), deleted = false)
            )
        )
    }

    @Test
    fun firestoreErrorHandler_buildsStructuredJsonAndFriendlyMessages() {
        val permEx = FirebaseFirestoreException(
            "Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val json = FirestoreErrorHandler.buildStructuredErrorJson(
            exception = permEx,
            operationType = OperationType.WRITE,
            path = "users/uid_123/tasks/task_1"
        )
        val obj = JSONObject(json)
        assertEquals("write", obj.getString("operationType"))
        assertEquals("users/uid_123/tasks/task_1", obj.getString("path"))
        assertTrue(obj.getString("error").contains("permissions"))
        assertTrue(obj.has("authInfo"))
        assertTrue(obj.getJSONObject("authInfo").has("providerInfo"))

        assertTrue(
            FirestoreErrorHandler.toUserFriendlyMessage(permEx).contains("permission denied", ignoreCase = true)
        )
        val unauthEx = FirebaseFirestoreException("Unauth", FirebaseFirestoreException.Code.UNAUTHENTICATED)
        assertTrue(
            FirestoreErrorHandler.toUserFriendlyMessage(unauthEx).contains("Sign in with Google", ignoreCase = true)
        )
        val offlineEx = FirebaseFirestoreException("Unavailable", FirebaseFirestoreException.Code.UNAVAILABLE)
        assertTrue(
            FirestoreErrorHandler.toUserFriendlyMessage(offlineEx).contains("offline", ignoreCase = true)
        )
    }

    @Test
    fun sourceFiles_enforceCustomDatabaseIdAndNoProhibitedFirebaseApis() {
        val srcRoot = File("app/src/main/java").takeIf { it.exists() }
            ?: File("src/main/java")
        val ktFiles = srcRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected Kotlin source files", ktFiles.isNotEmpty())

        ktFiles.forEach { file ->
            val content = file.readText()
            assertFalse("${file.name} must never use Firebase.firestore", content.contains("Firebase.firestore"))
            assertFalse("${file.name} must never use parameterless FirebaseFirestore.getInstance()", content.contains("FirebaseFirestore.getInstance()"))
            assertFalse("${file.name} must never call signInAnonymously()", content.contains("signInAnonymously"))
            assertFalse("${file.name} must never call signInWithEmailAndPassword()", content.contains("signInWithEmailAndPassword"))
        }

        val syncRepoFile = ktFiles.first { it.name == "FirestoreCloudSyncRepository.kt" }
        assertTrue(syncRepoFile.readText().contains("R.string.firestore_database_id"))
        assertTrue(syncRepoFile.readText().contains("ServerTimestampBehavior.ESTIMATE"))
    }
}
