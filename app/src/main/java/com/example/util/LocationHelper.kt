package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class GeoPoint(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitudeMeters: Double = 0.0,
    val speedKmh: Float = 0.0f,
    val bearingDegrees: Int = 0,
    val addressLines: List<String> = emptyList()
)

object LocationHelper {
    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        if ((lat1 == 0.0 && lon1 == 0.0) || (lat2 == 0.0 && lon2 == 0.0)) return Float.MAX_VALUE
        val out = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, out)
        return out[0]
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): GeoPoint {
        if (!hasLocationPermission(context)) return GeoPoint()
        return try {
            val fused = LocationServices.getFusedLocationProviderClient(context)
            val cts = CancellationTokenSource()
            val fresh = withTimeoutOrNull(4500L) {
                fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            }
            val location = fresh ?: withTimeoutOrNull(2000L) { fused.lastLocation.await() }
            if (location != null) {
                val alt = if (location.hasAltitude()) location.altitude else 0.0
                val spd = if (location.hasSpeed()) (location.speed * 3.6f) else 0.0f
                val brg = if (location.hasBearing()) location.bearing.toInt() else 0
                val addr = withTimeoutOrNull(2500L) {
                    reverseGeocodeLines(context, location.latitude, location.longitude)
                }.orEmpty()
                GeoPoint(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    altitudeMeters = alt,
                    speedKmh = spd,
                    bearingDegrees = brg,
                    addressLines = addr
                )
            } else {
                GeoPoint()
            }
        } catch (_: Exception) {
            GeoPoint()
        }
    }

    /**
     * Streams continuous high-accuracy GPS updates as the technician moves across field locations,
     * refreshing Geocoder address lines whenever displacement exceeds 15 meters.
     */
    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(context: Context): Flow<GeoPoint> = callbackFlow {
        if (!hasLocationPermission(context)) {
            close()
            return@callbackFlow
        }

        val appContext = context.applicationContext
        val fused = LocationServices.getFusedLocationProviderClient(appContext)
        val scope = CoroutineScope(Dispatchers.IO)

        var lastGeocodeLat = 0.0
        var lastGeocodeLon = 0.0
        var cachedAddress: List<String> = emptyList()

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
            .setMinUpdateIntervalMillis(1500L)
            .setMinUpdateDistanceMeters(2f)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val alt = if (loc.hasAltitude()) loc.altitude else 0.0
                val spd = if (loc.hasSpeed()) (loc.speed * 3.6f) else 0.0f
                val brg = if (loc.hasBearing()) loc.bearing.toInt() else 0

                val movedEnoughForGeocode = cachedAddress.isEmpty() ||
                    distanceMeters(lastGeocodeLat, lastGeocodeLon, loc.latitude, loc.longitude) >= 15f

                // Emit immediately with latest GPS coordinates, altitude, speed
                trySend(
                    GeoPoint(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        altitudeMeters = alt,
                        speedKmh = spd,
                        bearingDegrees = brg,
                        addressLines = cachedAddress
                    )
                )

                if (movedEnoughForGeocode) {
                    lastGeocodeLat = loc.latitude
                    lastGeocodeLon = loc.longitude
                    scope.launch {
                        val addr = withTimeoutOrNull(2500L) {
                            reverseGeocodeLines(appContext, loc.latitude, loc.longitude)
                        }.orEmpty()
                        if (addr.isNotEmpty()) {
                            cachedAddress = addr
                            trySend(
                                GeoPoint(
                                    latitude = loc.latitude,
                                    longitude = loc.longitude,
                                    altitudeMeters = alt,
                                    speedKmh = spd,
                                    bearingDegrees = brg,
                                    addressLines = addr
                                )
                            )
                        }
                    }
                }
            }
        }

        // Seed with immediate fix first, then subscribe continuously
        scope.launch {
            val initial = getCurrentLocation(appContext)
            if (initial.latitude != 0.0 || initial.longitude != 0.0) {
                lastGeocodeLat = initial.latitude
                lastGeocodeLon = initial.longitude
                cachedAddress = initial.addressLines
                trySend(initial)
            }
        }

        try {
            fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: Exception) {
            close()
            return@callbackFlow
        }
        awaitClose {
            try {
                fused.removeLocationUpdates(callback)
            } catch (_: Exception) {
            }
            scope.cancel()
        }
    }

    @Suppress("DEPRECATION")
    suspend fun reverseGeocodeLines(
        context: Context,
        latitude: Double,
        longitude: Double
    ): List<String> = withContext(Dispatchers.IO) {
        if ((latitude == 0.0 && longitude == 0.0) || !Geocoder.isPresent()) {
            return@withContext emptyList()
        }
        try {
            val geocoder = Geocoder(context, Locale("id", "ID"))
            val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1) { list ->
                        if (cont.isActive) cont.resume(list.firstOrNull())
                    }
                }
            } else {
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
            if (address == null) return@withContext emptyList()

            buildList {
                val streetPart = buildString {
                    val num = address.subThoroughfare?.trim().orEmpty()
                    val road = address.thoroughfare?.trim().orEmpty()
                    if (num.isNotBlank() && road.isNotBlank()) {
                        append("$num $road")
                    } else if (road.isNotBlank()) {
                        append(road)
                    } else {
                        val firstLine = address.getAddressLine(0)?.split(",")?.firstOrNull()?.trim().orEmpty()
                        if (firstLine.isNotBlank()) append(firstLine)
                    }
                }
                if (streetPart.isNotBlank()) add(streetPart)

                address.subLocality?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
                address.locality?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
                address.subAdminArea?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
                address.adminArea?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
