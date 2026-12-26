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
import androidx.compose.ui.graphics.luminance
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

/** The background style used in dark mode (designed by the UI Designer agent). */
enum class DarkStyle(val label: String, val blurb: String, val bg: Long, val surf: Long, val sCont: Long, val sv: Long, val onSv: Long, val outV: Long, val ink: Long) {
    CHARCOAL("Charcoal", "Clean neutral grey", 0x121212, 0x1E1E1E, 0x242424, 0x2C2C2C, 0xB3B3B3, 0x3A3A3A, 0xEDEDED),
    MIDNIGHT("Midnight", "Deep navy, glowing colours", 0x0B1020, 0x141B2D, 0x19223A, 0x222C45, 0xA9B4CC, 0x2F3A55, 0xE8ECF6),
    BLACK("Black", "True black, saves battery on OLED", 0x000000, 0x121212, 0x161616, 0x1F1F1F, 0xB0B0B0, 0x2A2A2A, 0xF2F2F2),
}

/** A theme's colours in one dark style: p, onP, pc, onPc, s, sc, onSc, t, then 3 hero stops. */
private class DarkAccents(vararg val v: Long)

private fun darkScheme(st: DarkStyle, a: DarkAccents) = darkColorScheme(
    primary = c(a.v[0]), onPrimary = c(a.v[1]), primaryContainer = c(a.v[2]), onPrimaryContainer = c(a.v[3]),
    secondary = c(a.v[4]), secondaryContainer = c(a.v[5]), onSecondaryContainer = c(a.v[6]), tertiary = c(a.v[7]),
    background = c(st.bg), onBackground = c(st.ink), surface = c(st.surf), onSurface = c(st.ink),
    surfaceVariant = c(st.sv), onSurfaceVariant = c(st.onSv),
    surfaceContainerLowest = c(st.bg), surfaceContainerLow = c(st.surf), surfaceContainer = c(st.sCont),
    surfaceContainerHigh = c(st.sv), surfaceContainerHighest = c(st.sv),
    outline = c(st.onSv).copy(alpha = 0.5f), outlineVariant = c(st.outV),
    error = c(0xF87171), errorContainer = c(0x450A0A), onErrorContainer = c(0xFECACA),
)

