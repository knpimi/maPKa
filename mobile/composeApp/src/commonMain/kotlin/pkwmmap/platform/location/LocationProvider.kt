package pkwmmap.platform.location

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import pkwmmap.domain.model.GeoPoint

data class GeoLocation(
    val point: GeoPoint,
    /** Horizontal accuracy radius in ground meters, if the platform reports it. */
    val accuracyMeters: Float?,
    val timestampMillis: Long,
)

enum class LocationStatus {
    /** Permission not requested/granted yet. */
    PermissionRequired,
    PermissionDenied,

    /** Location is switched off in system settings. */
    ServicesDisabled,

    /** Listening, no fix yet. */
    Searching,
    Active,
}

/** Platform GPS/network location source (WGS84). Implemented in androidMain / iosMain. */
interface LocationProvider {
    val location: StateFlow<GeoLocation?>
    val status: StateFlow<LocationStatus>

    /** Asks the user for location permission (no-op when already granted). */
    fun requestPermission()
}

/** Creates a lifecycle-aware provider: it listens only while the screen is visible. */
@Composable
expect fun rememberLocationProvider(): LocationProvider
