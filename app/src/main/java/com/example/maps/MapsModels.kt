package com.example.maps

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import com.example.messaging.MessagingChatMessage
import com.example.messaging.MessagingMessageType
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class LocationSourceMode {
    GPS,
    MANUAL_CITY
}

enum class AmMapsStyleMode(val label: String) {
    COSMIC_DARK("Cosmic HUD"),
    STANDARD("Standard"),
    SATELLITE("Satellite")
}

data class LocationContextState(
    val latitude: Double = 21.1702,
    val longitude: Double = 72.8311,
    val label: String = "Surat, India",
    val mode: LocationSourceMode = LocationSourceMode.MANUAL_CITY,
    val hasGpsPermission: Boolean = false,
    val isFetchingGps: Boolean = false,
    val accuracyMeters: Float? = null,
    val lastUpdatedMs: Long = 0L,
    val statusNote: String? = null
)

data class MapsPlaceItem(
    val id: String,
    val placeId: String = "",
    val title: String,
    val address: String = "",
    val category: String = "Place",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val rating: Double? = null,
    val userRatingCount: Int? = null,
    val openNow: Boolean? = null,
    val googleMapsUri: String = "",
    val snippet: String = "",
    val isGroundedCitation: Boolean = false,
    val isSaved: Boolean = false
)

