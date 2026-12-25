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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.appgym.R
import dev.appgym.data.repo.AppAccent
import dev.appgym.data.repo.ThemeMode
import dev.appgym.domain.Effort

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

/** Para cifras y titulares grandes: condensada y contundente. */
val BarlowCondensed = FontFamily(
    Font(R.font.barlowcondensed_medium, FontWeight.Medium),
    Font(R.font.barlowcondensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlowcondensed_bold, FontWeight.Bold),
)

private data class ObiPalette(
    val obi: Color,
    val darkSoft: Color,
    val lightLink: Color,
    val lightSoft: Color,
)

/** Misma paleta de 8 colores obi de mangastuff (contraste ≥ 4,5 con negro encima y sobre negro). */
private fun obiPalette(accent: AppAccent): ObiPalette = when (accent) {
    AppAccent.YELLOW, AppAccent.DYNAMIC -> ObiPalette(Color(0xFFFFD21F), Color(0xFF2E2812), Color(0xFF8A6B00), Color(0xFFF4ECCB))
    AppAccent.ORANGE -> ObiPalette(Color(0xFFFF9226), Color(0xFF2F2012), Color(0xFFA84E00), Color(0xFFF7E3D1))
    AppAccent.RED -> ObiPalette(Color(0xFFFF5747), Color(0xFF301716), Color(0xFFB52216), Color(0xFFF8D8D5))
    AppAccent.PINK -> ObiPalette(Color(0xFFFF7AB8), Color(0xFF2F1924), Color(0xFFA62364), Color(0xFFF8DCE9))
    AppAccent.PURPLE -> ObiPalette(Color(0xFFB794FF), Color(0xFF241D33), Color(0xFF5E34B8), Color(0xFFE7DFFC))
    AppAccent.BLUE -> ObiPalette(Color(0xFF5AB4FF), Color(0xFF152534), Color(0xFF0E64AD), Color(0xFFD6EBFC))
    AppAccent.TEAL -> ObiPalette(Color(0xFF2FE0C8), Color(0xFF122B28), Color(0xFF0A7566), Color(0xFFD1F3EE))
    AppAccent.GREEN -> ObiPalette(Color(0xFF93E24B), Color(0xFF1E2C14), Color(0xFF417812), Color(0xFFE2F3D1))
}

/** Color de muestra para el selector de Ajustes. */
fun AppAccent.swatchColor(): Color = obiPalette(this).obi

private fun darkScheme(p: ObiPalette) = darkColorScheme(
    primary = p.obi,
    onPrimary = Color(0xFF0B0B0B),
    primaryContainer = p.darkSoft,
    onPrimaryContainer = Color(0xFFFAFAFA),
    secondary = Color(0xFFD4D4D4),
    onSecondary = Color(0xFF0B0B0B),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xFFFAFAFA),
    tertiary = Color(0xFF6FDCA4),
    onTertiary = Color(0xFF0B0B0B),
    tertiaryContainer = Color(0xFF153023),
    onTertiaryContainer = Color(0xFFD0F7E2),
    error = Color(0xFFFF8F8A),
    onError = Color(0xFF2B0706),
    errorContainer = Color(0xFF3D1514),
    onErrorContainer = Color(0xFFFFDAD8),
    background = Color(0xFF0B0B0B),
    onBackground = Color(0xFFFAFAFA),
    surface = Color(0xFF0B0B0B),
    onSurface = Color(0xFFFAFAFA),
    surfaceVariant = Color(0xFF232323),
    onSurfaceVariant = Color(0xFFADADAD),
    surfaceContainerLowest = Color(0xFF050505),
    surfaceContainerLow = Color(0xFF171717),
    surfaceContainer = Color(0xFF171717),
    surfaceContainerHigh = Color(0xFF232323),
    surfaceContainerHighest = Color(0xFF2E2E2E),
    outline = Color(0xFF5C5C5C),
    outlineVariant = Color(0xFF303030),
)

private fun lightScheme(p: ObiPalette) = lightColorScheme(
    primary = p.lightLink,
    onPrimary = Color.White,
    primaryContainer = p.lightSoft,
    onPrimaryContainer = Color(0xFF0B0B0B),
    secondary = Color(0xFF444444),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E2E2),
    onSecondaryContainer = Color(0xFF0B0B0B),
    tertiary = Color(0xFF14805F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1F2E6),
    onTertiaryContainer = Color(0xFF073325),
    error = Color(0xFFCB2F3F),
    onError = Color.White,
    errorContainer = Color(0xFFFFDADB),
    onErrorContainer = Color(0xFF5C0A12),
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF0B0B0B),
    surface = Color(0xFFFAFAFA),
    onSurface = Color(0xFF0B0B0B),
    surfaceVariant = Color(0xFFE2E2E2),
    onSurfaceVariant = Color(0xFF525252),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEFEFEF),
    surfaceContainer = Color(0xFFEFEFEF),
    surfaceContainerHigh = Color(0xFFE2E2E2),
    surfaceContainerHighest = Color(0xFFD6D6D6),
    outline = Color(0xFF7A7A7A),
    outlineVariant = Color(0xFFCCCCCC),
)

