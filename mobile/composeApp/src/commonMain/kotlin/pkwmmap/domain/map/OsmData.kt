package pkwmmap.domain.map

import pkwmmap.domain.model.GeoBounds
import pkwmmap.domain.model.GeoPoint

class OsmWay(
    val id: Long,
    val points: List<GeoPoint>,
    val tags: Map<String, String>,
) {
    val isClosed: Boolean get() = points.size >= 4 && points.first() == points.last()
}

class OsmData(
    val bounds: GeoBounds,
    val ways: List<OsmWay>,
)
