package pkwmmap.platform.location

import kotlinx.coroutines.flow.Flow
import pkwmmap.domain.model.GeoPoint

/**
 * Platform-specific outdoor GPS / network location stream.
 */
interface LocationTracker {
    fun hasLocationPermission(): Boolean

    fun observeLocations(): Flow<GeoPoint>
}
