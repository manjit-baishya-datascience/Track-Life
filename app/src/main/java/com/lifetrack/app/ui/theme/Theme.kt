package com.lifetrack.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** All colours of the app live here. Change a value and the whole app follows. */
object Lt {
    val Bg = Color(0xFF0E0E0F)        // screen background
    val Surface = Color(0xFF1C1C1F)   // dark cards and input boxes
    val Surface2 = Color(0xFF2B2B30)  // pills on dark cards
    val Text = Color(0xFFF4F4F4)
    val Muted = Color(0xFF9A9AA2)
    val Ink = Color(0xFF111111)       // text on coloured cards

    val Finance = Color(0xFFA8D56B)
    val Fitness = Color(0xFFF0764E)
    val Investments = Color(0xFF79B4FF)
    val Chores = Color(0xFFF2CE4B)
    val Projects = Color(0xFFF4A6C8)
    val Cream = Color(0xFFF3E7C4)
    val Danger = Color(0xFFFF6B5E)
}

private val scheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Lt.Ink,
    primaryContainer = Color.White,
    onPrimaryContainer = Lt.Ink,
    secondary = Lt.Finance,
    onSecondary = Lt.Ink,
    secondaryContainer = Lt.Surface2,
    onSecondaryContainer = Lt.Text,
    tertiary = Lt.Chores,
    onTertiary = Lt.Ink,
    tertiaryContainer = Lt.Finance,
    onTertiaryContainer = Lt.Ink,
    background = Lt.Bg,
    onBackground = Lt.Text,
    surface = Lt.Surface,
    onSurface = Lt.Text,
    surfaceVariant = Lt.Surface2,
    onSurfaceVariant = Lt.Muted,
    surfaceContainer = Lt.Surface,
    surfaceContainerHigh = Lt.Surface,
    surfaceContainerHighest = Lt.Surface2,
    surfaceContainerLow = Lt.Surface,
    error = Lt.Danger,
    outline = Lt.Surface2,
)

private val type = Typography(
    displaySmall = TextStyle(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp),
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun LifeTrackTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
