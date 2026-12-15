package com.example.maps

import android.content.Context
import androidx.compose.runtime.Composable
import com.example.ui.JarvisViewModel

enum class AmMapsStyleMode { COSMIC, STANDARD, SATELLITE }
enum class LocationSourceMode { GPS, MANUAL, DEFAULT, MANUAL_CITY }

data class DeviceLocationFix(
    val latitude: Double = 21.1702,
    val longitude: Double = 72.8311,
    val resolvedLabel: String = "Surat, India",
    val accuracyMeters: Float = 10f
)

data class LocationContextState(
    val mode: LocationSourceMode = LocationSourceMode.DEFAULT,
    val hasGpsPermission: Boolean = false,
    val hasForegroundLocationPermission: Boolean = false,
    val latitude: Double = 21.1702,
    val longitude: Double = 72.8311,
    val label: String = "Surat, India",
    val resolvedLabel: String = "Surat, India",
    val accuracyMeters: Float = 0f,
    val isMapsApiKeyConfigured: Boolean = false,
    val statusBanner: String? = null,
    val statusNote: String? = null,
    val isFetchingGps: Boolean = false,
    val lastUpdatedMs: Long = 0L
)

data class MapsPlaceItem(
    val id: String = "",
    val placeId: String = "",
    val title: String = "",
    val address: String = "",
    val category: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val rating: Double? = null,
    val userRatingCount: Long? = null,
    val openNow: Boolean? = null,
    val googleMapsUri: String = "",
    val snippet: String = "",
    val textSnippet: String = "",
    val isSaved: Boolean = false,
    val isGroundedCitation: Boolean = false
)

data class MapsGroundingCitation(
    val title: String = "",
    val textSnippet: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val placeId: String = "",
    val uri: String = ""
)

data class MapsGroundingResult(
    val answerText: String = "",
    val citations: List<MapsGroundingCitation> = emptyList(),
    val nearbyPlaces: List<MapsPlaceItem> = emptyList(),
    val widgetContextToken: String? = null,
    val modelUsed: String = "",
    val errorMessage: String? = null,
    val usedMapsTool: Boolean = false,
    val isGrounding: Boolean = false,
    val groundedSummary: String = "",
    val groundedCitations: List<MapsGroundingCitation> = emptyList(),
    val activeModelLabel: String = "",
    val isGroundedCitation: Boolean = false
)

data class MapsExplorerUiState(
    val searchQuery: String = "",
    val nearbyPlaces: List<MapsPlaceItem> = emptyList(),
    val searchPlaces: List<MapsPlaceItem> = emptyList(),
    val selectedPlace: MapsPlaceItem? = null,
    val isSearching: Boolean = false,
    val errorMessage: String? = null,
    val styleMode: AmMapsStyleMode = AmMapsStyleMode.COSMIC,
    val showSavedOnly: Boolean = false,
    val statusBanner: String? = null,
    val isMapsApiKeyConfigured: Boolean = false,
    val isGrounding: Boolean = false,
    val groundedSummary: String? = null,
    val groundedCitations: List<MapsGroundingCitation> = emptyList(),
    val widgetContextToken: String? = null,
    val activeModelLabel: String = ""
)

object LocationCoordinator {
    fun hasForegroundLocationPermission(context: Any?): Boolean = false
    fun getCurrentLocationState() = LocationContextState()
    fun fetchCurrentDeviceLocation(context: Any?): Result<DeviceLocationFix> =
        Result.success(DeviceLocationFix())
    fun fetchCurrentDeviceLocation(context: Any?, onSuccess: (LocationContextState) -> Unit, onError: (String) -> Unit) {
        onSuccess(LocationContextState())
    }
}

class MapsApiKeyMissingException(message: String = "Maps API key not configured") : Exception(message)

object MapsCitationCodec {
    fun encodeCitationsJson(citations: List<MapsGroundingCitation>): String = "[]"
    fun decodeCitationsJson(json: String?): List<MapsGroundingCitation> = emptyList()
}

object MapsMessageCodec {
    const val AM_LOCATION_MIME_TYPE = "application/vnd.am.location"
    fun isMapsApiKeyConfigured(): Boolean = false
    fun formatShareText(title: String, address: String, latitude: Double, longitude: Double): String = title
    fun formatShareText(title: String, address: String, latitude: Double?, longitude: Double?): String = title
    fun encodeStorageMetadata(latitude: Double, longitude: Double, path: String): String = path
    fun encodeStorageMetadata(latitude: Double?, longitude: Double?, path: String): String = path
    fun buildGoogleMapsPlaceUrl(title: String, latitude: Double, longitude: Double, placeId: String, fallbackUri: String = ""): String = ""
    fun buildGoogleMapsPlaceUrl(title: String, latitude: Double?, longitude: Double?, placeId: String, fallbackUri: String = ""): String = ""
    fun decodeLocationMessage(msg: Any): SharedLocationCardData? = null
}

data class SharedLocationCardData(
    val title: String = "",
    val addressOrSummary: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val placeId: String = "",
    val googleMapsUri: String = ""
)

object MapsIntentHelper {
    fun openTurnByTurnDirections(context: Any, latitude: Double, longitude: Double, label: String, fallbackUri: String = "") {}
    fun openTurnByTurnDirections(context: Any, latitude: Double?, longitude: Double?, label: String, fallbackUri: String = "") {}
    fun openExternalMapsUri(context: Any, uri: String, fallbackUri: String = "") {}
    fun openMapsDirections(context: Any, latitude: Double, longitude: Double, label: String, fallbackUri: String = "") {}
    fun openMapsUri(context: Any, uri: String, fallbackUri: String = "") {}
}

class MapsPlatformClient(val apiKeyProvider: () -> String = { "" }) {
    suspend fun searchNearby(
        latitude: Double? = null,
        longitude: Double? = null,
        radiusMeters: Int = 5000,
        includedTypes: List<String>? = null,
        maxResultCount: Int = 10,
        maxResults: Int = 10
    ): Result<List<MapsPlaceItem>> = Result.success(emptyList())

    suspend fun searchNearby(lat: Double, lng: Double, maxResults: Int = 10): Result<List<MapsPlaceItem>> = Result.success(emptyList())
    suspend fun searchNearby(lat: Double, lng: Double): Result<List<MapsPlaceItem>> = Result.success(emptyList())

    suspend fun searchText(
        query: String,
        latitude: Double? = null,
        longitude: Double? = null,
        radiusMeters: Int = 15000,
        pageSize: Int = 10,
        maxResults: Int = 10
    ): Result<List<MapsPlaceItem>> = Result.success(emptyList())

    suspend fun searchText(query: String, lat: Double, lng: Double): Result<List<MapsPlaceItem>> = Result.success(emptyList())

    companion object {
        fun parsePlacesResponse(json: String): List<MapsPlaceItem> = emptyList()
    }
}

@Composable
fun MapsExplorerScreen(viewModel: JarvisViewModel) {
}
