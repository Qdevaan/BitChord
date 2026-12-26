package com.music.bitchord.ui.theme

import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.ExperimentalTextApi
import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppFont

// Apple Music's signature red. No longer the primary accent, but kept for the
// spots (Replay's rank badge) that want that specific red regardless of theme.
val AccentRed = Color(0xFFFA2D48)

/**
 * Warm charcoal rather than black: covers keep their edges on it, and the
 * greys lean the same way so nothing on the page reads as a colder panel.
 * [ColorScheme.tertiary] is the accent while no cover supplies one, see
 * [coverAccent].
 */
private val DarkColors = darkColorScheme(
    primary = Color(0xFFF8F5F2),
    onPrimary = Color(0xFF171412),
    tertiary = Color(0xFFFFB37A),
    onTertiary = Color(0xFF171412),
    background = Color(0xFF121110),
    onBackground = Color(0xFFF8F5F2),
    surface = Color(0xFF1A1817),
    onSurface = Color(0xFFF8F5F2),
    surfaceVariant = Color(0xFF282523),
    onSurfaceVariant = Color(0xFFA8A09A),
    outline = Color(0xFF393532),
)

/** [DarkColors] with the page itself black, which an OLED screen leaves switched off. */
private val BlackColors = DarkColors.copy(
    background = Color.Black,
    surface = Color(0xFF100F0E),
    surfaceVariant = Color(0xFF1F1D1B),
    outline = Color(0xFF2E2A28),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B1816),
    onPrimary = Color.White,
    tertiary = Color(0xFF9A4A16),
    onTertiary = Color.White,
    background = Color(0xFFFCFAF8),
    onBackground = Color(0xFF1B1816),
    surface = Color(0xFFF5F1EE),
    onSurface = Color(0xFF1B1816),
    surfaceVariant = Color(0xFFEDE8E3),
    onSurfaceVariant = Color(0xFF6B645E),
    outline = Color(0xFFDED7D1),
)

/** One weight of the variable font. Its own default is ExtraLight, so every weight is asked for. */
@OptIn(ExperimentalTextApi::class)
private fun manrope(weight: Int, asked: Int = weight) = Font(
    R.font.manrope,
    weight = FontWeight(asked),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Manrope, the app's typeface (SIL Open Font License, see licenses/Manrope-OFL.txt). */
val Manrope = FontFamily(
    manrope(400),
    manrope(500),
    manrope(600),
    manrope(700),
    manrope(800),
    manrope(800, asked = 900),
)

private val BitChordTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-1).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = (-0.1).sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W500, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W500, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, letterSpacing = 0.1.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, letterSpacing = 0.1.sp),
).withFamily(Manrope)

/** The same scale in the phone's own typeface, for [AppFont.LEGACY]. */
private val PhoneTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = (-0.1).sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp),
).withFamily(FontFamily.Default)

/**
 * Vazirmatn for Persian UI, where Manrope lacks Arabic-script glyphs.
 * Letter spacing stays at 0 so cursive Persian letters stay joined cleanly.
 */
val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.W400),
    Font(R.font.vazirmatn_medium, FontWeight.W500),
    Font(R.font.vazirmatn_semibold, FontWeight.W600),
    Font(R.font.vazirmatn_bold, FontWeight.W700),
    Font(R.font.vazirmatn_extrabold, FontWeight.W800),
)

private val VazirmatnTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp),
).withFamily(Vazirmatn)

/** Applies [family] to every style in the scale, so nothing is left on Roboto. */
private fun Typography.withFamily(family: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

@Composable
fun BitChordTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    font: AppFont = AppFont.DEFAULT,
    /** A black page in the dark theme, for OLED screens. */
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val isPersian = LocalConfiguration.current.locales.get(0)?.language == "fa"
    MaterialTheme(
        colorScheme = when {
            !darkTheme -> LightColors
            pureBlack -> BlackColors
            else -> DarkColors
        },
        typography = when {
            isPersian -> VazirmatnTypography
            font == AppFont.LEGACY -> PhoneTypography
            else -> BitChordTypography
        },
        content = content,
    )
}

/**
 * Draws the status and navigation bar glyphs dark or light.
 *
 * `enableEdgeToEdge()` decides this from the *system* dark-mode setting, which
 * is the wrong input the moment the in-app theme disagrees with it: Light theme
 * on a phone in dark mode left white icons on a white bar, invisible. The bars
 * have to follow the content the app is actually painting. The player supplies
 * its own stable light-icon value and paints contrast behind it; every other
 * surface follows the theme. Hence a parameter rather than reading it here.
 */
@Composable
fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = findWindow(view) ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}

