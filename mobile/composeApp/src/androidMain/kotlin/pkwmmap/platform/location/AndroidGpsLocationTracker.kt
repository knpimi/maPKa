package pkwmmap.platform.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import pkwmmap.domain.model.GeoPoint

/**
 * Android [LocationManager]-backed tracker emitting outdoor GPS/network coordinates.
 */
class AndroidGpsLocationTracker(
    private val context: Context
) : LocationTracker {
    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    override fun hasLocationPermission(): Boolean {
        val fine =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        val coarse =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    override fun observeLocations(): Flow<GeoPoint> =
        callbackFlow {
            val manager = locationManager
            if (manager == null || !hasLocationPermission()) {
                close()
                return@callbackFlow
            }

            val listener =
                object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        trySend(GeoPoint(lat = location.latitude, lon = location.longitude))
                    }

                    @Deprecated("Deprecated in Android API 29")
                    override fun onStatusChanged(
                        provider: String?,
                        status: Int,
                        extras: Bundle?
                    ) = Unit
                }

            emitBestLastKnownLocation(manager)

            val providers =
                listOf(
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER
                ).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

            for (provider in providers) {
                manager.requestLocationUpdates(
                    provider,
                    1000L,
                    1f,
                    listener,
                    Looper.getMainLooper()
                )
            }

            awaitClose {
                manager.removeUpdates(listener)
            }
        }

    @SuppressLint("MissingPermission")
    private fun kotlinx.coroutines.channels.ProducerScope<GeoPoint>.emitBestLastKnownLocation(manager: LocationManager) {
        val lastKnown =
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            ).mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }.maxByOrNull { it.time }

        if (lastKnown != null) {
            trySend(GeoPoint(lat = lastKnown.latitude, lon = lastKnown.longitude))
        }
    }
}
