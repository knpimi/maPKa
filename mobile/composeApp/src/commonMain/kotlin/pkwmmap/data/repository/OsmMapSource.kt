package pkwmmap.data.repository

/**
 * Platform-independent provider for raw OpenStreetMap XML content (e.g. `frontend/maps/map.osm`).
 */
interface OsmMapSource {
    suspend fun loadOsmXml(): String
}
