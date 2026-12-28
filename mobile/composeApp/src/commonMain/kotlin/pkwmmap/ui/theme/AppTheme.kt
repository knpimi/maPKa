@file:Suppress("MatchingDeclarationName")

package pkwmmap.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import pkwmmap.generated.resources.Res
import pkwmmap.generated.resources.notosans_regular

/**
 * Dark Navy + Glassmorphic color tokens aligned with maPKa navigation layout.
 */
object AppColors {
    // Semantic status colors (kept compatible with existing sensor/map widgets)
    val Ok = Color(0xFF22C55E)
    val Warn = Color(0xFFF59E0B)
    val Error = Color(0xFFEF4444)
    val Idle = Color(0xFF94A3B8)

    // Core dark navy surfaces
    val CanvasBg = Color(0xFF0A111D)
    val TopBarBg = Color(0xFF0E1726)
    val SurfaceCard = Color(0xFF131F31)
    val SurfaceElevated = Color(0xFF1A2940)
    val SurfacePill = Color(0xFF1E2F48)
    val SheetBg = Color(0xFF101A2B)
    val FloorCanvasBg = Color(0xFF0D1524)

    // Borders & dividers
    val BorderSubtle = Color(0xFF263752)
    val BorderStrong = Color(0xFF3A5073)

    // Typography colors
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFFA8B8CE)
    val TextMuted = Color(0xFF7B8FA8)

    // Accent palette
    val CyanAccent = Color(0xFF38BDF8)
    val CyanTintBg = Color(0xFF0C2B40)
    val CyanBorder = Color(0xFF2288B8)
    val BluePrimary = Color(0xFF2563EB)
    val BlueSoftBg = Color(0xFF163259)
    val AmberRoute = Color(0xFFF59E0B)
    val GreenConnectedBg = Color(0xFF0F3325)
    val GreenConnectedBorder = Color(0xFF1F7A4D)
    val DangerBg = Color(0xFF2D161E)
    val DangerBorder = Color(0xFFB93848)
    val DangerText = Color(0xFFFCA5A5)
}

private val darkColors =
    darkColorScheme(
        primary = AppColors.CyanAccent,
        onPrimary = Color(0xFF051828),
        primaryContainer = AppColors.BlueSoftBg,
        onPrimaryContainer = AppColors.TextPrimary,
        secondary = AppColors.AmberRoute,
        onSecondary = Color(0xFF1F1300),
        background = AppColors.CanvasBg,
        onBackground = AppColors.TextPrimary,
        surface = AppColors.SurfaceCard,
        onSurface = AppColors.TextPrimary,
        surfaceVariant = AppColors.SurfaceElevated,
        onSurfaceVariant = AppColors.TextSecondary,
        outline = AppColors.BorderStrong,
        outlineVariant = AppColors.BorderSubtle,
        error = AppColors.Error,
        onError = Color.White,
    )

/** Bundled Noto Sans (OFL), so text looks the same whatever system font the device uses. */
@Composable
fun appFontFamily(): FontFamily = FontFamily(Font(Res.font.notosans_regular))

private fun typography(sans: FontFamily) =
    Typography(
        titleLarge = TextStyle(fontFamily = sans, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
        titleMedium = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        bodyMedium = TextStyle(fontFamily = sans, fontSize = 13.sp, lineHeight = 19.sp),
        bodySmall = TextStyle(fontFamily = sans, fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontFamily = sans, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontFamily = sans, fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontFamily = sans, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
    )

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val font = appFontFamily()
    MaterialTheme(
        colorScheme = darkColors,
        typography = remember(font) { typography(font) },
        content = content,
    )
}
