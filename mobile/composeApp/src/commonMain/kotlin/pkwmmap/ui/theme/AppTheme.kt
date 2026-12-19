package pkwmmap.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import org.jetbrains.compose.resources.Font
import pkwmmap.generated.resources.Res
import pkwmmap.generated.resources.notosans_regular
import androidx.compose.ui.unit.sp

object AppColors {
    val Ok = Color(0xFF1E8E3E)
    val Warn = Color(0xFFF29900)
    val Error = Color(0xFFD93025)
    val Idle = Color(0xFF9AA0A6)
}

private val colors = lightColorScheme(
    primary = Color(0xFF1A73E8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF062E6F),
    surface = Color.White,
    onSurface = Color(0xFF202124),
    onSurfaceVariant = Color(0xFF5F6368),
    outlineVariant = Color(0xFFDADCE0),
)

/** Bundled Noto Sans (OFL), so text looks the same whatever system font the device uses. */
@Composable
fun appFontFamily(): FontFamily = FontFamily(Font(Res.font.notosans_regular))

private fun typography(sans: FontFamily) = Typography(
    titleMedium = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = sans, fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontFamily = sans, fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val font = appFontFamily()
    MaterialTheme(colorScheme = colors, typography = remember(font) { typography(font) }, content = content)
}
