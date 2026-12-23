package com.ab0x.localmlsound.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ab0x.localmlsound.R
import com.ab0x.localmlsound.data.Prefs

val Plex = FontFamily(Font(R.font.plex_regular, FontWeight.Normal), Font(R.font.plex_medium, FontWeight.Medium), Font(R.font.plex_bold, FontWeight.Bold))
val Mono = FontFamily(Font(R.font.plex_mono, FontWeight.Medium))

// Teal is "signal", orange is "recording or live". Nothing else is orange.
private val Light = lightColorScheme(
    primary = Color(0xFF0A6A70), onPrimary = Color.White, primaryContainer = Color(0xFFCDEBE8), onPrimaryContainer = Color(0xFF06363A),
    secondary = Color(0xFF45605F), onSecondary = Color.White, secondaryContainer = Color(0xFFDCE8E6), onSecondaryContainer = Color(0xFF1B3231),
    tertiary = Color(0xFFC24A12), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFDFCF), onTertiaryContainer = Color(0xFF6A2404),
    background = Color(0xFFF1F5F4), onBackground = Color(0xFF12201F), surface = Color(0xFFF1F5F4), onSurface = Color(0xFF12201F),
    surfaceVariant = Color(0xFFE2EAE8), onSurfaceVariant = Color(0xFF4A5E5C), surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBFDFC), surfaceContainer = Color(0xFFE9F0EE), surfaceContainerHigh = Color(0xFFE2EAE8), surfaceContainerHighest = Color(0xFFDAE4E2),
    outline = Color(0xFF788D8A), outlineVariant = Color(0xFFC6D3D0), error = Color(0xFFB3261E), errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF5F1511))
private val Dark = darkColorScheme(
    primary = Color(0xFF7FD9D2), onPrimary = Color(0xFF05363A), primaryContainer = Color(0xFF0E4C51), onPrimaryContainer = Color(0xFFC6F2EE),
    secondary = Color(0xFFAFC9C6), onSecondary = Color(0xFF1B3231), secondaryContainer = Color(0xFF274140), onSecondaryContainer = Color(0xFFD5E8E6),
    tertiary = Color(0xFFFF9C6B), onTertiary = Color(0xFF4F1A02), tertiaryContainer = Color(0xFF713010), onTertiaryContainer = Color(0xFFFFDFCF),
    background = Color(0xFF0C1719), onBackground = Color(0xFFDDE8E6), surface = Color(0xFF0C1719), onSurface = Color(0xFFDDE8E6),
    surfaceVariant = Color(0xFF223335), onSurfaceVariant = Color(0xFFA6BAB7), surfaceContainerLowest = Color(0xFF152427), surfaceContainerLow = Color(0xFF132123), surfaceContainer = Color(0xFF182A2D), surfaceContainerHigh = Color(0xFF203437), surfaceContainerHighest = Color(0xFF2A4043),
    outline = Color(0xFF7F9592), outlineVariant = Color(0xFF344A4C), error = Color(0xFFF2B8B5), errorContainer = Color(0xFF7A221C), onErrorContainer = Color(0xFFF9DEDC))

private fun t(size: Int, line: Int, w: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = Plex, fontSize = size.sp, lineHeight = line.sp, fontWeight = w)
private val Type = Typography(
    headlineMedium = t(26, 36, FontWeight.Bold), headlineSmall = t(22, 32, FontWeight.Bold), titleLarge = t(19, 28, FontWeight.Bold), titleMedium = t(16, 24, FontWeight.Medium), titleSmall = t(14, 21, FontWeight.Medium),
    bodyLarge = t(16, 26), bodyMedium = t(14, 22), bodySmall = t(13, 20), labelLarge = t(14, 20, FontWeight.Medium), labelMedium = t(12, 18, FontWeight.Medium), labelSmall = t(11, 16, FontWeight.Medium))
val MonoText = TextStyle(fontFamily = Mono, fontSize = 13.sp, lineHeight = 20.sp)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = when (Prefs.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val view = LocalView.current
    SideEffect { (view.context as? Activity)?.window?.let { w -> WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } } }
    MaterialTheme(if (dark) Dark else Light, Shapes(small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp)), Type) {
        CompositionLocalProvider(LocalLayoutDirection provides if (Prefs.arabicUi) LayoutDirection.Rtl else LayoutDirection.Ltr, content = content)
    }
}
