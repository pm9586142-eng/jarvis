package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.features.MacroEngine
import com.example.features.MacroRepository
import com.example.features.MacroStep
import com.example.features.MacroStepType
import com.example.features.VoiceMacro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MacroBuilderTest {

    @Test
    fun focusPreset_createsOpenSmartHomeAndFocusLightingSteps() {
        val steps = MacroEngine.createFocusPresetSteps(nowMs = 1700000000000L)
        assertEquals(2, steps.size)
        assertEquals(MacroStepType.OPEN_SCREEN, steps[0].type)
        assertEquals("smart_home", steps[0].target)
        assertEquals("Open Smart Home", steps[0].label)

        assertEquals(MacroStepType.SMART_HOME_SCENE, steps[1].type)
        assertEquals("LAB_FOCUS", steps[1].target)
        assertEquals("Set Lights to Focus", steps[1].label)
    }

    @Test
    fun matchMacroByVoiceOrText_matchesExactWakeAndInvocationPrefixes() {
        val focusMacro = VoiceMacro(
            id = "m_focus",
            name = "Focus Lighting Routine",
            triggerKeyword = "focus mode",
            enabled = true,
            steps = MacroEngine.createFocusPresetSteps()
        )
        val nightMacro = VoiceMacro(
            id = "m_night",
            name = "Night Lock",
            triggerKeyword = "night lock protocol",
            enabled = true,
            steps = listOf(
                MacroStep("s1", MacroStepType.SMART_HOME_SCENE, "Stealth", "STEALTH")
            )
        )
        val disabledMacro = VoiceMacro(
            id = "m_off",
            name = "Disabled Routine",
            triggerKeyword = "disabled test",
            enabled = false,
            steps = listOf(
                MacroStep("s2", MacroStepType.SPEAK_STATUS, "Speak", "Never")
            )
        )

        val macros = listOf(focusMacro, nightMacro, disabledMacro)

        assertEquals("m_focus", MacroEngine.matchMacroByVoiceOrText(macros, "focus mode")?.id)
        assertEquals("m_focus", MacroEngine.matchMacroByVoiceOrText(macros, "Hey AM focus mode")?.id)
        assertEquals("m_focus", MacroEngine.matchMacroByVoiceOrText(macros, "Hey JARVIS, run focus mode!")?.id)
        assertEquals("m_night", MacroEngine.matchMacroByVoiceOrText(macros, "activate macro night lock protocol")?.id)
        assertNull(MacroEngine.matchMacroByVoiceOrText(macros, "disabled test"))
        assertNull(MacroEngine.matchMacroByVoiceOrText(macros, "what is the weather today"))
    }

    @Test
    fun jsonRoundTripAndLocalCachePersistMacrosAccurately() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MacroRepository(
            context = context,
            backendUrlProvider = { "" }
        )

        val original = VoiceMacro(
            id = "macro_roundtrip_1",
            name = "Focus Routine",
            triggerKeyword = "focus lights",
            enabled = true,
            steps = MacroEngine.createFocusPresetSteps(1700000000000L),
            createdAt = 1700000000000L,
            updatedAt = 1700000005000L,
            runCount = 4,
            lastRunAt = 1700000004000L,
            syncStatus = "pending_upsert",
            isDeleted = false
        )

        repo.saveCachedMacros(listOf(original))
        val restored = repo.loadCachedMacros()

        assertEquals(1, restored.size)
        val item = restored.first()
        assertEquals("macro_roundtrip_1", item.id)
        assertEquals("Focus Routine", item.name)
        assertEquals("focus lights", item.triggerKeyword)
        assertEquals(4, item.runCount)
        assertEquals(2, item.steps.size)
        assertEquals("smart_home", item.steps[0].target)
        assertEquals("LAB_FOCUS", item.steps[1].target)
    }

    @Test
    fun mergeMacrosSnapshot_prefersNewerTimestampAndPreservesTombstones() {
        val local = listOf(
            VoiceMacro(
                id = "m1",
                name = "Old Name",
                triggerKeyword = "focus",
                enabled = true,
                steps = MacroEngine.createFocusPresetSteps(),
                createdAt = 1000L,
                updatedAt = 1000L
            ),
            VoiceMacro(
                id = "m_deleted",
                name = "Deleted",
                triggerKeyword = "gone",
                enabled = true,
                steps = MacroEngine.createFocusPresetSteps(),
                createdAt = 1000L,
                updatedAt = 5000L,
                isDeleted = true
            )
        )
        val cloud = listOf(
            VoiceMacro(
                id = "m1",
                name = "Cloud Updated Name",
                triggerKeyword = "focus",
                enabled = true,
                steps = MacroEngine.createFocusPresetSteps(),
                createdAt = 1000L,
                updatedAt = 3000L
            ),
            VoiceMacro(
                id = "m_deleted",
                name = "Deleted Stale Cloud",
                triggerKeyword = "gone",
                enabled = true,
                steps = MacroEngine.createFocusPresetSteps(),
                createdAt = 1000L,
                updatedAt = 2000L,
                isDeleted = false
            )
        )

        val merged = MacroEngine.mergeMacrosSnapshot(local, cloud)
        assertEquals(1, merged.size)
        val survivor = merged.first()
        assertNotNull(survivor)
        assertEquals("Cloud Updated Name", survivor.name)
        assertTrue(merged.none { it.id == "m_deleted" })
    }

    @Test
    fun reorderSteps_movesItemsAndIgnoresOutOfBounds() {
        val stepA = MacroStep("s1", MacroStepType.OPEN_SCREEN, "Open Smart Home", "smart_home")
        val stepB = MacroStep("s2", MacroStepType.SMART_HOME_SCENE, "Set Lights to Focus", "LAB_FOCUS")
        val stepC = MacroStep("s3", MacroStepType.SPEAK_STATUS, "Speak: Ready", "Focus ready")
        val initial = listOf(stepA, stepB, stepC)

        val movedForward = MacroEngine.reorderSteps(initial, 0, 2)
        assertEquals(listOf("s2", "s3", "s1"), movedForward.map { it.id })

        val movedBackward = MacroEngine.reorderSteps(movedForward, 2, 0)
        assertEquals(listOf("s1", "s2", "s3"), movedBackward.map { it.id })

        assertEquals(initial, MacroEngine.reorderSteps(initial, 1, 1))
        assertEquals(initial, MacroEngine.reorderSteps(initial, -1, 1))
        assertEquals(initial, MacroEngine.reorderSteps(initial, 0, 99))
    }

    @Test
    fun macroTemplates_coverMorningRoutineAndSecurityLockWithUniqueInstantiation() {
        val templates = MacroEngine.MACRO_TEMPLATES
        assertTrue(templates.size >= 5)

        val morning = templates.firstOrNull { it.name == "Morning Routine" }
        val security = templates.firstOrNull { it.name == "Security Lock" }
        assertNotNull(morning)
        assertNotNull(security)

        val securityOnly = MacroEngine.filterTemplatesByCategory("SECURITY")
        assertTrue(securityOnly.any { it.id == security!!.id })
        assertTrue(securityOnly.all { it.category == "SECURITY" })

        val validScreenTargets = MacroEngine.SCREEN_OPTIONS.map { it.value }.toSet()
        val validSceneTargets = MacroEngine.SMART_HOME_SCENE_OPTIONS.map { it.value }.toSet()
        for (tpl in templates) {
            assertTrue(tpl.steps.isNotEmpty())
            assertTrue(tpl.suggestedKeyword.isNotBlank())
            for (step in tpl.steps) {
                if (step.type == MacroStepType.OPEN_SCREEN) {
                    assertTrue("Unknown screen target ${step.target}", step.target in validScreenTargets)
                }
                if (step.type == MacroStepType.SMART_HOME_SCENE) {
                    assertTrue("Unknown scene target ${step.target}", step.target in validSceneTargets)
                }
            }
        }

        val firstImport = MacroEngine.instantiateTemplateSteps(morning!!, nowMs = 1700000001000L)
        val secondImport = MacroEngine.instantiateTemplateSteps(morning, nowMs = 1700000002000L)
        assertEquals(morning.steps.size, firstImport.size)
        assertEquals(firstImport.size, firstImport.map { it.id }.toSet().size)
        assertTrue(firstImport.map { it.id } != secondImport.map { it.id })
        assertEquals(morning.steps.map { it.target }, firstImport.map { it.target })
    }
}
