package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.WeatherCityResult
import com.example.data.db.SavedPlaceEntity
import com.example.maps.AmMapsStyleMode
import com.example.maps.CosmicMapStyle
import com.example.maps.LocationContextState
import com.example.maps.LocationSourceMode
import com.example.maps.MapsExplorerUiState
import com.example.maps.MapsGroundingCitation
import com.example.maps.MapsIntentHelper
import com.example.maps.MapsMessageCodec
import com.example.maps.MapsPlaceItem
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.theme.JarvisThemeTokens
import com.example.ui.theme.LocalJarvisTokens
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.Locale

private val MAPS_QUICK_CATEGORIES = listOf(
    "Cafes",
    "Restaurants",
    "Hospitals",
    "EV Charging",
    "Transit",
    "Parks"
)

@Composable
fun MapsExplorerScreen(
    viewModel: JarvisViewModel,
    mapCanvasContent: (@Composable (Modifier) -> Unit)? = null
) {
    BackHandler { viewModel.navigateBack() }

    val context = LocalContext.current
    val locationContext by viewModel.locationContext.collectAsState()
    val explorerState by viewModel.mapsExplorerState.collectAsState()
    val savedPlaces by viewModel.savedPlaces.collectAsState()
    val citySearchResults by viewModel.weatherCitySearchResults.collectAsState()
    val isSearchingCity by viewModel.isSearchingWeatherCity.collectAsState()
    val isMapsKeyConfigured = remember { MapsMessageCodec.isMapsApiKeyConfigured() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    LaunchedEffect(Unit) {
        if (explorerState.nearbyPlaces.isEmpty() && explorerState.searchPlaces.isEmpty()) {
            viewModel.loadNearbyPlacesForCurrentAnchor()
        }
    }

    MapsExplorerContent(
        locationContext = locationContext,
        explorerState = explorerState,
        savedPlaces = savedPlaces,
        citySearchResults = citySearchResults,
        isSearchingCity = isSearchingCity,
        isMapsKeyConfigured = isMapsKeyConfigured,
        onBack = { viewModel.navigateBack() },
        onSearch = { query -> viewModel.searchAmMaps(query) },
        onLoadNearby = { viewModel.loadNearbyPlacesForCurrentAnchor() },
        onRequestGpsPermissionOrRefresh = {
            if (locationContext.hasGpsPermission) {
                viewModel.refreshDeviceLocation(forceGps = true)
            } else {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        },
        onSearchCities = { viewModel.searchWeatherCities(it) },
        onSelectManualCity = { viewModel.selectManualCityLocation(it) },
        onSelectStyleMode = { viewModel.setMapsStyleMode(it) },
        onToggleSavedOnly = { viewModel.toggleSavedPlacesFilter() },
        onSelectPlace = { viewModel.selectMapPlace(it) },
        onToggleSavePlace = { viewModel.toggleSavePlace(it) },
        onDirections = { place ->
            MapsIntentHelper.openTurnByTurnDirections(
                context = context,
                latitude = place.latitude,
                longitude = place.longitude,
                label = place.title,
                fallbackUri = place.googleMapsUri
            )
        },
        onOpenExternalCitation = { citation ->
            val targetUri = citation.uri.ifBlank {
                MapsMessageCodec.buildGoogleMapsPlaceUrl(
                    title = citation.title,
                    latitude = citation.latitude,
                    longitude = citation.longitude,
                    placeId = citation.placeId
                )
            }
            MapsIntentHelper.openExternalMapsUri(context, targetUri)
        },
        onOpenCitationInExplorer = { citation ->
            viewModel.openCitationInAmMaps(citation)
        },
        onShareToMessages = { place ->
            viewModel.stagePlaceForMessagesShare(place)
            viewModel.navigateTo(ScreenDestination.MESSAGES)
        },
        mapCanvasContent = mapCanvasContent
    )
}

@Composable
fun MapsExplorerContent(
    locationContext: LocationContextState,
    explorerState: MapsExplorerUiState,
    savedPlaces: List<SavedPlaceEntity>,
    citySearchResults: List<WeatherCityResult>,
    isSearchingCity: Boolean,
    isMapsKeyConfigured: Boolean,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onLoadNearby: () -> Unit,
    onRequestGpsPermissionOrRefresh: () -> Unit,
    onSearchCities: (String) -> Unit,
    onSelectManualCity: (WeatherCityResult) -> Unit,
    onSelectStyleMode: (AmMapsStyleMode) -> Unit,
    onToggleSavedOnly: () -> Unit,
    onSelectPlace: (MapsPlaceItem?) -> Unit,
    onToggleSavePlace: (MapsPlaceItem) -> Unit,
    onDirections: (MapsPlaceItem) -> Unit,
    onOpenExternalCitation: (MapsGroundingCitation) -> Unit,
    onOpenCitationInExplorer: (MapsGroundingCitation) -> Unit,
    onShareToMessages: (MapsPlaceItem) -> Unit,
    mapCanvasContent: (@Composable (Modifier) -> Unit)? = null
) {
    val tokens = LocalJarvisTokens.current
    var queryText by rememberSaveable { mutableStateOf(explorerState.searchQuery) }
    var showCityPickerDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(explorerState.searchQuery) {
        if (explorerState.searchQuery.isNotBlank() && explorerState.searchQuery != queryText) {
            queryText = explorerState.searchQuery
        }
    }

    val savedAsItems = remember(savedPlaces) {
        savedPlaces.map { saved ->
            MapsPlaceItem(
                id = "saved_${saved.syncId}",
                placeId = saved.placeId,
                title = saved.title,
                address = saved.address,
                category = saved.category,
                latitude = saved.latitude,
                longitude = saved.longitude,
                rating = saved.rating,
                googleMapsUri = saved.googleMapsUri,
                snippet = saved.notes,
                isSaved = true
            )
        }
    }

    val visiblePlaces = remember(explorerState, savedAsItems) {
        when {
            explorerState.showSavedOnly -> savedAsItems
            explorerState.searchPlaces.isNotEmpty() -> explorerState.searchPlaces
            explorerState.nearbyPlaces.isNotEmpty() -> explorerState.nearbyPlaces
            else -> savedAsItems
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(tokens.screenBg, tokens.surfaceBg, tokens.screenBg)
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MapsExplorerHeader(
                tokens = tokens,
                locationContext = locationContext,
                onBack = onBack,
                onOpenCityPicker = { showCityPickerDialog = true },
                onRefreshGps = onRequestGpsPermissionOrRefresh
            )

            if (!isMapsKeyConfigured) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("maps_api_key_banner"),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF2B1B0E),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Maps API key notice",
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Add MAPS_API_KEY in AI Studio Secrets for Google Maps tiles & Places API. Gemini Maps Grounding and turn-by-turn handoff remain active.",
                            color = Color(0xFFFEF3C7),
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }

            // Search bar & categories
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = queryText,
                        onValueChange = { queryText = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("maps_search_input"),
                        placeholder = {
                            Text(
                                "Search places, cafes, transit near ${locationContext.label}...",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = tokens.textMuted
                            )
                        },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search maps",
                                tint = tokens.accent
                            )
                        },
                        trailingIcon = {
                            if (queryText.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        queryText = ""
                                        onLoadNearby()
                                    },
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        tint = tokens.textMuted
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch(queryText) }),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = tokens.glassBg.copy(alpha = 0.78f),
                            unfocusedContainerColor = tokens.glassBg.copy(alpha = 0.6f),
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = tokens.glassBorder,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary
                        )
                    )
                    Button(
                        onClick = { onSearch(queryText) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
                            .testTag("maps_search_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = Color(0xFF001824)
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text("GO", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                // Quick category & map style controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = explorerState.showSavedOnly,
                        onClick = onToggleSavedOnly,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("maps_saved_filter_btn"),
                        label = { Text("Saved (${savedPlaces.size})", fontSize = 11.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (explorerState.showSavedOnly) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Filter saved places",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tokens.violetAccent.copy(alpha = 0.25f),
                            selectedLabelColor = tokens.textPrimary,
                            selectedLeadingIconColor = tokens.violetAccent
                        )
                    )

                    AmMapsStyleMode.entries.forEach { mode ->
                        val active = explorerState.styleMode == mode
                        FilterChip(
                            selected = active,
                            onClick = { onSelectStyleMode(mode) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("maps_style_${mode.name.lowercase()}"),
                            label = { Text(mode.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.accent.copy(alpha = 0.22f),
                                selectedLabelColor = tokens.accentBright
                            )
                        )
                    }

                    MAPS_QUICK_CATEGORIES.forEach { category ->
                        FilterChip(
                            selected = explorerState.searchQuery.equals(category, ignoreCase = true),
                            onClick = {
                                queryText = category
                                onSearch(category)
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("maps_cat_${category.lowercase().replace(" ", "_")}"),
                            label = { Text(category, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.electricBlue.copy(alpha = 0.25f),
                                selectedLabelColor = tokens.textPrimary
                            )
                        )
                    }
                }
            }

            if (explorerState.isSearching || explorerState.isGrounding || locationContext.isFetchingGps) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = tokens.accent,
                    trackColor = tokens.glassBorder
                )
            }

            // Adaptive map + places/grounding layout
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val isWide = maxWidth >= 700.dp
                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MapViewportContainer(
                            modifier = Modifier
                                .weight(1.1f)
                                .fillMaxHeight(),
                            tokens = tokens,
                            locationContext = locationContext,
                            explorerState = explorerState,
                            visiblePlaces = visiblePlaces,
                            isMapsKeyConfigured = isMapsKeyConfigured,
                            onSelectPlace = onSelectPlace,
                            onOpenCityPicker = { showCityPickerDialog = true },
                            mapCanvasContent = mapCanvasContent
                        )
                        ResultsAndGroundingDeck(
                            modifier = Modifier
                                .weight(0.9f)
                                .fillMaxHeight(),
                            tokens = tokens,
                            locationContext = locationContext,
                            explorerState = explorerState,
                            visiblePlaces = visiblePlaces,
                            onSelectPlace = onSelectPlace,
                            onToggleSavePlace = onToggleSavePlace,
                            onDirections = onDirections,
                            onShareToMessages = onShareToMessages,
                            onOpenExternalCitation = onOpenExternalCitation,
                            onOpenCitationInExplorer = onOpenCitationInExplorer
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MapViewportContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(225.dp),
                            tokens = tokens,
                            locationContext = locationContext,
                            explorerState = explorerState,
                            visiblePlaces = visiblePlaces,
                            isMapsKeyConfigured = isMapsKeyConfigured,
                            onSelectPlace = onSelectPlace,
                            onOpenCityPicker = { showCityPickerDialog = true },
                            mapCanvasContent = mapCanvasContent
                        )
                        ResultsAndGroundingDeck(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            tokens = tokens,
                            locationContext = locationContext,
                            explorerState = explorerState,
                            visiblePlaces = visiblePlaces,
                            onSelectPlace = onSelectPlace,
                            onToggleSavePlace = onToggleSavePlace,
                            onDirections = onDirections,
                            onShareToMessages = onShareToMessages,
                            onOpenExternalCitation = onOpenExternalCitation,
                            onOpenCitationInExplorer = onOpenCitationInExplorer
                        )
                    }
                }
            }
        }
    }

    if (showCityPickerDialog) {
        ManualCityAnchorDialog(
            tokens = tokens,
            currentLocation = locationContext,
            cityResults = citySearchResults,
            isSearching = isSearchingCity,
            onSearchCities = onSearchCities,
            onSelectCity = {
                onSelectManualCity(it)
                showCityPickerDialog = false
            },
            onSwitchToGps = {
                onRequestGpsPermissionOrRefresh()
                showCityPickerDialog = false
            },
            onDismiss = { showCityPickerDialog = false }
        )
    }
}

