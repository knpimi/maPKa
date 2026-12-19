package pkwmmap.data.repository

import org.jetbrains.compose.resources.ExperimentalResourceApi
import pkwmmap.generated.resources.Res

class ComposeResourceOsmMapSource : OsmMapSource {
    @OptIn(ExperimentalResourceApi::class)
    override suspend fun loadOsmXml(): String =
        Res.readBytes("files/map.osm").decodeToString()
}
