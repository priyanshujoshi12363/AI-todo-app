package com.example.voicetodo.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.voicetodo.R
import com.example.voicetodo.data.Area

// Night sky over a ridge at first light: ink-navy ground, one marigold sun.
private val Marigold = Color(0xFFFFB42E)
private val Amber = Color(0xFFAD5A00)

private val LightColors = lightColorScheme(
    primary = Amber, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3B0), onPrimaryContainer = Color(0xFF3F2400),
    secondary = Color(0xFF40506E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFE5F0), onSecondaryContainer = Color(0xFF18233A),
    background = Color(0xFFF2F4F8), onBackground = Color(0xFF131C2E),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF131C2E),
    surfaceVariant = Color(0xFFE7EBF2), onSurfaceVariant = Color(0xFF56627A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFF7F8FB),
    surfaceContainerHighest = Color(0xFFE7EBF2),
    outline = Color(0xFF97A2B8), outlineVariant = Color(0xFFDCE1EB),
    inverseSurface = Color(0xFF1F2C46), inverseOnSurface = Color(0xFFEDF1F9), inversePrimary = Marigold,
    error = Color(0xFFB3352B), onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Marigold, onPrimary = Color(0xFF2B1900),
    primaryContainer = Color(0xFF4A3208), onPrimaryContainer = Color(0xFFFFDFA6),
    secondary = Color(0xFFB4C1DB), onSecondary = Color(0xFF18233A),
    secondaryContainer = Color(0xFF26344F), onSecondaryContainer = Color(0xFFDCE5F7),
    background = Color(0xFF0D1524), onBackground = Color(0xFFEDF1F9),
    surface = Color(0xFF152036), onSurface = Color(0xFFEDF1F9),
    surfaceVariant = Color(0xFF1F2C46), onSurfaceVariant = Color(0xFF9FACC6),
    surfaceContainerLowest = Color(0xFF0D1524), surfaceContainerLow = Color(0xFF152036),
    surfaceContainer = Color(0xFF152036), surfaceContainerHigh = Color(0xFF1B2741),
    surfaceContainerHighest = Color(0xFF1F2C46),
    outline = Color(0xFF55648A), outlineVariant = Color(0xFF25334F),
    inverseSurface = Color(0xFFDCE5F7), inverseOnSurface = Color(0xFF131C2E), inversePrimary = Amber,
    error = Color(0xFFFF8A78), onError = Color(0xFF3B0A05),
)

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, vararg weights: Int) = FontFamily(
    weights.map { Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) }
)

val Display = variable(R.font.bricolage, 500, 600, 700, 800)
private val Body = variable(R.font.figtree, 400, 500, 600, 700)

private val AppTypography = Typography(
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 46.sp, letterSpacing = (-1).sp, fontFeatureSettings = "tnum"),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontFamily = Body, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Body, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 12.sp, fontFeatureSettings = "tnum"),
    labelSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 11.sp, fontFeatureSettings = "tnum"),
)

/** One colour per kind of time, used on blocks, goals and the day ribbon alike. */
val Area.color: Color
    @Composable @ReadOnlyComposable get() {
        val dark = MaterialTheme.colorScheme.background == DarkColors.background
        return when (this) {
            Area.BUILD -> if (dark) Marigold else Color(0xFFD98200)
            Area.SCHOOL -> if (dark) Color(0xFF7AAEFF) else Color(0xFF2F6FD6)
            Area.STUDY -> if (dark) Color(0xFF6FD6E0) else Color(0xFF0E8794)
            Area.SKILL -> if (dark) Color(0xFFC7A6FF) else Color(0xFF7B4FD0)
            Area.HEALTH -> if (dark) Color(0xFF74D99A) else Color(0xFF23854B)
            Area.REST -> if (dark) Color(0xFFFF9C80) else Color(0xFFD4532E)
            Area.OTHER -> if (dark) Color(0xFF93A2C2) else Color(0xFF64728F)
        }
    }

val rise: Color @Composable @ReadOnlyComposable get() = Area.HEALTH.color
val fall: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error

@Composable
fun VoiceTodoTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let {
            WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, typography = AppTypography, content = content)
}