@Composable
private fun MapsExplorerHeader(
    tokens: JarvisThemeTokens,
    locationContext: LocationContextState,
    onBack: () -> Unit,
    onOpenCityPicker: () -> Unit,
    onRefreshGps: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("maps_back_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = tokens.accent
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "AM MAPS EXPLORER",
                color = tokens.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            )
            Text(
                text = "GEMINI-4-HYDROGEN GROUNDING",
                color = tokens.accent,
                fontSize = 10.sp,
                letterSpacing = 0.9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            onClick = onOpenCityPicker,
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("maps_location_anchor_btn"),
            shape = RoundedCornerShape(999.dp),
            color = tokens.glassBg.copy(alpha = 0.9f),
            border = BorderStroke(
                1.dp,
                if (locationContext.mode == LocationSourceMode.GPS) tokens.onlineGreen else tokens.accent
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (locationContext.mode == LocationSourceMode.GPS) {
                        Icons.Default.GpsFixed
                    } else {
                        Icons.Default.LocationCity
                    },
                    contentDescription = "Location anchor",
                    tint = if (locationContext.mode == LocationSourceMode.GPS) tokens.onlineGreen else tokens.accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = locationContext.label.take(18),
                    color = tokens.textPrimary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onRefreshGps,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("maps_refresh_gps_btn")
        ) {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = "Use device GPS location",
                tint = if (locationContext.hasGpsPermission) tokens.onlineGreen else tokens.accent
            )
        }
    }
}

