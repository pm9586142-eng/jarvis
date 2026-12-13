package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiRepository
import com.example.ai.JarvisBrainEngine
import com.example.data.db.JarvisDatabase
import com.example.data.db.SavedPlaceEntity
import com.example.data.db.SavedPlaceSyncStatus
import com.example.maps.AmMapsStyleMode
import com.example.maps.LocationContextState
import com.example.maps.LocationSourceMode
import com.example.maps.MapsCitationCodec
import com.example.maps.MapsExplorerUiState
import com.example.maps.MapsGroundingCitation
import com.example.maps.MapsMessageCodec
import com.example.maps.MapsPlaceItem
import com.example.maps.MapsPlatformClient
import com.example.messaging.MessagingChatMessage
import com.example.messaging.MessagingMessageType
import com.example.messaging.MessagingThemePreference
import com.example.ui.components.NearbyPlacesDashboardCard
import com.example.ui.screens.MapsExplorerContent
import com.example.ui.screens.MapsGroundingCitationsDeck
import com.example.ui.screens.messages.MessagesThemeProvider
import com.example.ui.screens.messages.SharedLocationBubbleCard
import com.example.ui.theme.JarvisTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp")
class MapsGroundingAndPlatformTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var db: JarvisDatabase? = null

    @After
    fun tearDown() {
        db?.close()
    }

    @Test
    fun `AiRepository buildMapsGroundingRequestJson sets googleMaps tool and latLng retrievalConfig`() {
        val req = AiRepository.buildMapsGroundingRequestJson(
            query = "Best espresso bars nearby",
            systemInstruction = "Be concise.",
            latitude = 21.1702,
            longitude = 72.8311,
            enableWidget = true
        )

        val tools = req.getJSONArray("tools")
        assertEquals(1, tools.length())
        val googleMapsTool = tools.getJSONObject(0).getJSONObject("googleMaps")
        assertTrue(googleMapsTool.getBoolean("enableWidget"))

        val latLng = req.getJSONObject("toolConfig")
            .getJSONObject("retrievalConfig")
            .getJSONObject("latLng")
        assertEquals(21.1702, latLng.getDouble("latitude"), 0.0001)
        assertEquals(72.8311, latLng.getDouble("longitude"), 0.0001)
    }

    @Test
    fun `AiRepository parseMapsGroundingResponse extracts citations, deduplicates places, and reads widget token`() {
        val raw = JSONObject(
            """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [{"text": "Try Cosmic Espresso on Canal Road."}]
                  },
                  "groundingMetadata": {
                    "googleMapsWidgetContextToken": "widget_tok_987",
                    "groundingChunks": [
                      {
                        "maps": {
                          "title": "Cosmic Espresso",
                          "uri": "https://maps.google.com/?cid=101",
                          "placeId": "places/abc123",
                          "text": "Open until 11 PM"
                        }
                      },
                      {
                        "maps": {
                          "title": "Cosmic Espresso",
                          "uri": "https://maps.google.com/?cid=101",
                          "placeId": "places/abc123",
                          "text": "Duplicate entry"
                        }
                      },
                      {
                        "maps": {
                          "title": "Riverfront Park",
                          "placeId": "places/park456",
                          "text": "Evening jogging trail"
                        }
                      }
                    ]
                  }
                }
              ]
            }
            """.trimIndent()
        )

        val parsed = AiRepository.parseMapsGroundingResponse(raw, "gemini-4-hydrogen")
        assertEquals("Try Cosmic Espresso on Canal Road.", parsed.answerText)
        assertEquals("widget_tok_987", parsed.widgetContextToken)
        assertEquals("gemini-4-hydrogen", parsed.modelUsed)
        assertEquals(2, parsed.citations.size)
        assertEquals("Cosmic Espresso", parsed.citations[0].title)
        assertEquals("https://maps.google.com/?cid=101", parsed.citations[0].uri)
        assertTrue(parsed.citations[1].uri.contains("query_place_id=park456"))
    }

    @Test
    fun `JarvisBrainEngine isLocationOrMapsQuery distinguishes place queries from code and system prompts`() {
        assertTrue(JarvisBrainEngine.isLocationOrMapsQuery("Find best cafes near me"))
        assertTrue(JarvisBrainEngine.isLocationOrMapsQuery("Where is the nearest EV charging station in Surat?"))
        assertTrue(JarvisBrainEngine.isLocationOrMapsQuery("Directions to Mumbai Airport"))

        assertFalse(JarvisBrainEngine.isLocationOrMapsQuery("Fix Kotlin build error in Gradle"))
        assertFalse(JarvisBrainEngine.isLocationOrMapsQuery("Check my RAM and battery health"))
        assertFalse(JarvisBrainEngine.isLocationOrMapsQuery("Write a regex to parse JSON"))
    }

    @Test
    fun `MapsPlatformClient parses Places API v1 payload and returns graceful failure when key missing`() = runBlocking {
        val samplePayload = """
            {
              "places": [
                {
                  "id": "ChIJ_place_1",
                  "displayName": {"text": "Starlight Roasters"},
                  "formattedAddress": "120 Piplod Main Rd, Surat",
                  "location": {"latitude": 21.154, "longitude": 72.771},
                  "rating": 4.7,
                  "userRatingCount": 340,
                  "googleMapsUri": "https://maps.google.com/?cid=555",
                  "primaryTypeDisplayName": {"text": "Coffee Shop"},
                  "currentOpeningHours": {"openNow": true}
                }
              ]
            }
        """.trimIndent()

        val places = MapsPlatformClient.parsePlacesResponse(samplePayload)
        assertEquals(1, places.size)
        val first = places.first()
        assertEquals("ChIJ_place_1", first.placeId)
        assertEquals("Starlight Roasters", first.title)
        assertEquals("Coffee Shop", first.category)
        assertEquals(4.7, first.rating ?: 0.0, 0.01)
        assertEquals(true, first.openNow)

        val unconfiguredClient = MapsPlatformClient(apiKeyProvider = { "" })
        val missingRes = unconfiguredClient.searchText("coffee", 21.17, 72.83)
        assertTrue(missingRes.isFailure)
        assertTrue(missingRes.exceptionOrNull()?.message?.contains("MAPS_API_KEY") == true)
    }

    @Test
    fun `MapsCitationCodec and MapsMessageCodec round-trip citations and shared location messages`() {
        val citations = listOf(
            MapsGroundingCitation(
                title = "Observatory Dome",
                uri = "https://maps.google.com/?q=21.17,72.83",
                placeId = "places/obs1",
                textSnippet = "Open now",
                latitude = 21.17,
                longitude = 72.83
            )
        )
        val encodedJson = MapsCitationCodec.encodeCitationsJson(citations)
        val decodedCitations = MapsCitationCodec.decodeCitationsJson(encodedJson)
        assertEquals(1, decodedCitations.size)
        assertEquals("Observatory Dome", decodedCitations.first().title)
        assertEquals(21.17, decodedCitations.first().latitude ?: 0.0, 0.0001)

        val msg = MessagingChatMessage(
            id = "m_loc_1",
            conversationId = "conv_1",
            senderUid = "u_1",
            senderName = "Aarav",
            type = MessagingMessageType.TEXT,
            text = MapsMessageCodec.formatShareText("Dumas Beach", "Surat Coast, Gujarat", 21.0842, 72.7145),
            mediaMimeType = MapsMessageCodec.AM_LOCATION_MIME_TYPE,
            mediaFileName = "Dumas Beach",
            mediaStoragePath = MapsMessageCodec.encodeStorageMetadata(21.0842, 72.7145, "places/dumas"),
            mediaUrl = MapsMessageCodec.buildGoogleMapsPlaceUrl("Dumas Beach", 21.0842, 72.7145, "places/dumas")
        )
        val card = MapsMessageCodec.decodeLocationMessage(msg)
        assertNotNull(card)
        assertEquals("Dumas Beach", card?.title)
        assertEquals(21.0842, card?.latitude ?: 0.0, 0.0001)
        assertEquals(72.7145, card?.longitude ?: 0.0, 0.0001)
        assertEquals("places/dumas", card?.placeId)

        val plainTextMsg = msg.copy(mediaMimeType = null)
        assertNull(MapsMessageCodec.decodeLocationMessage(plainTextMsg))
    }

    @Test
    fun `SavedPlaceDao inserts, matches, marks synced, and soft-deletes places`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val memDb = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db = memDb
        val dao = memDb.savedPlaceDao()

        val rowId = dao.insert(
            SavedPlaceEntity(
                placeId = "places/cafe_1",
                title = "Nebula Coffee",
                address = "Vesu, Surat",
                category = "Cafe",
                latitude = 21.145,
                longitude = 72.785
            )
        )
        assertTrue(rowId > 0L)

        val active = dao.getAllActive().first()
        assertEquals(1, active.size)
        assertEquals(SavedPlaceSyncStatus.PENDING_UPSERT, active.first().syncStatus)

        val matched = dao.findActiveMatch("places/cafe_1", 21.145, 72.785, "Nebula Coffee")
        assertNotNull(matched)

        dao.markSynced(rowId)
        assertEquals(0, dao.getPendingSync().size)

        dao.softDelete(rowId)
        assertEquals(0, dao.getAllActive().first().size)
        val pendingDelete = dao.getPendingSync()
        assertEquals(1, pendingDelete.size)
        assertEquals(SavedPlaceSyncStatus.PENDING_DELETE, pendingDelete.first().syncStatus)
    }

    @Test
    fun `MapsExplorerContent renders HUD, missing key notice, grounded summary, and search triggers`() {
        var searchedQuery = ""
        var selectedStyle: AmMapsStyleMode? = null
        var toggledSaveTitle = ""

        val samplePlace = MapsPlaceItem(
            id = "p_1",
            placeId = "places/p_1",
            title = "Cosmic Bean Cafe",
            address = "VIP Road, Surat",
            category = "Cafe",
            latitude = 21.142,
            longitude = 72.788,
            rating = 4.8,
            openNow = true
        )

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                MapsExplorerContent(
                    locationContext = LocationContextState(
                        latitude = 21.1702,
                        longitude = 72.8311,
                        label = "Surat, India",
                        mode = LocationSourceMode.MANUAL_CITY
                    ),
                    explorerState = MapsExplorerUiState(
                        groundedSummary = "Top coffee spot near VIP Road.",
                        groundedCitations = listOf(
                            MapsGroundingCitation(
                                title = "Cosmic Bean Cafe",
                                uri = "https://maps.google.com/?q=21.142,72.788",
                                placeId = "places/p_1"
                            )
                        ),
                        nearbyPlaces = listOf(samplePlace),
                        selectedPlace = samplePlace
                    ),
                    savedPlaces = emptyList(),
                    citySearchResults = emptyList(),
                    isSearchingCity = false,
                    isMapsKeyConfigured = false,
                    onBack = {},
                    onSearch = { searchedQuery = it },
                    onLoadNearby = {},
                    onRequestGpsPermissionOrRefresh = {},
                    onSearchCities = {},
                    onSelectManualCity = {},
                    onSelectStyleMode = { selectedStyle = it },
                    onToggleSavedOnly = {},
                    onSelectPlace = {},
                    onToggleSavePlace = { toggledSaveTitle = it.title },
                    onDirections = {},
                    onOpenExternalCitation = {},
                    onOpenCitationInExplorer = {},
                    onShareToMessages = {},
                    mapCanvasContent = { mod ->
                        Box(modifier = mod.testTag("test_dummy_map_canvas"))
                    }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150)

        composeTestRule.onNodeWithTag("maps_api_key_banner").assertExists()
        composeTestRule.onNodeWithTag("test_dummy_map_canvas").assertExists()
        composeTestRule.onNodeWithTag("maps_grounding_summary_card").assertExists()

        composeTestRule.onNodeWithTag("maps_search_input").performTextInput("Pharmacies")
        composeTestRule.onNodeWithTag("maps_search_btn").performClick()
        assertEquals("Pharmacies", searchedQuery)

        composeTestRule.onNodeWithTag("maps_style_satellite").performClick()
        assertEquals(AmMapsStyleMode.SATELLITE, selectedStyle)

        composeTestRule.onNodeWithTag("maps_save_btn_p_1").performClick()
        assertEquals("Cosmic Bean Cafe", toggledSaveTitle)
    }

    @Test
    fun `NearbyPlacesDashboardCard, MapsGroundingCitationsDeck, and SharedLocationBubbleCard dispatch clicks`() {
        var explored = false
        var citationOpened = ""
        var sharedCardOpened = false

        val nearbyItem = MapsPlaceItem(
            id = "np_1",
            placeId = "places/np_1",
            title = "Tapi Riverfront",
            category = "Park",
            latitude = 21.18,
            longitude = 72.81
        )
        val citation = MapsGroundingCitation(
            title = "Tapi Riverfront",
            uri = "https://maps.google.com/?q=21.18,72.81",
            placeId = "places/np_1",
            textSnippet = "Scenic walkway"
        )
        val sharedMsg = MessagingChatMessage(
            id = "msg_loc_9",
            conversationId = "c_1",
            senderUid = "u_1",
            senderName = "Aarav",
            type = MessagingMessageType.TEXT,
            text = MapsMessageCodec.formatShareText("Tapi Riverfront", "Adajan, Surat", 21.18, 72.81),
            mediaMimeType = MapsMessageCodec.AM_LOCATION_MIME_TYPE,
            mediaFileName = "Tapi Riverfront",
            mediaStoragePath = MapsMessageCodec.encodeStorageMetadata(21.18, 72.81, "places/np_1")
        )
        val decodedCard = MapsMessageCodec.decodeLocationMessage(sharedMsg)!!

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                MessagesThemeProvider(preference = MessagingThemePreference.DARK) {
                    androidx.compose.foundation.layout.Column {
                        NearbyPlacesDashboardCard(
                            locationContext = LocationContextState(label = "Surat, India"),
                            nearbyPlaces = listOf(nearbyItem),
                            savedPlaces = emptyList(),
                            isLoading = false,
                            onExploreAmMaps = { explored = true },
                            onRequestGpsOrRefresh = {},
                            onSelectPlace = {},
                            onSearchCategory = {}
                        )
                        MapsGroundingCitationsDeck(
                            messageId = 42L,
                            citations = listOf(citation),
                            onOpenInAmMaps = { citationOpened = it.title }
                        )
                        SharedLocationBubbleCard(
                            sharedLocation = decodedCard,
                            messageId = sharedMsg.id,
                            textPrimaryColor = Color.White,
                            textMutedColor = Color.LightGray,
                            onOpenInAmMaps = { sharedCardOpened = true },
                            onDirections = {}
                        )
                    }
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150)

        composeTestRule.onNodeWithTag("dashboard_nearby_maps_card").assertExists()
        composeTestRule.onNodeWithTag("dashboard_explore_maps_btn").performClick()
        assertTrue(explored)

        composeTestRule.onNodeWithTag("chat_maps_citations_card_42").assertExists()
        composeTestRule.onNodeWithTag("chat_maps_view_btn_42_0").performClick()
        assertEquals("Tapi Riverfront", citationOpened)

        composeTestRule.onNodeWithTag("message_location_card_msg_loc_9").assertExists()
        composeTestRule.onNodeWithText("Pin: 21.18000, 72.81000").assertExists()
        composeTestRule.onNodeWithTag("message_location_open_maps_msg_loc_9").performClick()
        assertTrue(sharedCardOpened)
    }
}
