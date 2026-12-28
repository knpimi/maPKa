package pkwmmap.ui.map

import androidx.compose.ui.graphics.Color
import pkwmmap.domain.map.FeatureKind

/** OSM-"Carto"-like palette. Line widths are real-world ground meters with a minimum on-screen width. */
object MapStyle {
    val background = Color(0xFFF2EFE9)

    /** Area outside the OSM extract. */
    val surround = Color(0xFFD5D9DE)
    val frame = Color(0xFF7D858F)

    fun fill(kind: FeatureKind): Color? =
        when (kind) {
            FeatureKind.LandOther -> Color(0xFFE8E4DC)
            FeatureKind.Grass -> Color(0xFFCDEBB0)
            FeatureKind.Wood -> Color(0xFFAED1A0)
            FeatureKind.Sand -> Color(0xFFF5E9C6)
            FeatureKind.Parking -> Color(0xFFEEEEEE)
            FeatureKind.Water -> Color(0xFFAAD3DF)
            FeatureKind.Building -> Color(0xFFD9D0C9)
            else -> null
        }

    val buildingOutline = Color(0xFFB8A99E)
    val parkingOutline = Color(0xFFCCCCCC)

    class Line(
        val meters: Float,
        val minDp: Float,
        val color: Color,
        val casing: Color? = null,
        val dashed: Boolean = false
    )

    fun line(kind: FeatureKind): Line? =
        when (kind) {
            FeatureKind.RoadMajor -> Line(9f, 3f, Color(0xFFFCD6A4), Color(0xFFD08C3C))
            FeatureKind.RoadMinor -> Line(6f, 2.5f, Color.White, Color(0xFFBBBBBB))
            FeatureKind.Service -> Line(3.5f, 1.5f, Color.White, Color(0xFFBBBBBB))
            FeatureKind.Path -> Line(1.2f, 1.2f, Color(0xFFF08080), dashed = true)
            FeatureKind.Railway -> Line(2f, 1.5f, Color(0xFF808080))
            FeatureKind.Barrier -> Line(0.5f, 0.8f, Color(0xFF8C8C8C))
            else -> null
        }

    val selected = Color(0xFF1A73E8)
    val selectedFill = Color(0x331A73E8)

    val userDot = Color(0xFF1A73E8)
    val userAccuracy = Color(0x331A73E8)
}
