package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.features.VideoAspectRatio
import com.example.features.VideoGenerationRepository
import com.example.ui.JarvisViewModel
import com.example.ui.screens.VideoStudioScreen
import com.example.ui.theme.JarvisTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class VideoGenerationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `aspect ratio normalization allows strictly 16_9 and 9_16`() {
        assertEquals("16:9", VideoGenerationRepository.normalizeAspectRatio("16:9"))
        assertEquals("16:9", VideoGenerationRepository.normalizeAspectRatio("landscape"))
        assertEquals("9:16", VideoGenerationRepository.normalizeAspectRatio("9:16"))
        assertEquals("9:16", VideoGenerationRepository.normalizeAspectRatio("portrait"))
        assertEquals("9:16", VideoGenerationRepository.normalizeAspectRatio("Vertical"))

        assertNull(VideoGenerationRepository.normalizeAspectRatio("4:3"))
        assertNull(VideoGenerationRepository.normalizeAspectRatio("1:1"))
        assertNull(VideoGenerationRepository.normalizeAspectRatio("21:9"))
        assertNull(VideoGenerationRepository.normalizeAspectRatio(""))
    }

    @Test
    fun `buildInteractionRequestJson uses gemini-omni-1_2-flash and strict aspect ratio`() {
        val landscapePayload = VideoGenerationRepository.buildInteractionRequestJson(
            prompt = "Neon futuristic drone flight",
            aspectRatio = "16:9",
            duration = "8s"
        )
        assertEquals("gemini-omni-1.2-flash", landscapePayload.getString("model"))
        assertEquals("Neon futuristic drone flight", landscapePayload.getString("input"))
        val rf = landscapePayload.getJSONObject("response_format")
        assertEquals("video", rf.getString("type"))
        assertEquals("16:9", rf.getString("aspect_ratio"))
        assertEquals("8s", rf.getString("duration"))
        assertEquals("720p", rf.getString("resolution"))
        assertFalse(landscapePayload.has("previous_interaction_id"))

        val editPayload = VideoGenerationRepository.buildInteractionRequestJson(
            prompt = "Add golden hour lighting",
            aspectRatio = "9:16",
            duration = "5s",
            previousInteractionId = "inter_abc123"
        )
        assertEquals("9:16", editPayload.getJSONObject("response_format").getString("aspect_ratio"))
        assertEquals("inter_abc123", editPayload.getString("previous_interaction_id"))

        assertThrows(IllegalArgumentException::class.java) {
            VideoGenerationRepository.buildInteractionRequestJson(
                prompt = "Test",
                aspectRatio = "1:1"
            )
        }
    }

    @Test
    fun `parseInteractionPayload extracts outputs, output_video fallback, pending, and failed states`() {
        val completedOutputs = JSONObject().apply {
            put("id", "inter_done_1")
            put("status", "completed")
            put(
                "outputs",
                JSONArray()
                    .put(JSONObject().apply {
                        put("type", "text")
                        put("text", "Rendered 16:9 scene")
                    })
                    .put(JSONObject().apply {
                        put("type", "video")
                        put("mime_type", "video/mp4")
                        put("data", "AAAAIGZ0eXBtcDQy")
                    })
            )
        }
        val parsedDone = VideoGenerationRepository.parseInteractionPayload(completedOutputs)
        assertEquals("inter_done_1", parsedDone.interactionId)
        assertFalse(parsedDone.isPending)
        assertFalse(parsedDone.isFailed)
        assertEquals("AAAAIGZ0eXBtcDQy", parsedDone.videoBase64)
        assertEquals("video/mp4", parsedDone.mimeType)
        assertEquals("Rendered 16:9 scene", parsedDone.textNotes)

        val pendingObj = JSONObject().apply {
            put("id", "inter_pend_2")
            put("status", "in_progress")
        }
        val parsedPending = VideoGenerationRepository.parseInteractionPayload(pendingObj)
        assertTrue(parsedPending.isPending)
        assertFalse(parsedPending.isFailed)

        val fallbackOutputVideo = JSONObject().apply {
            put("id", "inter_uri_3")
            put("status", "completed")
            put("output_video", JSONObject().apply {
                put("uri", "https://generativelanguage.googleapis.com/v1beta/files/vid123")
                put("mime_type", "video/mp4")
            })
        }
        val parsedFallback = VideoGenerationRepository.parseInteractionPayload(fallbackOutputVideo)
        assertEquals("https://generativelanguage.googleapis.com/v1beta/files/vid123", parsedFallback.videoUri)

        val stepsPayload = JSONObject().apply {
            put("id", "inter_steps_4")
            put("status", "completed")
            put(
                "steps",
                JSONArray().put(JSONObject().apply {
                    put("type", "model_output")
                    put(
                        "content",
                        JSONArray()
                            .put(JSONObject().apply {
                                put("type", "text")
                                put("text", "9:16 portrait launch sequence")
                            })
                            .put(JSONObject().apply {
                                put("type", "video")
                                put("mime_type", "video/mp4")
                                put("data", "U1RFUF9CQVNFNjQ=")
                            })
                    )
                })
            )
        }
        val parsedSteps = VideoGenerationRepository.parseInteractionPayload(stepsPayload)
        assertEquals("U1RFUF9CQVNFNjQ=", parsedSteps.videoBase64)
        assertEquals("9:16 portrait launch sequence", parsedSteps.textNotes)

        val failedErrorsArr = JSONObject().apply {
            put("id", "inter_fail_5")
            put("status", "failed")
            put("errors", JSONArray().put(JSONObject().apply {
                put("message", "Policy violation detected")
            }))
        }
        val parsedErr = VideoGenerationRepository.parseInteractionPayload(failedErrorsArr)
        assertTrue(parsedErr.isFailed)
        assertEquals("Policy violation detected", parsedErr.errorMessage)
    }

    @Test
    fun `VideoStudioScreen displays 16_9 and 9_16 aspect ratio selectors and enables generate when prompt entered`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        composeTestRule.setContent {
            JarvisTheme {
                VideoStudioScreen(viewModel = vm)
            }
        }

        composeTestRule.onNodeWithTag("video_aspect_16_9").assertExists()
        composeTestRule.onNodeWithTag("video_aspect_9_16").assertExists()
        composeTestRule.onNodeWithTag("video_generate_btn").assertIsNotEnabled()

        composeTestRule.onNodeWithTag("video_aspect_9_16").performClick()
        composeTestRule.onNodeWithTag("video_prompt_input").performTextInput("Rocket lifting off at sunset")
        composeTestRule.onNodeWithTag("video_generate_btn").assertIsEnabled()

        assertEquals(VideoAspectRatio.LANDSCAPE.wireValue, "16:9")
        assertEquals(VideoAspectRatio.PORTRAIT.wireValue, "9:16")
    }
}