enum class AppTheme(
    val label: String,
    val emoji: String,
    val light: ColorScheme,
    val heroLight: List<Color>,
    private val charcoal: DarkAccents,
    private val midnight: DarkAccents,
    private val black: DarkAccents,
) {
    TANGERINE(
        "Tangerine", "🍊",
        light(0xC2410C, 0xFFE3D3, 0x4A1803, 0x0F766E, 0xCCF3EC, 0x04302B, 0xBE185D, 0xFFF8F4, 0xF6ECE6, 0x6B5A51, 0xFBF1EB, 0xEEDFD6),
        listOf(c(0xC2410C), c(0xE03131), c(0xC2255C)),
        DarkAccents(0xFF9E5E, 0x3D1600, 0x6B2A08, 0xFFDCC8, 0x4FD1C1, 0x0F4A44, 0xC6F5EE, 0xFF85B3, 0xC2410C, 0xD9381E, 0xB8264F),
        DarkAccents(0xFFA36B, 0x3D1600, 0x5C2810, 0xFFDCC8, 0x5EEAD4, 0x0E3F45, 0xCCFBF1, 0xFF8FC7, 0xC2410C, 0xB91C1C, 0x9D174D),
        DarkAccents(0xFF8A3D, 0x2B0E00, 0x4D1D05, 0xFFD5BD, 0x2DD4BF, 0x083A35, 0xB8F5EC, 0xFF6FA8, 0xC2410C, 0xB91C1C, 0xA21447),
    ),
    LAGOON(
        "Lagoon", "🏝️",
        light(0x0F766E, 0xC8F1EA, 0x00332E, 0xA16207, 0xFCEFC7, 0x3D2A02, 0x0369A1, 0xF3FAF9, 0xE3F0EE, 0x4F6461, 0xEAF5F3, 0xD5E6E3),
        listOf(c(0x0E7490), c(0x0F766E), c(0x15803D)),
        DarkAccents(0x4FD8C6, 0x00332E, 0x0D4A44, 0xC2F5EC, 0xF7C548, 0x4A3A08, 0xFCEFC7, 0x7CC8F5, 0x0E7490, 0x0F766E, 0x15803D),
        DarkAccents(0x5EEAD4, 0x00302A, 0x0B3F3B, 0xCCFBF1, 0xFCD34D, 0x453508, 0xFEF3C7, 0x7DD3FC, 0x0C5E78, 0x0D6B63, 0x116B34),
        DarkAccents(0x2EE6CC, 0x002B26, 0x053832, 0xBFF8EE, 0xFFC933, 0x3D2E00, 0xFFF0C2, 0x5CC8FF, 0x0E7490, 0x0F766E, 0x15803D),
    ),
    MEADOW(
        "Meadow", "🌿",
        light(0x2E7D32, 0xD5F0CF, 0x0D2E10, 0xB45309, 0xFDE8C8, 0x3F1D02, 0x0F766E, 0xF6FAF2, 0xE8EFE2, 0x56634F, 0xEEF4E8, 0xDCE5D4),
        listOf(c(0x4D7C0F), c(0x2E7D32), c(0x0F766E)),
        DarkAccents(0x8BDB84, 0x0B2E0E, 0x1E4F22, 0xD3F2CD, 0xF8B26A, 0x573210, 0xFDE6C6, 0x6ED6C6, 0x4D7C0F, 0x2E7D32, 0x0F766E),
        DarkAccents(0x86EFAC, 0x052E16, 0x14532D, 0xDCFCE7, 0xFDBA74, 0x5A300C, 0xFFEDD5, 0x5EEAD4, 0x3F6A0C, 0x1F6B2A, 0x0D5F59),
        DarkAccents(0x6EE77A, 0x03290A, 0x0F3F16, 0xCDF8D0, 0xFFAA4D, 0x4A2700, 0xFFE5C2, 0x3DE0CB, 0x3F7A0C, 0x1F7A2E, 0x0B6F66),
    ),
    BERRY(
        "Berry", "🍓",
        light(0xBE185D, 0xFFD9E6, 0x3F0420, 0x0E7490, 0xCDEFF7, 0x022F3B, 0xC2410C, 0xFFF7F9, 0xF5E6EC, 0x6A5560, 0xFBEEF2, 0xEDDAE2),
        listOf(c(0xE03131), c(0xC2255C), c(0xA61E4D)),
        DarkAccents(0xFF8AB8, 0x4A0526, 0x6E1238, 0xFFD9E6, 0x66D4EC, 0x0F4859, 0xCDEFF7, 0xFFB38A, 0xD12B2B, 0xBE185D, 0x9D174D),
        DarkAccents(0xFF94C2, 0x4A0526, 0x5E1035, 0xFFDCEB, 0x67E8F9, 0x0B3F4D, 0xCFFAFE, 0xFDBA8C, 0xB91C47, 0x9D174D, 0x831843),
        DarkAccents(0xFF5C9D, 0x3D001A, 0x52082A, 0xFFD1E3, 0x3DD8F5, 0x033B47, 0xC2F4FC, 0xFF9E66, 0xD11F4D, 0xBE185D, 0x9D174D),
    ),
    SKY(
        "Sky", "☁️",
        light(0x0277BD, 0xD3EBFA, 0x002B45, 0xC2410C, 0xFFE3D3, 0x4A1803, 0x0F766E, 0xF4F9FD, 0xE4EEF5, 0x4F606C, 0xEBF3F9, 0xD6E3EC),
        listOf(c(0x0E7490), c(0x0277BD), c(0x1565C0)),
        DarkAccents(0x7CC6F7, 0x002B45, 0x0B4A73, 0xD3EBFA, 0xFFB38A, 0x6B2A0B, 0xFFE3D3, 0x5ED6C6, 0x0E7490, 0x0277BD, 0x1565C0),
        DarkAccents(0x7DD3FC, 0x002B45, 0x0B3D63, 0xD7EEFC, 0xFDBA8C, 0x5C280E, 0xFFE4D4, 0x5EEAD4, 0x075985, 0x0369A1, 0x1D4ED8),
        DarkAccents(0x4DB8FF, 0x00213A, 0x053558, 0xCDE9FF, 0xFF9E66, 0x4D1F05, 0xFFDCC6, 0x2EE6CC, 0x0277BD, 0x0369A1, 0x1D4ED8),
    );

    private fun accents(st: DarkStyle) = when (st) {
        DarkStyle.CHARCOAL -> charcoal
        DarkStyle.MIDNIGHT -> midnight
        DarkStyle.BLACK -> black
    }

    fun dark(st: DarkStyle): ColorScheme = darkScheme(st, accents(st))

    fun heroDark(st: DarkStyle): List<Color> = accents(st).v.takeLast(3).map { c(it) }
}

