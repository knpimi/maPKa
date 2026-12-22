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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pkwmmap.domain.model.GeoPoint

private val LOCATION_PERMISSIONS =
    arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

/**
 * Uses the platform [LocationManager] (GPS + network providers, no Google Play Services needed).
 * Fixes are WGS84 - the same datum as the OSM data - so they can be projected onto the map directly.
 */
internal class AndroidLocationProvider(
    private val context: Context
) : LocationProvider {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val _location = MutableStateFlow<GeoLocation?>(null)
    private val _status = MutableStateFlow(LocationStatus.PermissionRequired)

    override val location: StateFlow<GeoLocation?> = _location.asStateFlow()
    override val status: StateFlow<LocationStatus> = _status.asStateFlow()

    /** Set by [rememberLocationProvider]; launches the system permission dialog. */
    var permissionLauncher: () -> Unit = {}
    private var permissionAsked = false
    private var listening = false
    private var lastRaw: Location? = null

    private val listener =
        object : LocationListener {
            override fun onLocationChanged(location: Location) = onFix(location)

            override fun onProviderEnabled(provider: String) = updateStatus()

            override fun onProviderDisabled(provider: String) = updateStatus()

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(
                provider: String?,
                status: Int,
                extras: Bundle?
            ) = Unit
        }

    private fun hasPermission() =
        LOCATION_PERMISSIONS.any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    override fun requestPermission() {
        if (hasPermission()) {
            start()
        } else {
            permissionAsked = true
            permissionLauncher()
        }
    }

    fun onPermissionResult() {
        if (hasPermission()) start() else _status.value = LocationStatus.PermissionDenied
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasPermission()) {
            if (!permissionAsked) {
                permissionAsked = true
                _status.value = LocationStatus.PermissionRequired
                permissionLauncher()
            }
            return
        }
        if (listening) {
            updateStatus()
            return
        }
        listening = true
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            if (!manager.allProviders.contains(provider)) continue
            runCatching {
                manager.requestLocationUpdates(provider, 1000L, 0f, listener, Looper.getMainLooper())
                manager.getLastKnownLocation(provider)?.let(::onFix)
            }
        }
        updateStatus()
    }

    fun stop() {
        if (!listening) return
        listening = false
        manager.removeUpdates(listener)
    }

    private fun updateStatus() {
        if (!hasPermission()) return
        val anyEnabled =
            runCatching {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        _status.value =
            when {
                !anyEnabled -> LocationStatus.ServicesDisabled
                _location.value != null -> LocationStatus.Active
                else -> LocationStatus.Searching
            }
    }

    private fun onFix(fix: Location) {
        if (!isBetterFix(fix, lastRaw)) return
        lastRaw = fix
        _location.value =
            GeoLocation(
                point = GeoPoint(fix.latitude, fix.longitude),
                accuracyMeters = if (fix.hasAccuracy()) fix.accuracy else null,
                timestampMillis = fix.time,
            )
        updateStatus()
    }

    /** Classic "is this fix better than the current one" heuristic (prefers fresh and accurate fixes). */
    private fun isBetterFix(
        new: Location,
        current: Location?
    ): Boolean {
        if (current == null) return true
        val ageDeltaMs = (new.elapsedRealtimeNanos - current.elapsedRealtimeNanos) / 1_000_000
        if (ageDeltaMs > TWO_MINUTES_MS) return true
        if (ageDeltaMs < -TWO_MINUTES_MS) return false
        val accuracyDelta = (new.accuracy - current.accuracy).toInt()
        val sameProvider = new.provider == current.provider
        return when {
            ageDeltaMs > 0 && accuracyDelta <= 0 -> true
            ageDeltaMs > 0 && accuracyDelta <= 200 && (sameProvider || accuracyDelta <= 0) -> true
            ageDeltaMs > 0 && new.provider == LocationManager.GPS_PROVIDER -> true
            else -> false
        }
    }

    private companion object {
        const val TWO_MINUTES_MS = 2 * 60 * 1000L
    }
}

@Composable
actual fun rememberLocationProvider(): LocationProvider {
    val context = LocalContext.current.applicationContext
    val provider = remember { AndroidLocationProvider(context) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            provider.onPermissionResult()
        }
    provider.permissionLauncher = { launcher.launch(LOCATION_PERMISSIONS) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, provider) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> provider.start()
                    Lifecycle.Event.ON_STOP -> provider.stop()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            provider.stop()
        }
    }
    return provider
}
