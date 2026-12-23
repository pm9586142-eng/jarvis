package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.agents.JarvisLanguage
import com.example.ui.components.VoiceCommandsCatalog
import com.example.ui.components.VoiceCommandsHelpModal
import com.example.ui.theme.JarvisTheme
import com.example.voice.JarvisDeviceCommandRegistry
import com.example.voice.VoiceCommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class VoiceCommandsHelpModalTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `VoiceCommandsCatalog includes working examples across categories`() {
        assertTrue(VoiceCommandsCatalog.items.isNotEmpty())
        val parsedLocal = VoiceCommandsCatalog.items.any { VoiceCommandParser.parse(it.examplePhrase) != null }
        val parsedDevice = VoiceCommandsCatalog.items.any {
            JarvisDeviceCommandRegistry.parseJarvisDeviceCommand(it.examplePhrase, JarvisLanguage.ENGLISH) != null
        }
        val parsedOpenJarvis = VoiceCommandsCatalog.items.any {
            VoiceCommandParser.parseOpenJarvisDirective(it.examplePhrase) != null
        }
        assertTrue(parsedLocal)
        assertTrue(parsedDevice)
        assertTrue(parsedOpenJarvis)
    }

    @Test
    fun `VoiceCommandsHelpModal filters by category and search and invokes onTryCommand`() {
        var executedPhrase: String? = null
        var dismissed = false

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                VoiceCommandsHelpModal(
                    onDismiss = { dismissed = true },
                    onTryCommand = { executedPhrase = it }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(300)

        composeTestRule.onNodeWithTag("voice_help_modal").assertExists()

        // Filter to Hindi / Hinglish category
        composeTestRule.onNodeWithTag("voice_help_cat_hinglish").performClick()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.onNodeWithTag("voice_help_item_hi_torch").assertExists()
        composeTestRule.onNodeWithTag("voice_help_item_ctrl_security").assertDoesNotExist()

        // Switch back to All, search for "flashlight", tap to try
        composeTestRule.onNodeWithTag("voice_help_cat_all").performClick()
        composeTestRule.mainClock.advanceTimeBy(150)
        composeTestRule.onNodeWithTag("voice_help_search").performTextInput("flashlight")
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.onNodeWithTag("voice_help_item_phone_flashlight_on").assertExists().performClick()
        composeTestRule.mainClock.advanceTimeBy(150)

        assertTrue(dismissed)
        assertEquals("turn on flashlight", executedPhrase)
    }
}