@Composable
private fun MapViewportContainer(
    modifier: Modifier,
    tokens: JarvisThemeTokens,
    locationContext: LocationContextState,
    explorerState: MapsExplorerUiState,
    visiblePlaces: List<MapsPlaceItem>,
    isMapsKeyConfigured: Boolean,
    onSelectPlace: (MapsPlaceItem?) -> Unit,
    onOpenCityPicker: () -> Unit,
    mapCanvasContent: (@Composable (Modifier) -> Unit)?
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .testTag("maps_viewport"),
        shape = RoundedCornerShape(16.dp),
        color = tokens.glassBg,
        border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.5f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (mapCanvasContent != null) {
                mapCanvasContent(Modifier.fillMaxSize())
            } else if (isMapsKeyConfigured) {
                val targetLat = explorerState.selectedPlace?.latitude ?: locationContext.latitude
                val targetLng = explorerState.selectedPlace?.longitude ?: locationContext.longitude
                val targetZoom = if (explorerState.selectedPlace?.latitude != null) 14.5f else 12.6f

                val cameraPositionState = rememberCameraPositionState {
                    position = CameraPosition.fromLatLngZoom(LatLng(targetLat, targetLng), targetZoom)
                }

                LaunchedEffect(targetLat, targetLng, explorerState.selectedPlace?.id) {
                    runCatching {
                        cameraPositionState.animate(
                            CameraUpdateFactory.newLatLngZoom(LatLng(targetLat, targetLng), targetZoom),
                            durationMs = 550
                        )
                    }
                }

                val mapStyleOptions = remember(explorerState.styleMode) {
                    if (explorerState.styleMode == AmMapsStyleMode.COSMIC_DARK) {
                        runCatching { MapStyleOptions(CosmicMapStyle.DARK_COSMIC_HUD_JSON) }.getOrNull()
                    } else {
                        null
                    }
                }

                val mapType = when (explorerState.styleMode) {
                    AmMapsStyleMode.SATELLITE -> MapType.HYBRID
                    AmMapsStyleMode.COSMIC_DARK, AmMapsStyleMode.STANDARD -> MapType.NORMAL
                }

                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                    cameraPositionState = cameraPositionState,
                    properties = MapProperties(
                        mapType = mapType,
                        mapStyleOptions = mapStyleOptions,
                        isMyLocationEnabled = locationContext.hasGpsPermission
                    ),
                    uiSettings = MapUiSettings(
                        zoomControlsEnabled = false,
                        compassEnabled = true,
                        myLocationButtonEnabled = false,
                        mapToolbarEnabled = false
                    )
                ) {
                    // Anchor marker
                    Marker(
                        state = MarkerState(position = LatLng(locationContext.latitude, locationContext.longitude)),
                        title = locationContext.label,
                        snippet = if (locationContext.mode == LocationSourceMode.GPS) "Live GPS Anchor" else "Manual City Anchor",
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                    )

                    visiblePlaces.forEach { place ->
                        val lat = place.latitude
                        val lng = place.longitude
                        if (lat != null && lng != null) {
                            val hue = when {
                                explorerState.selectedPlace?.id == place.id -> BitmapDescriptorFactory.HUE_CYAN
                                place.isSaved -> BitmapDescriptorFactory.HUE_VIOLET
                                place.isGroundedCitation -> BitmapDescriptorFactory.HUE_GREEN
                                else -> BitmapDescriptorFactory.HUE_ORANGE
                            }
                            Marker(
                                state = MarkerState(position = LatLng(lat, lng)),
                                title = place.title,
                                snippet = place.address.ifBlank { place.category },
                                icon = BitmapDescriptorFactory.defaultMarker(hue),
                                onClick = {
                                    onSelectPlace(place)
                                    false
                                }
                            )
                        }
                    }
                }
            } else {
                // Interactive Cosmic HUD Coordinate Radar fallback when MAPS_API_KEY is not set
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    tokens.accent.copy(alpha = 0.14f),
                                    tokens.surfaceBg,
                                    tokens.screenBg
                                )
                            )
                        )
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Map,
                            contentDescription = "AM Maps Radar",
                            tint = tokens.accent,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "${locationContext.label} (${String.format(Locale.US, "%.4f, %.4f", locationContext.latitude, locationContext.longitude)})",
                            color = tokens.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Map tiles activate when MAPS_API_KEY is configured. Grounding & Navigation handoff are ready.",
                            color = tokens.textMuted,
                            fontSize = 11.sp
                        )
                        OutlinedButton(
                            onClick = onOpenCityPicker,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            border = BorderStroke(1.dp, tokens.accent)
                        ) {
                            Text("Change Anchor City", color = tokens.accentBright, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Bottom overlay pill inside map viewport showing active coordinates & anchor
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                shape = RoundedCornerShape(999.dp),
                color = tokens.screenBg.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (locationContext.mode == LocationSourceMode.GPS) tokens.onlineGreen else tokens.accent)
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%s • %.3f, %.3f",
                            if (locationContext.mode == LocationSourceMode.GPS) "GPS" else "CITY",
                            locationContext.latitude,
                            locationContext.longitude
                        ),
                        color = tokens.textPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultsAndGroundingDeck(
    modifier: Modifier,
    tokens: JarvisThemeTokens,
    locationContext: LocationContextState,
    explorerState: MapsExplorerUiState,
    visiblePlaces: List<MapsPlaceItem>,
    onSelectPlace: (MapsPlaceItem?) -> Unit,
    onToggleSavePlace: (MapsPlaceItem) -> Unit,
    onDirections: (MapsPlaceItem) -> Unit,
    onShareToMessages: (MapsPlaceItem) -> Unit,
    onOpenExternalCitation: (MapsGroundingCitation) -> Unit,
    onOpenCitationInExplorer: (MapsGroundingCitation) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        explorerState.errorMessage?.let { err ->
            item(key = "maps_error") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF2E1018),
                    border = BorderStroke(1.dp, Color(0xFFF43F5E).copy(alpha = 0.7f))
                ) {
                    Text(
                        text = err,
                        color = Color(0xFFFDA4AF),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        locationContext.statusNote?.let { note ->
            item(key = "loc_note") {
                Text(
                    text = note,
                    color = tokens.textMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        if (!explorerState.groundedSummary.isNullOrBlank()) {
            item(key = "grounded_summary") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("maps_grounding_summary_card"),
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.glassBg.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = "Google Maps Grounding",
                                tint = tokens.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "GOOGLE MAPS GROUNDING • ${explorerState.activeModelLabel.uppercase()}",
                                color = tokens.accentBright,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                        }
                        Text(
                            text = explorerState.groundedSummary,
                            color = tokens.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        if (explorerState.groundedCitations.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                explorerState.groundedCitations.forEachIndexed { idx, citation ->
                                    Surface(
                                        onClick = { onOpenExternalCitation(citation) },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("maps_citation_chip_$idx"),
                                        shape = RoundedCornerShape(10.dp),
                                        color = tokens.surfaceBg,
                                        border = BorderStroke(1.dp, tokens.onlineGreen.copy(alpha = 0.55f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text(
                                                text = citation.title,
                                                color = tokens.textPrimary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = "Open in Google Maps",
                                                tint = tokens.onlineGreen,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (visiblePlaces.isEmpty() && !explorerState.isSearching) {
            item(key = "maps_empty") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.glassBg.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, tokens.glassBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (explorerState.showSavedOnly) "No saved places yet" else "Search for places or ask AM AI",
                            color = tokens.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (explorerState.showSavedOnly) {
                                "Tap the bookmark icon on any place to save it across devices."
                            } else {
                                "Tap a category pill above or enter any query to run Places + gemini-4-hydrogen Maps Grounding."
                            },
                            color = tokens.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        } else {
            items(visiblePlaces, key = { it.id }) { place ->
                val isSelected = explorerState.selectedPlace?.id == place.id
                MapsPlaceCard(
                    tokens = tokens,
                    place = place,
                    isSelected = isSelected,
                    onClick = { onSelectPlace(place) },
                    onToggleSave = { onToggleSavePlace(place) },
                    onDirections = { onDirections(place) },
                    onShareToMessages = { onShareToMessages(place) }
                )
            }
        }
    }
}

@Composable
private fun MapsPlaceCard(
    tokens: JarvisThemeTokens,
    place: MapsPlaceItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleSave: () -> Unit,
    onDirections: () -> Unit,
    onShareToMessages: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("maps_place_card_${place.id}"),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) tokens.glassBg else tokens.surfaceBg.copy(alpha = 0.92f),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) tokens.accent else tokens.glassBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = place.title,
                        color = tokens.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = place.category.uppercase(),
                            color = tokens.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp
                        )
                        place.rating?.let { r ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "Rating",
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f", r),
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        place.openNow?.let { open ->
                            Text(
                                text = if (open) "• OPEN NOW" else "• CLOSED",
                                color = if (open) tokens.onlineGreen else Color(0xFFFDA4AF),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (place.address.isNotBlank()) {
                        Text(
                            text = place.address,
                            color = tokens.textMuted,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("maps_save_btn_${place.id}")
                ) {
                    Icon(
                        imageVector = if (place.isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (place.isSaved) "Remove saved place" else "Save place",
                        tint = if (place.isSaved) tokens.violetAccent else tokens.textMuted
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDirections,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("maps_directions_btn_${place.id}"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, tokens.onlineGreen.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Directions,
                        contentDescription = "Directions",
                        tint = tokens.onlineGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Directions", color = tokens.onlineGreen, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onShareToMessages,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("maps_share_btn_${place.id}"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Share to AM AI Messages",
                        tint = tokens.accentBright,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Share", color = tokens.accentBright, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ManualCityAnchorDialog(
    tokens: JarvisThemeTokens,
    currentLocation: LocationContextState,
    cityResults: List<WeatherCityResult>,
    isSearching: Boolean,
    onSearchCities: (String) -> Unit,
    onSelectCity: (WeatherCityResult) -> Unit,
    onSwitchToGps: () -> Unit,
    onDismiss: () -> Unit
) {
    var cityQuery by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceBg,
        titleContentColor = tokens.textPrimary,
        title = {
            Text("Location Anchor", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Active: ${currentLocation.label} (${if (currentLocation.mode == LocationSourceMode.GPS) "GPS" else "Manual City"})",
                    color = tokens.accentBright,
                    fontSize = 12.sp
                )
                OutlinedButton(
                    onClick = onSwitchToGps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("maps_dialog_use_gps_btn"),
                    border = BorderStroke(1.dp, tokens.onlineGreen)
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = "Use device GPS",
                        tint = tokens.onlineGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Use Live Device GPS", color = tokens.onlineGreen, fontSize = 12.sp)
                }
                OutlinedTextField(
                    value = cityQuery,
                    onValueChange = {
                        cityQuery = it
                        onSearchCities(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("maps_city_search_input"),
                    label = { Text("Or search manual city") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.glassBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    )
                )
                if (isSearching) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = tokens.accent)
                    }
                }
                cityResults.take(5).forEach { city ->
                    Surface(
                        onClick = { onSelectCity(city) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp)),
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.glassBg
                    ) {
                        Text(
                            text = city.displayLabel,
                            color = tokens.textPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = tokens.accent)
            }
        }
    )
}
