package dev.appgym.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.appgym.R
import dev.appgym.data.repo.ThemeMode
import dev.appgym.domain.Effort

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

/** Para cifras y títulos grandes: estrecha, como un marcador. */
val BarlowCondensed = FontFamily(
    Font(R.font.barlowcondensed_medium, FontWeight.Medium),
    Font(R.font.barlowcondensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlowcondensed_bold, FontWeight.Bold),
)

private val Light = lightColorScheme(
    primary = Color(0xFF2F4BE0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDFE4FF),
    onPrimaryContainer = Color(0xFF0B1C77),
    secondary = Color(0xFF515A78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1E5F2),
    onSecondaryContainer = Color(0xFF1C2338),
    tertiary = Color(0xFF00796B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC6F1E8),
    onTertiaryContainer = Color(0xFF00332C),
    error = Color(0xFFC0303B),
    onError = Color.White,
    errorContainer = Color(0xFFFFDADB),
    onErrorContainer = Color(0xFF5C0A12),
    background = Color(0xFFF3F4F8),
    onBackground = Color(0xFF14172A),
    surface = Color(0xFFF3F4F8),
    onSurface = Color(0xFF14172A),
    surfaceVariant = Color(0xFFE4E7F0),
    onSurfaceVariant = Color(0xFF575E75),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFFBFBFE),
    surfaceContainerHigh = Color(0xFFEBEDF4),
    surfaceContainerHighest = Color(0xFFE2E5EE),
    outline = Color(0xFF878EA5),
    outlineVariant = Color(0xFFD5D9E5),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9AAAFF),
    onPrimary = Color(0xFF0C1A66),
    primaryContainer = Color(0xFF2B3FB5),
    onPrimaryContainer = Color(0xFFE2E7FF),
    secondary = Color(0xFFBAC2DD),
    onSecondary = Color(0xFF242B41),
    secondaryContainer = Color(0xFF2B334C),
    onSecondaryContainer = Color(0xFFDCE2F6),
    tertiary = Color(0xFF6FD8C6),
    onTertiary = Color(0xFF00382F),
    tertiaryContainer = Color(0xFF0B4F45),
    onTertiaryContainer = Color(0xFFC6F1E8),
    error = Color(0xFFFFB3B6),
    onError = Color(0xFF680915),
    errorContainer = Color(0xFF7E1D28),
    onErrorContainer = Color(0xFFFFDADB),
    background = Color(0xFF0E1120),
    onBackground = Color(0xFFE6E8F3),
    surface = Color(0xFF0E1120),
    onSurface = Color(0xFFE6E8F3),
    surfaceVariant = Color(0xFF2A3047),
    onSurfaceVariant = Color(0xFFA7AEC7),
    surfaceContainerLowest = Color(0xFF0A0C18),
    surfaceContainerLow = Color(0xFF171B2D),
    surfaceContainer = Color(0xFF191E31),
    surfaceContainerHigh = Color(0xFF222840),
    surfaceContainerHighest = Color(0xFF2B324C),
    outline = Color(0xFF747C97),
    outlineVariant = Color(0xFF2E3550),
)

/** Colores con significado que no existen en Material. */
@Immutable
data class GymColors(
    val warmup: Color,
    val low: Color,
    val medium: Color,
    val high: Color,
    val max: Color,
    val record: Color,
    /** Carga por músculo, de menos a más. */
    val load: List<Color>,
) {
    fun effort(e: Effort): Color = when (e) {
        Effort.WARMUP -> warmup
        Effort.LOW -> low
        Effort.MEDIUM -> medium
        Effort.HIGH -> high
        Effort.MAX -> max
    }
}

private val LightGym = GymColors(
    warmup = Color(0xFF7C86A3), low = Color(0xFF1F9D7A), medium = Color(0xFFB98900),
    high = Color(0xFFDB6A1E), max = Color(0xFFCB2F3F), record = Color(0xFFB07A00),
    load = listOf(Color(0xFFE89D3C), Color(0xFFDA7226), Color(0xFFB8441A), Color(0xFF7A2410)),
)
private val DarkGym = GymColors(
    warmup = Color(0xFF8E98B8), low = Color(0xFF4FC9A4), medium = Color(0xFFF0C04A),
    high = Color(0xFFFF9A5A), max = Color(0xFFFF6F7D), record = Color(0xFFFFCF5C),
    load = listOf(Color(0xFFAC4B22), Color(0xFFDE6C26), Color(0xFFF89B3C), Color(0xFFFFD28A)),
)

private val LocalGymColors = staticCompositionLocalOf { LightGym }

val MaterialTheme.gym: GymColors
    @Composable get() = LocalGymColors.current

private fun text(size: Int, line: Int, weight: FontWeight, family: FontFamily = Barlow, spacing: Double = 0.0) =
    TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

private val Type = Typography(
    displayLarge = text(64, 64, FontWeight.SemiBold, BarlowCondensed),
    displayMedium = text(48, 50, FontWeight.SemiBold, BarlowCondensed),
    displaySmall = text(36, 40, FontWeight.SemiBold, BarlowCondensed),
    headlineLarge = text(32, 36, FontWeight.Bold, BarlowCondensed),
    headlineMedium = text(28, 32, FontWeight.Bold, BarlowCondensed),
    headlineSmall = text(24, 28, FontWeight.SemiBold, BarlowCondensed),
    titleLarge = text(20, 26, FontWeight.SemiBold),
    titleMedium = text(17, 22, FontWeight.SemiBold),
    titleSmall = text(15, 20, FontWeight.SemiBold),
    bodyLarge = text(17, 24, FontWeight.Normal),
    bodyMedium = text(15, 21, FontWeight.Normal),
    bodySmall = text(13, 18, FontWeight.Normal),
    labelLarge = text(15, 20, FontWeight.SemiBold),
    labelMedium = text(13, 17, FontWeight.Medium),
    labelSmall = text(12, 16, FontWeight.Medium),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AppTheme(mode: ThemeMode = ThemeMode.SYSTEM, dynamic: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> Dark
        else -> Light
    }
    CompositionLocalProvider(LocalGymColors provides if (dark) DarkGym else LightGym) {
        MaterialTheme(colorScheme = colors, typography = Type, shapes = AppShapes, content = content)
    }
}