data class MapsGroundingCitation(
    val title: String,
    val uri: String,
    val placeId: String = "",
    val textSnippet: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class MapsGroundingResult(
    val answerText: String,
    val citations: List<MapsGroundingCitation> = emptyList(),
    val widgetContextToken: String? = null,
    val modelUsed: String = "gemini-4-hydrogen",
    val usedMapsTool: Boolean = true,
    val errorMessage: String? = null
)

data class MapsExplorerUiState(
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val isGrounding: Boolean = false,
    val groundedSummary: String? = null,
    val groundedCitations: List<MapsGroundingCitation> = emptyList(),
    val searchPlaces: List<MapsPlaceItem> = emptyList(),
    val nearbyPlaces: List<MapsPlaceItem> = emptyList(),
    val selectedPlace: MapsPlaceItem? = null,
    val styleMode: AmMapsStyleMode = AmMapsStyleMode.COSMIC_DARK,
    val showSavedOnly: Boolean = false,
    val widgetContextToken: String? = null,
    val activeModelLabel: String = "gemini-4-hydrogen",
    val errorMessage: String? = null,
    val statusBanner: String? = null
)

data class SharedLocationCardData(
    val title: String,
    val addressOrSummary: String,
    val latitude: Double?,
    val longitude: Double?,
    val placeId: String,
    val googleMapsUri: String
)

object MapsCitationCodec {
    fun encodeCitationsJson(citations: List<MapsGroundingCitation>): String? {
        if (citations.isEmpty()) return null
        val arr = JSONArray()
        citations.take(12).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("title", item.title)
                    put("uri", item.uri)
                    put("placeId", item.placeId)
                    put("textSnippet", item.textSnippet)
                    if (item.latitude != null) put("latitude", item.latitude)
                    if (item.longitude != null) put("longitude", item.longitude)
                }
            )
        }
        return arr.toString()
    }

    fun decodeCitationsJson(raw: String?): List<MapsGroundingCitation> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val uri = obj.optString("uri").trim()
                    if (title.isBlank() && uri.isBlank()) continue
                    val lat = obj.optDouble("latitude", Double.NaN).takeIf { !it.isNaN() }
                    val lng = obj.optDouble("longitude", Double.NaN).takeIf { !it.isNaN() }
                    add(
                        MapsGroundingCitation(
                            title = title.ifBlank { "Google Maps Place" },
                            uri = uri,
                            placeId = obj.optString("placeId").trim(),
                            textSnippet = obj.optString("textSnippet").trim(),
                            latitude = lat,
                            longitude = lng
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

object MapsMessageCodec {
    const val AM_LOCATION_MIME_TYPE = "application/vnd.am.location"

    fun isMapsApiKeyConfigured(): Boolean {
        val key = BuildConfig.MAPS_API_KEY.trim()
        return key.isNotBlank() && !key.equals("MY_MAPS_API_KEY", ignoreCase = true) && !key.equals("UNSET", ignoreCase = true)
    }

    fun buildGoogleMapsPlaceUrl(
        title: String,
        latitude: Double?,
        longitude: Double?,
        placeId: String = ""
    ): String {
        val cleanId = placeId.removePrefix("places/").trim()
        val encodedQuery = Uri.encode(
            if (latitude != null && longitude != null) {
                String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
            } else {
                title.ifBlank { "Location" }
            }
        )
        return buildString {
            append("https://www.google.com/maps/search/?api=1&query=")
            append(encodedQuery)
            if (cleanId.isNotBlank()) {
                append("&query_place_id=")
                append(Uri.encode(cleanId))
            }
        }
    }

    fun encodeStorageMetadata(latitude: Double?, longitude: Double?, placeId: String = ""): String {
        val coords = if (latitude != null && longitude != null) {
            String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
        } else {
            ""
        }
        val cleanId = placeId.trim().take(160)
        return "$coords|$cleanId".take(500)
    }

    fun formatShareText(
        title: String,
        address: String,
        latitude: Double?,
        longitude: Double?
    ): String {
        val coordLabel = if (latitude != null && longitude != null) {
            String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
        } else {
            ""
        }
        return buildString {
            append("Shared Place: ")
            append(title.ifBlank { "Pinned Location" })
            if (address.isNotBlank()) {
                append("\n")
                append(address)
            }
            if (coordLabel.isNotBlank()) {
                append("\n(")
                append(coordLabel)
                append(")")
            }
        }.take(7500)
    }

    fun decodeLocationMessage(message: MessagingChatMessage): SharedLocationCardData? {
        if (message.type != MessagingMessageType.TEXT) return null
        if (!message.mediaMimeType.equals(AM_LOCATION_MIME_TYPE, ignoreCase = true)) return null

        val rawMeta = message.mediaStoragePath.orEmpty()
        val coordSection = rawMeta.substringBefore('|').trim()
        val placeId = rawMeta.substringAfter('|', "").trim()
        val parts = coordSection.split(',')
        val lat = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
        val lng = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
        val title = message.mediaFileName?.takeIf { it.isNotBlank() } ?: "Shared Place"
        val url = message.mediaUrl?.takeIf { it.isNotBlank() }
            ?: buildGoogleMapsPlaceUrl(title, lat, lng, placeId)

        val cleanedSummary = message.text
            .removePrefix("Shared Place: $title")
            .trim()
            .ifBlank {
                if (lat != null && lng != null) {
                    String.format(Locale.US, "%.5f, %.5f", lat, lng)
                } else {
                    "Tap to view on AM Maps"
                }
            }

        return SharedLocationCardData(
            title = title,
            addressOrSummary = cleanedSummary,
            latitude = lat,
            longitude = lng,
            placeId = placeId,
            googleMapsUri = url
        )
    }
}

object MapsIntentHelper {
    fun openTurnByTurnDirections(
        context: Context,
        latitude: Double?,
        longitude: Double?,
        label: String,
        fallbackUri: String = ""
    ): Boolean {
        val candidates = buildList {
            if (latitude != null && longitude != null) {
                add("google.navigation:q=$latitude,$longitude")
                add("geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(label.ifBlank { "Destination" })})")
            } else if (label.isNotBlank()) {
                add("google.navigation:q=${Uri.encode(label)}")
                add("geo:0,0?q=${Uri.encode(label)}")
            }
            if (fallbackUri.isNotBlank()) {
                add(fallbackUri)
            } else if (latitude != null && longitude != null) {
                add(MapsMessageCodec.buildGoogleMapsPlaceUrl(label, latitude, longitude))
            }
        }

        for (uriStr in candidates) {
            val launched = runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (uriStr.startsWith("google.navigation:") || uriStr.startsWith("geo:")) {
                        setPackage("com.google.android.apps.maps")
                    }
                }
                context.startActivity(intent)
                true
            }.getOrElse {
                runCatching {
                    val genericIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(genericIntent)
                    true
                }.getOrDefault(false)
            }
            if (launched) return true
        }
        return false
    }

    fun openExternalMapsUri(context: Context, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

object CosmicMapStyle {
    const val DARK_COSMIC_HUD_JSON = """
    [
      {"elementType":"geometry","stylers":[{"color":"#040b18"}]},
      {"elementType":"labels.icon","stylers":[{"visibility":"simplified"},{"saturation":-30}]},
      {"elementType":"labels.text.fill","stylers":[{"color":"#9cb7d4"}]},
      {"elementType":"labels.text.stroke","stylers":[{"color":"#020711"},{"weight":3}]},
      {"featureType":"administrative","elementType":"geometry","stylers":[{"color":"#164b78"}]},
      {"featureType":"administrative.country","elementType":"labels.text.fill","stylers":[{"color":"#55e5ff"}]},
      {"featureType":"administrative.locality","elementType":"labels.text.fill","stylers":[{"color":"#f1f7ff"}]},
      {"featureType":"landscape.natural","elementType":"geometry","stylers":[{"color":"#061121"}]},
      {"featureType":"poi","elementType":"geometry","stylers":[{"color":"#091b33"}]},
      {"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#07232c"}]},
      {"featureType":"poi.park","elementType":"labels.text.fill","stylers":[{"color":"#00d6a0"}]},
      {"featureType":"road","elementType":"geometry.fill","stylers":[{"color":"#0d2645"}]},
      {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#07172b"}]},
      {"featureType":"road.arterial","elementType":"geometry.fill","stylers":[{"color":"#123762"}]},
      {"featureType":"road.highway","elementType":"geometry.fill","stylers":[{"color":"#164a84"}]},
      {"featureType":"road.highway","elementType":"geometry.stroke","stylers":[{"color":"#00ddf5"}]},
      {"featureType":"road.highway","elementType":"labels.text.fill","stylers":[{"color":"#7beaff"}]},
      {"featureType":"transit","elementType":"geometry","stylers":[{"color":"#0e2b4d"}]},
      {"featureType":"transit.station","elementType":"labels.text.fill","stylers":[{"color":"#a78bfa"}]},
      {"featureType":"water","elementType":"geometry","stylers":[{"color":"#020915"}]},
      {"featureType":"water","elementType":"labels.text.fill","stylers":[{"color":"#38bdf8"}]}
    ]
    """
}
