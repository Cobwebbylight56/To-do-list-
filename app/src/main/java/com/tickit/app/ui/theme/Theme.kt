package com.tickit.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tickit.app.data.Priority

private val Indigo = Color(0xFF4F46E5)
private val IndigoLight = Color(0xFFA5B4FC)

private val Light = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0EA5A4),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = Color(0xFFDB2777),
    background = Color(0xFFF6F6FB),
    onBackground = Color(0xFF16161D),
    surface = Color.White,
    onSurface = Color(0xFF16161D),
    surfaceVariant = Color(0xFFEDEDF5),
    onSurfaceVariant = Color(0xFF5B5B6E),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF0F0F7),
    surfaceContainerHigh = Color(0xFFEAEAF3),
    outline = Color(0xFFC9C9D6),
    outlineVariant = Color(0xFFE3E3EC),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val Dark = darkColorScheme(
    primary = IndigoLight,
    onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF312E81),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF5EEAD4),
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFFF472B6),
    background = Color(0xFF0F0F14),
    onBackground = Color(0xFFEDEDF3),
    surface = Color(0xFF1A1A22),
    onSurface = Color(0xFFEDEDF3),
    surfaceVariant = Color(0xFF26262F),
    onSurfaceVariant = Color(0xFFA9A9BA),
    surfaceContainerLow = Color(0xFF1A1A22),
    surfaceContainer = Color(0xFF20202A),
    surfaceContainerHigh = Color(0xFF2A2A35),
    outline = Color(0xFF4A4A58),
    outlineVariant = Color(0xFF30303B),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA),
)

/** One colour per priority, used for dots, bars and chips. */
fun Priority.color(dark: Boolean): Color = when (this) {
    Priority.URGENT -> if (dark) Color(0xFFFF6B6B) else Color(0xFFE5484D)
    Priority.SOON -> if (dark) Color(0xFFFFC14D) else Color(0xFFE59400)
    Priority.CAN_WAIT -> if (dark) Color(0xFF6CB4FF) else Color(0xFF2F80ED)
    Priority.SOMEDAY -> if (dark) Color(0xFFA0A4B8) else Color(0xFF8B8FA3)
}

/** Colours people can pick for a list. */
val ListColors = listOf(
    Color(0xFF4F46E5), Color(0xFF0EA5A4), Color(0xFFDB2777), Color(0xFFF59E0B),
    Color(0xFF16A34A), Color(0xFF7C3AED), Color(0xFFEA580C), Color(0xFF0284C7),
)

private val AppTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun TickitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

val SectionLabel = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
