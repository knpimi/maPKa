package pkwmmap.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads `map.osm` packaged in Android assets (`frontend/maps/map.osm`).
 */
class AndroidAssetOsmMapSource(
    private val context: Context,
    private val assetFileName: String = "map.osm"
) : OsmMapSource {
    override suspend fun loadOsmXml(): String =
        withContext(Dispatchers.IO) {
            context.assets.open(assetFileName).bufferedReader(Charsets.UTF_8).use { reader ->
                reader.readText()
            }
        }
}
