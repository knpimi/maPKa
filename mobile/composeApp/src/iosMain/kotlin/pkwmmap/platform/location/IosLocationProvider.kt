@file:OptIn(ExperimentalForeignApi::class)

package pkwmmap.platform.location

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pkwmmap.domain.model.GeoPoint
import platform.CoreLocation.CLAuthorizationStatus
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSError
import platform.Foundation.timeIntervalSince1970
import platform.darwin.NSObject

/**
 * CoreLocation-backed provider (WGS84). Requires `NSLocationWhenInUseUsageDescription`
 * in the iosApp Info.plist.
 */
internal class IosLocationProvider :
    NSObject(),
    LocationProvider,
    CLLocationManagerDelegateProtocol {
    private val manager = CLLocationManager()
    private val _location = MutableStateFlow<GeoLocation?>(null)
    private val _status = MutableStateFlow(LocationStatus.PermissionRequired)

    override val location: StateFlow<GeoLocation?> = _location.asStateFlow()
    override val status: StateFlow<LocationStatus> = _status.asStateFlow()

    init {
        manager.delegate = this
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.distanceFilter = 1.0
    }

    override fun requestPermission() {
        if (manager.authorizationStatus == kCLAuthorizationStatusNotDetermined) {
            manager.requestWhenInUseAuthorization()
        } else {
            applyAuthorization(manager.authorizationStatus)
        }
    }

    fun start() = applyAuthorization(manager.authorizationStatus)

    fun stop() = manager.stopUpdatingLocation()

    private fun applyAuthorization(auth: CLAuthorizationStatus) {
        when (auth) {
            kCLAuthorizationStatusAuthorizedWhenInUse, kCLAuthorizationStatusAuthorizedAlways -> {
                manager.startUpdatingLocation()
                if (_location.value == null) _status.value = LocationStatus.Searching
            }
            kCLAuthorizationStatusDenied, kCLAuthorizationStatusRestricted ->
                _status.value = LocationStatus.PermissionDenied
            else -> {
                _status.value = LocationStatus.PermissionRequired
                manager.requestWhenInUseAuthorization()
            }
        }
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        applyAuthorization(manager.authorizationStatus)
    }

    override fun locationManager(
        manager: CLLocationManager,
        didUpdateLocations: List<*>
    ) {
        val fix = didUpdateLocations.lastOrNull() as? CLLocation ?: return
        if (fix.horizontalAccuracy < 0) return // invalid fix
        val (lat, lon) = fix.coordinate.useContents { latitude to longitude }
        _location.value =
            GeoLocation(
                point = GeoPoint(lat, lon),
                accuracyMeters = fix.horizontalAccuracy.toFloat(),
                timestampMillis = (fix.timestamp.timeIntervalSince1970 * 1000).toLong(),
            )
        _status.value = LocationStatus.Active
    }

    override fun locationManager(
        manager: CLLocationManager,
        didFailWithError: NSError
    ) {
        if (_location.value == null) _status.value = LocationStatus.Searching
    }
}

@Composable
actual fun rememberLocationProvider(): LocationProvider {
    val provider = remember { IosLocationProvider() }
    DisposableEffect(provider) {
        provider.start()
        onDispose { provider.stop() }
    }
    return provider
}
