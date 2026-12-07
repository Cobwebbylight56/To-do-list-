package com.tickit.app.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tickit.app.data.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Colour themes, designed with the agency-agents UI Designer: warm and friendly, with no
 * indigo/violet primaries (so it doesn't look like a finance app). Every text pairing meets WCAG AA.
 */
private fun c(hex: Long) = Color(0xFF000000 or hex)

private fun light(p: Long, pc: Long, onPc: Long, s: Long, sc: Long, onSc: Long, t: Long, bg: Long, sv: Long, onSv: Long, sCont: Long, outV: Long) =
    lightColorScheme(
        primary = c(p), onPrimary = Color.White, primaryContainer = c(pc), onPrimaryContainer = c(onPc),
        secondary = c(s), onSecondary = Color.White, secondaryContainer = c(sc), onSecondaryContainer = c(onSc),
        tertiary = c(t), onTertiary = Color.White,
        background = c(bg), onBackground = c(0x16161D), surface = Color.White, onSurface = c(0x16161D),
        surfaceVariant = c(sv), onSurfaceVariant = c(onSv),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = c(sCont),
        surfaceContainerHigh = c(sv), surfaceContainerHighest = c(sv),
        outline = c(onSv).copy(alpha = 0.5f), outlineVariant = c(outV),
        error = c(0xDC2626), errorContainer = c(0xFEE2E2), onErrorContainer = c(0x7F1D1D),
    )

private fun dark(p: Long, onP: Long, pc: Long, onPc: Long, s: Long, sc: Long, onSc: Long, t: Long, bg: Long, surf: Long, sv: Long, onSv: Long, sCont: Long, outV: Long) =
    darkColorScheme(
        primary = c(p), onPrimary = c(onP), primaryContainer = c(pc), onPrimaryContainer = c(onPc),
        secondary = c(s), secondaryContainer = c(sc), onSecondaryContainer = c(onSc), tertiary = c(t),
        background = c(bg), onBackground = c(0xEDEDF3), surface = c(surf), onSurface = c(0xEDEDF3),
        surfaceVariant = c(sv), onSurfaceVariant = c(onSv),
        surfaceContainerLowest = c(bg), surfaceContainerLow = c(surf), surfaceContainer = c(sCont),
        surfaceContainerHigh = c(sv), surfaceContainerHighest = c(sv),
        outline = c(onSv).copy(alpha = 0.5f), outlineVariant = c(outV),
        error = c(0xF87171), errorContainer = c(0x450A0A), onErrorContainer = c(0xFECACA),
    )

enum class AppTheme(
    val label: String,
    val emoji: String,
    val light: ColorScheme,
    val dark: ColorScheme,
    val heroLight: List<Color>,
    val heroDark: List<Color>,
) {
    TANGERINE(
        "Tangerine", "🍊",
        light(0xC2410C, 0xFFE3D3, 0x4A1803, 0x0F766E, 0xCCF3EC, 0x04302B, 0xBE185D, 0xFFF8F4, 0xF6ECE6, 0x6B5A51, 0xFBF1EB, 0xEEDFD6),
        dark(0xFFB38A, 0x4A1803, 0x7A2E0E, 0xFFE3D3, 0x5ED6C6, 0x134E48, 0xCCF3EC, 0xFF8FBE, 0x17120F, 0x211A16, 0x2E2520, 0xC4B3A9, 0x271F1B, 0x3D322C),
        listOf(c(0xC2410C), c(0xE03131), c(0xC2255C)), listOf(c(0xB8400C), c(0xC42A2A), c(0xA61E4D)),
    ),
    LAGOON(
        "Lagoon", "🏝️",
        light(0x0F766E, 0xC8F1EA, 0x00332E, 0xA16207, 0xFCEFC7, 0x3D2A02, 0x0369A1, 0xF3FAF9, 0xE3F0EE, 0x4F6461, 0xEAF5F3, 0xD5E6E3),
        dark(0x5ED6C6, 0x00332E, 0x0F4F49, 0xC8F1EA, 0xF5C451, 0x4A3A0A, 0xFCEFC7, 0x7CC4F0, 0x0E1514, 0x151E1D, 0x22302E, 0xA7BDB9, 0x1A2524, 0x2C3B39),
        listOf(c(0x0E7490), c(0x0F766E), c(0x15803D)), listOf(c(0x0B5F75), c(0x0D6159), c(0x146C35)),
    ),
    MEADOW(
        "Meadow", "🌿",
        light(0x2E7D32, 0xD5F0CF, 0x0D2E10, 0xB45309, 0xFDE8C8, 0x3F1D02, 0x0F766E, 0xF6FAF2, 0xE8EFE2, 0x56634F, 0xEEF4E8, 0xDCE5D4),
        dark(0x8FD88A, 0x0D2E10, 0x1F5323, 0xD5F0CF, 0xF7B267, 0x5A3410, 0xFDE8C8, 0x6ED3C4, 0x10140E, 0x181E16, 0x252D22, 0xB2BFAB, 0x1D241B, 0x313B2D),
        listOf(c(0x4D7C0F), c(0x2E7D32), c(0x0F766E)), listOf(c(0x3F6A0C), c(0x24652A), c(0x0D5F59)),
    ),
    BERRY(
        "Berry", "🍓",
        light(0xBE185D, 0xFFD9E6, 0x3F0420, 0x0E7490, 0xCDEFF7, 0x022F3B, 0xC2410C, 0xFFF7F9, 0xF5E6EC, 0x6A5560, 0xFBEEF2, 0xEDDAE2),
        dark(0xFF8DB8, 0x4A0526, 0x7D1240, 0xFFD9E6, 0x67D3EC, 0x0F4A5A, 0xCDEFF7, 0xFFB38A, 0x171013, 0x21171B, 0x302228, 0xC9B1BB, 0x281D21, 0x3E2D34),
        listOf(c(0xE03131), c(0xC2255C), c(0xA61E4D)), listOf(c(0xB82626), c(0xA01F4C), c(0x85183E)),
    ),
    SKY(
        "Sky", "☁️",
        light(0x0277BD, 0xD3EBFA, 0x002B45, 0xC2410C, 0xFFE3D3, 0x4A1803, 0x0F766E, 0xF4F9FD, 0xE4EEF5, 0x4F606C, 0xEBF3F9, 0xD6E3EC),
        dark(0x7CC4F5, 0x002B45, 0x0B4D78, 0xD3EBFA, 0xFFB38A, 0x7A2E0E, 0xFFE3D3, 0x5ED6C6, 0x0E1317, 0x151C22, 0x222C34, 0xA8B8C4, 0x1A232A, 0x2B3741),
        listOf(c(0x0E7490), c(0x0277BD), c(0x1565C0)), listOf(c(0x0B5F80), c(0x025F96), c(0x0F4F99)),
    ),
}

/** Remembers which theme was picked (on this phone). */
object ThemeStore {
    private val _theme = MutableStateFlow(AppTheme.TANGERINE)
    val theme: StateFlow<AppTheme> = _theme.asStateFlow()

    fun load(context: Context) {
        val name = context.getSharedPreferences("tickit_prefs", Context.MODE_PRIVATE).getString("theme", null)
        _theme.value = AppTheme.entries.firstOrNull { it.name == name } ?: AppTheme.TANGERINE
    }

    fun set(context: Context, t: AppTheme) {
        context.getSharedPreferences("tickit_prefs", Context.MODE_PRIVATE).edit().putString("theme", t.name).apply()
        _theme.value = t
    }
}

/** One colour per priority, used for dots, bars and chips. The same in every theme so meaning never changes. */
fun Priority.color(dark: Boolean): Color = when (this) {
    Priority.URGENT -> if (dark) Color(0xFFFF6B6B) else Color(0xFFD92D20)
    Priority.SOON -> if (dark) Color(0xFFFFC14D) else Color(0xFFA86500)
    Priority.CAN_WAIT -> if (dark) Color(0xFF6CB4FF) else Color(0xFF1F6FD1)
    Priority.SOMEDAY -> if (dark) Color(0xFFA0A4B8) else Color(0xFF6B7084)
}

/**
 * 16 colours people can pick for a list. The first 8 sit roughly where the old 8 were,
 * so lists that already exist keep a similar colour.
 */
val ListColors = listOf(
    Color(0xFF1D4ED8), // Cobalt
    Color(0xFF0F766E), // Teal
    Color(0xFFBE185D), // Raspberry
    Color(0xFFB45309), // Amber
    Color(0xFF15803D), // Forest
    Color(0xFF9333EA), // Grape
    Color(0xFFC2410C), // Coral
    Color(0xFF0277BD), // Sky
    Color(0xFFC92A2A), // Cherry
    Color(0xFFE11D48), // Rose
    Color(0xFFA16207), // Mustard
    Color(0xFF5C7F0F), // Olive
    Color(0xFF0E7490), // Lagoon
    Color(0xFFA21CAF), // Plum
    Color(0xFF8D5A3B), // Cocoa
    Color(0xFF475569), // Slate
)

/** The gradient for the big header card in the current theme. */
val LocalHeroColors = staticCompositionLocalOf { AppTheme.TANGERINE.heroLight }

/** True when the phone's "remove animations" setting is on: looping animations then stay still. */
val LocalReduceMotion = staticCompositionLocalOf { false }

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
fun TickitTheme(theme: AppTheme = AppTheme.TANGERINE, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    val reduce = remember {
        !inspection && runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    CompositionLocalProvider(
        LocalHeroColors provides if (dark) theme.heroDark else theme.heroLight,
        LocalReduceMotion provides reduce,
    ) {
        MaterialTheme(
            colorScheme = if (dark) theme.dark else theme.light,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

val SectionLabel = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
