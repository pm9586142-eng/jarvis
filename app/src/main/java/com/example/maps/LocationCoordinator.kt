package com.example.maps

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class DeviceGpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val resolvedLabel: String
)

object LocationCoordinator {

    fun hasForegroundLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentDeviceLocation(context: Context): Result<DeviceGpsFix> = withContext(Dispatchers.IO) {
        if (!hasForegroundLocationPermission(context)) {
            return@withContext Result.failure(
                SecurityException("Location permission not granted. Select a city manually or enable Location access.")
            )
        }

        val fusedClient = LocationServices.getFusedLocationProviderClient(context.applicationContext)
        val tokenSource = CancellationTokenSource()

        val currentLocation = suspendCancellableCoroutine<android.location.Location?> { cont ->
            cont.invokeOnCancellation { tokenSource.cancel() }
            fusedClient.getCurrentLocation(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                tokenSource.token
            ).addOnSuccessListener { loc ->
                if (loc != null) {
                    if (cont.isActive) cont.resume(loc)
                } else {
                    fusedClient.lastLocation
                        .addOnSuccessListener { lastLoc ->
                            if (cont.isActive) cont.resume(lastLoc)
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                }
            }.addOnFailureListener {
                fusedClient.lastLocation
                    .addOnSuccessListener { lastLoc ->
                        if (cont.isActive) cont.resume(lastLoc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }

        if (currentLocation == null) {
            return@withContext Result.failure(
                IllegalStateException("GPS fix unavailable. Ensure device location is enabled or pick a manual city.")
            )
        }

        val resolvedName = reverseGeocodeLabel(
            context = context,
            latitude = currentLocation.latitude,
            longitude = currentLocation.longitude
        ) ?: String.format(Locale.US, "%.4f, %.4f", currentLocation.latitude, currentLocation.longitude)

        Result.success(
            DeviceGpsFix(
                latitude = currentLocation.latitude,
                longitude = currentLocation.longitude,
                accuracyMeters = if (currentLocation.hasAccuracy()) currentLocation.accuracy else null,
                resolvedLabel = resolvedName
            )
        )
    }

    suspend fun reverseGeocodeLabel(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            val geocoder = Geocoder(context.applicationContext, Locale.getDefault())
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)
            }
            val first = addresses?.firstOrNull() ?: return@runCatching null
            listOfNotNull(
                first.locality ?: first.subAdminArea,
                first.adminArea,
                first.countryName
            ).map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(", ")
                .ifBlank { first.getAddressLine(0) }
        }.getOrNull()
    }
}
