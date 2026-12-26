package com.example.voicetodo.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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

// ---- Black, white and gray only. Always dark. ----
private val Ink = Color(0xFF111114)
private val Snow = Color(0xFFFFFFFF)

private val AppColors = darkColorScheme(
    primary = Snow, onPrimary = Ink,
    primaryContainer = Snow, onPrimaryContainer = Ink,
    secondary = Color(0xFFCACACF), onSecondary = Ink,
    secondaryContainer = Color(0xFF2A2A2F), onSecondaryContainer = Snow,
    tertiary = Color(0xFFCACACF), onTertiary = Ink,
    background = Color(0xFF0B0B0D), onBackground = Snow,
    surface = Color(0xFF161619), onSurface = Snow,
    surfaceVariant = Color(0xFF232327), onSurfaceVariant = Color(0xFFA6A6AE),
    surfaceTint = Color(0xFF161619),
    surfaceContainerLowest = Color(0xFF0B0B0D), surfaceContainerLow = Color(0xFF161619),
    surfaceContainer = Color(0xFF161619), surfaceContainerHigh = Color(0xFF1D1D21),
    surfaceContainerHighest = Color(0xFF232327),
    inverseSurface = Color(0xFF2E2E33), inverseOnSurface = Snow, inversePrimary = Snow,
    outline = Color(0xFF5A5A62), outlineVariant = Color(0xFF2A2A2E),
    error = Color(0xFFE57373), onError = Ink,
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

/** One shade per kind of time, used on blocks, goals and the day ribbon alike. Work is brightest, rest recedes. */
val Area.color: Color
    get() = when (this) {
        Area.BUILD -> Color(0xFFFFFFFF)
        Area.STUDY -> Color(0xFFD2D2D8)
        Area.SCHOOL -> Color(0xFFB0B0B8)
        Area.SKILL -> Color(0xFF94949C)
        Area.HEALTH -> Color(0xFF7C7C85)
        Area.OTHER -> Color(0xFF66666E)
        Area.REST -> Color(0xFF515158)
    }

@Composable
fun VoiceTodoTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let {
            WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }
    MaterialTheme(colorScheme = AppColors, typography = AppTypography, content = content)
}
