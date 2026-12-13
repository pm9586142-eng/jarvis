package com.example.maps

import com.example.BuildConfig
import com.example.security.NetworkPolicyGuard.withNetworkPolicyGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MapsApiKeyMissingException(
    message: String = "Configure MAPS_API_KEY in AI Studio Secrets for Google Places discovery and map tiles."
) : IllegalStateException(message)

class MapsPlatformClient(
    private val apiKeyProvider: () -> String = { BuildConfig.MAPS_API_KEY }
) {
    private val client = OkHttpClient.Builder()
        .withNetworkPolicyGuard()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    private fun configuredKeyOrNull(): String? {
        val clean = apiKeyProvider().trim()
        if (clean.isBlank() || clean.equals("MY_MAPS_API_KEY", ignoreCase = true) || clean.equals("UNSET", ignoreCase = true)) {
            return null
        }
        return clean
    }

    suspend fun searchText(
        query: String,
        latitude: Double?,
        longitude: Double?,
        radiusMeters: Double = 10_000.0,
        maxResults: Int = 10
    ): Result<List<MapsPlaceItem>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext Result.success(emptyList())
        val apiKey = configuredKeyOrNull() ?: return@withContext Result.failure(MapsApiKeyMissingException())

        val payload = JSONObject().apply {
            put("textQuery", cleanQuery)
            put("pageSize", maxResults.coerceIn(1, 20))
            if (latitude != null && longitude != null) {
                put("locationBias", JSONObject().apply {
                    put("circle", JSONObject().apply {
                        put("center", JSONObject().apply {
                            put("latitude", latitude)
                            put("longitude", longitude)
                        })
                        put("radius", radiusMeters)
                    })
                })
            }
        }

        val req = Request.Builder()
            .url("https://places.googleapis.com/v1/places:searchText")
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Goog-Api-Key", apiKey)
            .addHeader("X-Goog-FieldMask", PLACES_FIELD_MASK)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        executePlacesCall(req)
    }

    suspend fun searchNearby(
        latitude: Double,
        longitude: Double,
        includedTypes: List<String> = DEFAULT_NEARBY_TYPES,
        radiusMeters: Double = 4_000.0,
        maxResults: Int = 10
    ): Result<List<MapsPlaceItem>> = withContext(Dispatchers.IO) {
        val apiKey = configuredKeyOrNull() ?: return@withContext Result.failure(MapsApiKeyMissingException())

        val payload = JSONObject().apply {
            put("includedTypes", JSONArray(includedTypes))
            put("maxResultCount", maxResults.coerceIn(1, 20))
            put("locationRestriction", JSONObject().apply {
                put("circle", JSONObject().apply {
                    put("center", JSONObject().apply {
                        put("latitude", latitude)
                        put("longitude", longitude)
                    })
                    put("radius", radiusMeters)
                })
            })
        }

        val req = Request.Builder()
            .url("https://places.googleapis.com/v1/places:searchNearby")
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Goog-Api-Key", apiKey)
            .addHeader("X-Goog-FieldMask", PLACES_FIELD_MASK)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        executePlacesCall(req)
    }

    private fun executePlacesCall(request: Request): Result<List<MapsPlaceItem>> {
        return try {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("").ifBlank { "Google Places HTTP ${resp.code}" }
                    return Result.failure(IllegalStateException(errMsg))
                }
                Result.success(parsePlacesResponse(body))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val PLACES_FIELD_MASK =
            "places.id,places.displayName,places.formattedAddress,places.location,places.rating,places.userRatingCount,places.googleMapsUri,places.primaryTypeDisplayName,places.currentOpeningHours.openNow"

        val DEFAULT_NEARBY_TYPES = listOf(
            "cafe",
            "restaurant",
            "park",
            "hospital",
            "pharmacy",
            "transit_station"
        )

        fun parsePlacesResponse(rawJson: String): List<MapsPlaceItem> {
            if (rawJson.isBlank()) return emptyList()
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val places = root.optJSONArray("places") ?: return emptyList()
            return buildList {
                for (i in 0 until places.length()) {
                    val obj = places.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val displayName = obj.optJSONObject("displayName")?.optString("text")?.trim().orEmpty()
                    if (displayName.isBlank()) continue
                    val location = obj.optJSONObject("location")
                    val lat = location?.optDouble("latitude", Double.NaN)?.takeIf { !it.isNaN() }
                    val lng = location?.optDouble("longitude", Double.NaN)?.takeIf { !it.isNaN() }
                    val rating = obj.optDouble("rating", Double.NaN).takeIf { !it.isNaN() }
                    val ratingCount = if (obj.has("userRatingCount")) obj.optInt("userRatingCount") else null
                    val category = obj.optJSONObject("primaryTypeDisplayName")?.optString("text")?.trim()
                        ?.ifBlank { "Place" } ?: "Place"
                    val openNow = obj.optJSONObject("currentOpeningHours")?.let { hours ->
                        if (hours.has("openNow")) hours.optBoolean("openNow") else null
                    }
                    val address = obj.optString("formattedAddress").trim()
                    val mapsUri = obj.optString("googleMapsUri").trim().ifBlank {
                        MapsMessageCodec.buildGoogleMapsPlaceUrl(displayName, lat, lng, id)
                    }
                    add(
                        MapsPlaceItem(
                            id = id.ifBlank { "place_${i}_${displayName.hashCode()}" },
                            placeId = id,
                            title = displayName,
                            address = address,
                            category = category,
                            latitude = lat,
                            longitude = lng,
                            rating = rating,
                            userRatingCount = ratingCount,
                            openNow = openNow,
                            googleMapsUri = mapsUri,
                            snippet = address,
                            isGroundedCitation = false,
                            isSaved = false
                        )
                    )
                }
            }
        }
    }
}
