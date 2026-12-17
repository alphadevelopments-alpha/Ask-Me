package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

private const val TAG = "LiveContextProvider"
private const val LOCATION_CACHE_TTL_MS = 5 * 60 * 1000L

data class LiveContextSnapshot(
    val utcDateTime: String,
    val localDateTime: String,
    val timeZoneId: String,
    val hasLocationPermission: Boolean,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationLabel: String? = null
)

private data class CachedLocation(
    val latitude: Double,
    val longitude: Double,
    val label: String?,
    val timestampMs: Long
)

object LiveContextProvider {

    @Volatile
    private var cachedLocation: CachedLocation? = null

    fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Ultra-fast snapshot for message sending (<15ms). Uses cached location or instant last-known
     * location so sending a message never stalls behind a multi-second GPS/Fused timeout.
     */
    suspend fun captureFast(context: Context): LiveContextSnapshot {
        val now = Date()
        val utcString = formatUtc(now)
        val localString = formatLocal(now)
        val timeZoneId = TimeZone.getDefault().id

        if (!hasLocationPermission(context)) {
            cachedLocation = null
            return LiveContextSnapshot(
                utcDateTime = utcString,
                localDateTime = localString,
                timeZoneId = timeZoneId,
                hasLocationPermission = false
            )
        }

        val currentMs = System.currentTimeMillis()
        val cached = cachedLocation
        if (cached != null && (currentMs - cached.timestampMs) <= LOCATION_CACHE_TTL_MS) {
            return LiveContextSnapshot(
                utcDateTime = utcString,
                localDateTime = localString,
                timeZoneId = timeZoneId,
                hasLocationPermission = true,
                latitude = cached.latitude,
                longitude = cached.longitude,
                locationLabel = cached.label
            )
        }

        val quickLoc = fetchQuickLastKnownLocation(context)
        if (quickLoc != null) {
            val label = reverseGeocode(context, quickLoc.latitude, quickLoc.longitude, timeoutMs = 450L)
            cachedLocation = CachedLocation(quickLoc.latitude, quickLoc.longitude, label, currentMs)
            return LiveContextSnapshot(
                utcDateTime = utcString,
                localDateTime = localString,
                timeZoneId = timeZoneId,
                hasLocationPermission = true,
                latitude = quickLoc.latitude,
                longitude = quickLoc.longitude,
                locationLabel = label
            )
        }

        return LiveContextSnapshot(
            utcDateTime = utcString,
            localDateTime = localString,
            timeZoneId = timeZoneId,
            hasLocationPermission = true,
            latitude = cached?.latitude,
            longitude = cached?.longitude,
            locationLabel = cached?.label
        )
    }

    suspend fun capture(context: Context): LiveContextSnapshot {
        val now = Date()
        val utcString = formatUtc(now)
        val localString = formatLocal(now)
        val timeZoneId = TimeZone.getDefault().id

        if (!hasLocationPermission(context)) {
            cachedLocation = null
            return LiveContextSnapshot(
                utcDateTime = utcString,
                localDateTime = localString,
                timeZoneId = timeZoneId,
                hasLocationPermission = false
            )
        }

        val location = fetchCoarseLocation(context)
        val label = if (location != null) {
            reverseGeocode(context, location.latitude, location.longitude, timeoutMs = 2000L)
        } else {
            null
        }
        if (location != null) {
            cachedLocation = CachedLocation(
                latitude = location.latitude,
                longitude = location.longitude,
                label = label,
                timestampMs = System.currentTimeMillis()
            )
        }

        return LiveContextSnapshot(
            utcDateTime = utcString,
            localDateTime = localString,
            timeZoneId = timeZoneId,
            hasLocationPermission = true,
            latitude = location?.latitude,
            longitude = location?.longitude,
            locationLabel = label
        )
    }

    private fun formatUtc(now: Date): String =
        SimpleDateFormat("EEEE, yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(now)

    private fun formatLocal(now: Date): String =
        SimpleDateFormat("EEEE, yyyy-MM-dd HH:mm:ss z", Locale.getDefault()).apply {
            timeZone = TimeZone.getDefault()
        }.format(now)

    @SuppressLint("MissingPermission")
    private suspend fun fetchQuickLastKnownLocation(context: Context): Location? {
        val systemLast = withContext(Dispatchers.IO) {
            try {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            } catch (_: Exception) {
                null
            }
        }
        if (systemLast != null) return systemLast

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        return withTimeoutOrNull(250L) {
            try {
                fusedClient.lastLocation.awaitNullable()
            } catch (_: Exception) {
                null
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchCoarseLocation(context: Context): Location? {
        val fusedClient = LocationServices.getFusedLocationProviderClient(context)

        // 1. Try fresh current location with a short timeout
        val current = withTimeoutOrNull(2500L) {
            val cts = CancellationTokenSource()
            try {
                fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                    .awaitNullable()
            } catch (e: Exception) {
                Log.w(TAG, "Fused getCurrentLocation failed", e)
                null
            } finally {
                cts.cancel()
            }
        }
        if (current != null) return current

        // 2. Fallback to Fused lastLocation
        val lastFused = withTimeoutOrNull(1000L) {
            try {
                fusedClient.lastLocation.awaitNullable()
            } catch (e: Exception) {
                Log.w(TAG, "Fused lastLocation failed", e)
                null
            }
        }
        if (lastFused != null) return lastFused

        // 3. Fallback to system LocationManager (helpful on emulators without Play Services cache)
        return withContext(Dispatchers.IO) {
            try {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            } catch (e: Exception) {
                Log.w(TAG, "LocationManager fallback failed", e)
                null
            }
        }
    }

    private suspend fun reverseGeocode(
        context: Context,
        latitude: Double,
        longitude: Double,
        timeoutMs: Long
    ): String? = withTimeoutOrNull(timeoutMs) {
        if (!Geocoder.isPresent()) return@withTimeoutOrNull null
        val geocoder = Geocoder(context, Locale.getDefault())
        try {
            val addresses: List<Address>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)
                }
            }
            val addr = addresses?.firstOrNull() ?: return@withTimeoutOrNull null
            listOfNotNull(
                addr.locality ?: addr.subAdminArea,
                addr.adminArea,
                addr.countryName
            ).distinct().joinToString(", ").ifBlank { null }
        } catch (e: Exception) {
            Log.w(TAG, "Reverse geocoding failed", e)
            null
        }
    }

    private suspend fun <T> Task<T>.awaitNullable(): T? =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
            addOnCanceledListener {
                if (cont.isActive) cont.resume(null)
            }
        }
}