/** Remembers which theme was picked (on this phone). */
object ThemeStore {
    private val _theme = MutableStateFlow(AppTheme.TANGERINE)
    val theme: StateFlow<AppTheme> = _theme.asStateFlow()
    private val _darkStyle = MutableStateFlow(DarkStyle.CHARCOAL)
    val darkStyle: StateFlow<DarkStyle> = _darkStyle.asStateFlow()

    fun load(context: Context) {
        val prefs = context.getSharedPreferences("tickit_prefs", Context.MODE_PRIVATE)
        _theme.value = AppTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: AppTheme.TANGERINE
        _darkStyle.value = DarkStyle.entries.firstOrNull { it.name == prefs.getString("dark_style", null) } ?: DarkStyle.CHARCOAL
    }

    fun setDark(context: Context, st: DarkStyle) {
        context.getSharedPreferences("tickit_prefs", Context.MODE_PRIVATE).edit().putString("dark_style", st.name).apply()
        _darkStyle.value = st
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

/** Read out by TalkBack, in the same order as [ListColors]. */
val ListColorNames = listOf(
    "Cobalt", "Teal", "Raspberry", "Amber", "Forest", "Grape", "Coral", "Sky",
    "Cherry", "Rose", "Mustard", "Olive", "Lagoon", "Plum", "Cocoa", "Slate",
)

/** The colour a list shows in: its colour-wheel pick, or one of [ListColors]. */
fun listColor(l: com.tickit.app.data.TaskList): Color =
    l.customColor?.let { Color(it.toInt()) } ?: ListColors[l.colorIndex % ListColors.size]

/** Darkens a pale colour until white writing on it is easy to read. */
fun Color.deepenForWhite(): Color {
    var c = this
    repeat(8) { if (c.luminance() > 0.22f) c = androidx.compose.ui.graphics.lerp(c, Color.Black, 0.15f) }
    return c
}

/** White or near-black, whichever reads better on [bg]. */
fun contentOn(bg: Color): Color = if (bg.luminance() > 0.42f) Color(0xFF1A1A1A) else Color.White

/** Favourite colours saved from the colour wheel (kept on this phone). */
object FavouriteColors {
    private val _colors = MutableStateFlow<List<Long>>(emptyList())
    val colors: StateFlow<List<Long>> = _colors.asStateFlow()

    fun load(context: Context) {
        val raw = context.getSharedPreferences("tickit_prefs", Context.MODE_PRIVATE).getString("fav_colors", "") ?: ""
        _colors.value = raw.split(',').mapNotNull { it.toLongOrNull() }
    }

    private fun save(context: Context, list: List<Long>) {
        context.getSharedPreferences("tickit_prefs", Context.MODE_PRIVATE).edit().putString("fav_colors", list.joinToString(",")).apply()
        _colors.value = list
    }

    fun add(context: Context, argb: Long) {
        if (argb in _colors.value) return
        save(context, (listOf(argb) + _colors.value).take(16))
    }

    /** For screenshots and tests only. */
    fun preview(list: List<Long>) { _colors.value = list }

    fun remove(context: Context, argb: Long) = save(context, _colors.value - argb)
}

/** The gradient for the big header card in the current theme. */
val LocalHeroColors = staticCompositionLocalOf { AppTheme.TANGERINE.heroLight }

/** True when the phone's "remove animations" setting is on: looping animations then stay still. */
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalAppTheme = staticCompositionLocalOf { AppTheme.TANGERINE }
val LocalDarkStyle = staticCompositionLocalOf { DarkStyle.CHARCOAL }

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
fun TickitTheme(theme: AppTheme = AppTheme.TANGERINE, darkStyle: DarkStyle = DarkStyle.CHARCOAL, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    val reduce = remember {
        !inspection && runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    CompositionLocalProvider(
        LocalHeroColors provides if (dark) theme.heroDark(darkStyle) else theme.heroLight,
        LocalReduceMotion provides reduce,
        LocalAppTheme provides theme,
        LocalDarkStyle provides darkStyle,
    ) {
        MaterialTheme(
            colorScheme = if (dark) theme.dark(darkStyle) else theme.light,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

val SectionLabel = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
