// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// TinyKey's own colors, the same blue as the setup screen, so that the app looks the same on every phone
// instead of taking its colors from the wallpaper.
private val LightColors = lightColorScheme(
    primary = Color(0xFF2F6BFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0A2A6B),
    secondary = Color(0xFF4F5B7A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1E6F5),
    onSecondaryContainer = Color(0xFF1A2238),
    tertiary = Color(0xFF7A5AF8),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE8E1FF),
    onTertiaryContainer = Color(0xFF2A1670),
    background = Color(0xFFF2F4F9),
    onBackground = Color(0xFF0F1424),
    surface = Color(0xFFF2F4F9),
    onSurface = Color(0xFF0F1424),
    surfaceVariant = Color(0xFFE3E7F0),
    onSurfaceVariant = Color(0xFF5A627A),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEBEEF5),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE3E7F0),
    outline = Color(0xFF8A92A8),
    outlineVariant = Color(0xFFD5DAE6),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FB0FF),
    onPrimary = Color(0xFF062057),
    primaryContainer = Color(0xFF1D3A8A),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFB4BDD6),
    onSecondary = Color(0xFF1A2238),
    secondaryContainer = Color(0xFF2A334D),
    onSecondaryContainer = Color(0xFFE1E6F5),
    tertiary = Color(0xFFB9A6FF),
    onTertiary = Color(0xFF2A1670),
    tertiaryContainer = Color(0xFF3F2C96),
    onTertiaryContainer = Color(0xFFE8E1FF),
    background = Color(0xFF080B15),
    onBackground = Color(0xFFE8ECF8),
    surface = Color(0xFF080B15),
    onSurface = Color(0xFFE8ECF8),
    surfaceVariant = Color(0xFF242D45),
    onSurfaceVariant = Color(0xFFA3ABC2),
    surfaceContainerLowest = Color(0xFF05070E),
    surfaceContainerLow = Color(0xFF131929),
    surfaceContainer = Color(0xFF171E31),
    surfaceContainerHigh = Color(0xFF1C2439),
    surfaceContainerHighest = Color(0xFF242D45),
    outline = Color(0xFF6E7791),
    outlineVariant = Color(0xFF2A334D),
)

@Composable
fun Theme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val material3 = Typography()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = Typography(
            headlineLarge = material3.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
            headlineMedium = material3.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
            headlineSmall = material3.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
            titleLarge = material3.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            titleMedium = material3.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            titleSmall = material3.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(30.dp),
        ),
        content = content
    )
}

const val previewDark = true
