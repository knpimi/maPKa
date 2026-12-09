package pkwmmap.domain.map

import pkwmmap.domain.model.GeoBounds
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.navigation.CampusArrivalPoint

enum class FeatureKind {
    LandOther, Grass, Wood, Sand, Parking, Water,
    Building,
    Railway,
    RoadMajor, RoadMinor, Service, Path,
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

    private fun classify(way: OsmWay): Pair<FeatureKind, Boolean>? {
        val t = way.tags
        val closed = way.isClosed
        val areaTag = t["area"] == "yes"

        if (t.containsKey("building") || t["building:part"] != null) {
            return if (closed) FeatureKind.Building to true else null
        }

        val highway = t["highway"]
        if (highway != null) {
            if (closed && areaTag) return FeatureKind.LandOther to true
            val kind = when (highway) {
                "motorway", "trunk", "primary", "secondary", "tertiary",
                "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link",
                -> FeatureKind.RoadMajor
                "residential", "unclassified", "living_street", "pedestrian" -> FeatureKind.RoadMinor
                "service" -> FeatureKind.Service
                "footway", "path", "steps", "cycleway", "track", "bridleway", "corridor" -> FeatureKind.Path
                else -> return null
            }
            return kind to false
        }

        if (t.containsKey("railway") && t["railway"] != "platform") return FeatureKind.Railway to false

        if (closed) {
            val landuse = t["landuse"]
            val natural = t["natural"]
            val leisure = t["leisure"]
            val amenity = t["amenity"]
            return when {
                natural == "water" || landuse == "reservoir" || landuse == "basin" -> FeatureKind.Water to true
                natural == "wood" || landuse == "forest" -> FeatureKind.Wood to true
                landuse == "grass" || landuse == "meadow" || landuse == "village_green" ||
                    landuse == "recreation_ground" || landuse == "cemetery" ||
                    natural == "grassland" || natural == "scrub" ||
                    leisure == "park" || leisure == "garden" || leisure == "pitch" ||
                    leisure == "playground" || leisure == "common" -> FeatureKind.Grass to true
                natural == "sand" || natural == "bare_rock" -> FeatureKind.Sand to true
                amenity == "parking" -> FeatureKind.Parking to true
                landuse != null || natural != null || leisure != null ||
                    amenity == "school" || amenity == "university" || amenity == "college" -> FeatureKind.LandOther to true
                else -> null
            }
        }

        val barrier = t["barrier"]
        if (barrier == "wall" || barrier == "fence" || barrier == "retaining_wall") return FeatureKind.Barrier to false

        return null
    }
}