/** Tokens propios de gymstuff: faja obi, tinta de acción, esfuerzo, récords y carga por músculo. */
@Immutable
data class GymColors(
    val obi: Color,
    val onObi: Color,
    val softObi: Color,
    val ink: Color,
    val onInk: Color,
    val warmup: Color,
    val low: Color,
    val medium: Color,
    val high: Color,
    val max: Color,
    val record: Color,
    /** Carga por músculo, de menos a más (tonos de brasa). */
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

private fun gymColors(dark: Boolean, obi: Color, onObi: Color, softObi: Color) = if (dark) {
    GymColors(
        obi = obi,
        onObi = onObi,
        softObi = softObi,
        ink = Color(0xFFFAFAFA),
        onInk = Color(0xFF0B0B0B),
        warmup = Color(0xFF8E96A8),
        low = Color(0xFF4FC9A4),
        medium = Color(0xFFF0C04A),
        high = Color(0xFFFF9A5A),
        max = Color(0xFFFF6F7D),
        record = Color(0xFFFFD21F),
        load = listOf(Color(0xFFAC4B22), Color(0xFFDE6C26), Color(0xFFF89B3C), Color(0xFFFFD28A)),
    )
} else {
    GymColors(
        obi = obi,
        onObi = onObi,
        softObi = softObi,
        ink = Color(0xFF0B0B0B),
        onInk = Color(0xFFFAFAFA),
        warmup = Color(0xFF687082),
        low = Color(0xFF14805F),
        medium = Color(0xFFB38300),
        high = Color(0xFFD66418),
        max = Color(0xFFCB2F3F),
        record = Color(0xFF8A6B00),
        load = listOf(Color(0xFFE89D3C), Color(0xFFDA7226), Color(0xFFB8441A), Color(0xFF7A2410)),
    )
}

private val LocalGymColors = staticCompositionLocalOf {
    val p = obiPalette(AppAccent.YELLOW)
    gymColors(dark = true, obi = p.obi, onObi = Color(0xFF0B0B0B), softObi = p.darkSoft)
}

val MaterialTheme.gym: GymColors
    @Composable get() = LocalGymColors.current

private fun text(size: Int, line: Int, weight: FontWeight, family: FontFamily = Barlow, spacing: Double = 0.0) =
    TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

private val Type = Typography(
    displayLarge = text(72, 66, FontWeight.Bold, BarlowCondensed, -0.8),
    displayMedium = text(52, 48, FontWeight.Bold, BarlowCondensed, -0.5),
    displaySmall = text(38, 36, FontWeight.Bold, BarlowCondensed, -0.3),
    headlineLarge = text(34, 34, FontWeight.Bold, BarlowCondensed, -0.3),
    headlineMedium = text(28, 28, FontWeight.Bold, BarlowCondensed, -0.2),
    headlineSmall = text(23, 24, FontWeight.Bold, BarlowCondensed),
    titleLarge = text(20, 24, FontWeight.SemiBold),
    titleMedium = text(17, 22, FontWeight.SemiBold),
    titleSmall = text(15, 20, FontWeight.SemiBold),
    bodyLarge = text(17, 24, FontWeight.Normal),
    bodyMedium = text(15, 21, FontWeight.Normal),
    bodySmall = text(13, 18, FontWeight.Normal),
    labelLarge = text(15, 20, FontWeight.SemiBold),
    labelMedium = text(13, 17, FontWeight.Medium),
    labelSmall = text(12, 16, FontWeight.Medium),
)

/** Esquinas rectas: estética de página impresa y viñetas. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp),
)

@Composable
fun AppTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    accent: AppAccent = AppAccent.YELLOW,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val useDynamic = accent == AppAccent.DYNAMIC && Build.VERSION.SDK_INT >= 31
    val palette = obiPalette(accent)
    val colors = when {
        useDynamic -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkScheme(palette)
        else -> lightScheme(palette)
    }
    val obi = if (useDynamic) colors.primary else palette.obi
    val onObi = if (useDynamic) (if (obi.luminance() > 0.42f) Color(0xFF0B0B0B) else Color.White) else Color(0xFF0B0B0B)
    val softObi = if (useDynamic) colors.primaryContainer else if (dark) palette.darkSoft else palette.lightSoft
    CompositionLocalProvider(LocalGymColors provides gymColors(dark, obi, onObi, softObi)) {
        MaterialTheme(colorScheme = colors, typography = Type, shapes = AppShapes, content = content)
    }
}
