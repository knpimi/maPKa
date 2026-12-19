package pkwmmap.domain.map

import pkwmmap.domain.model.GeoBounds
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.navigation.CampusArrivalPoint

enum class FeatureKind {
    LandOther,
    Grass,
    Wood,
    Sand,
    Parking,
    Water,
    Building,
    Railway,
    RoadMajor,
    RoadMinor,
    Service,
    Path,
    Barrier,
}

/** A drawable OSM feature with geometry already projected to Web Mercator (x, y interleaved). */
class MapFeature(
    val id: Long,
    val kind: FeatureKind,
    val isArea: Boolean,
    val coords: DoubleArray,
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double,
    val name: String?,
)

class MapScene(
    val bounds: GeoBounds,
    val features: List<MapFeature>,
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double,
    val arrivalPoint: GeoPoint = CampusArrivalPoint.FALLBACK_SOUTH_OF_BUILDING_A,
) {
    val width: Double get() = maxX - minX
    val height: Double get() = maxY - minY
}

object MapSceneBuilder {
    fun build(data: OsmData): MapScene {
        val features = ArrayList<MapFeature>(data.ways.size)
        for (way in data.ways) {
            val (kind, area) = classify(way) ?: continue
            val coords = DoubleArray(way.points.size * 2)
            var minX = Double.MAX_VALUE
            var minY = Double.MAX_VALUE
            var maxX = -Double.MAX_VALUE
            var maxY = -Double.MAX_VALUE
            way.points.forEachIndexed { idx, p ->
                val x = WebMercator.x(p.lon)
                val y = WebMercator.y(p.lat)
                coords[idx * 2] = x
                coords[idx * 2 + 1] = y
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
            }
            features += MapFeature(way.id, kind, area, coords, minX, minY, maxX, maxY, way.tags["name"])
        }
        // Painter's order: areas first, then lines; enum order encodes the layering.
        features.sortBy { it.kind.ordinal }

        val b = data.bounds
        return MapScene(
            bounds = b,
            features = features,
            minX = WebMercator.x(b.minLon),
            minY = WebMercator.y(b.minLat),
            maxX = WebMercator.x(b.maxLon),
            maxY = WebMercator.y(b.maxLat),
            arrivalPoint = CampusArrivalPoint.southOfBuildingA(data),
        )
    }

    private val MAJOR_HIGHWAYS =
        setOf(
            "motorway",
            "trunk",
            "primary",
            "secondary",
            "tertiary",
            "motorway_link",
            "trunk_link",
            "primary_link",
            "secondary_link",
            "tertiary_link"
        )
    private val MINOR_HIGHWAYS = setOf("residential", "unclassified", "living_street", "pedestrian")
    private val PATH_HIGHWAYS = setOf("footway", "path", "steps", "cycleway", "track", "bridleway", "corridor")
    private val WATER_LANDUSES = setOf("reservoir", "basin")
    private val GRASS_LANDUSES = setOf("grass", "meadow", "village_green", "recreation_ground", "cemetery")
    private val GRASS_NATURALS = setOf("grassland", "scrub")
    private val GRASS_LEISURES = setOf("park", "garden", "pitch", "playground", "common")
    private val SAND_NATURALS = setOf("sand", "bare_rock")
    private val LAND_AMENITIES = setOf("school", "university", "college")
    private val BARRIER_TYPES = setOf("wall", "fence", "retaining_wall")

    private fun classify(way: OsmWay): Pair<FeatureKind, Boolean>? {
        val t = way.tags
        val closed = way.isClosed
        val highway = t["highway"]
        val barrier = t["barrier"]

        return when {
            t.containsKey("building") || t["building:part"] != null ->
                if (closed) FeatureKind.Building to true else null
            highway != null -> classifyHighway(highway, closed, t["area"] == "yes")
            t.containsKey("railway") && t["railway"] != "platform" -> FeatureKind.Railway to false
            closed -> classifyClosedArea(t)
            barrier in BARRIER_TYPES -> FeatureKind.Barrier to false
            else -> null
        }
    }

    private fun classifyHighway(
        highway: String,
        closed: Boolean,
        areaTag: Boolean
    ): Pair<FeatureKind, Boolean>? {
        if (closed && areaTag) return FeatureKind.LandOther to true
        val kind =
            when (highway) {
                in MAJOR_HIGHWAYS -> FeatureKind.RoadMajor
                in MINOR_HIGHWAYS -> FeatureKind.RoadMinor
                "service" -> FeatureKind.Service
                in PATH_HIGHWAYS -> FeatureKind.Path
                else -> return null
            }
        return kind to false
    }

    private fun classifyClosedArea(t: Map<String, String>): Pair<FeatureKind, Boolean>? {
        val landuse = t["landuse"]
        val natural = t["natural"]
        val leisure = t["leisure"]
        val amenity = t["amenity"]
        return when {
            natural == "water" || landuse in WATER_LANDUSES -> FeatureKind.Water to true
            natural == "wood" || landuse == "forest" -> FeatureKind.Wood to true
            landuse in GRASS_LANDUSES || natural in GRASS_NATURALS || leisure in GRASS_LEISURES ->
                FeatureKind.Grass to true
            natural in SAND_NATURALS -> FeatureKind.Sand to true
            amenity == "parking" -> FeatureKind.Parking to true
            landuse != null || natural != null || leisure != null || amenity in LAND_AMENITIES ->
                FeatureKind.LandOther to true
            else -> null
        }
    }
}
