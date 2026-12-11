package com.tickit.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tickit.app.ui.theme.FavouriteColors
import com.tickit.app.ui.theme.contentOn
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Hue / strength / lightness of a colour. Lightness 0 = black, 0.5 = full colour, 1 = white. */
data class Hsl(val h: Float, val s: Float, val l: Float) {
    fun toColor(): Color = Color.hsl(h.coerceIn(0f, 359.9f), s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    fun pure(): Color = Color.hsl(h.coerceIn(0f, 359.9f), s.coerceIn(0f, 1f), 0.5f)

    companion object {
        fun of(c: Color): Hsl {
            val mx = maxOf(c.red, c.green, c.blue)
            val mn = minOf(c.red, c.green, c.blue)
            val d = mx - mn
            val h = when {
                d == 0f -> 0f
                mx == c.red -> 60f * (((c.green - c.blue) / d) % 6f)
                mx == c.green -> 60f * ((c.blue - c.red) / d + 2f)
                else -> 60f * ((c.red - c.green) / d + 4f)
            }.let { if (it < 0) it + 360f else it }
            val l = (mx + mn) / 2f
            val sat = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
            return Hsl(h, sat.coerceIn(0f, 1f), l)
        }
    }
}

fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

/**
 * A round colour wheel: drag round for the colour, in and out for how strong.
 * Underneath, a slider from black, through the colour, to white.
 */
@Composable
fun ColorWheel(hsl: Hsl, onChange: (Hsl) -> Unit, modifier: Modifier = Modifier) {
    val latest by rememberUpdatedState(hsl)
    val change by rememberUpdatedState(onChange)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(200.dp)
                .pointerInput(Unit) {
                    fun pick(p: Offset, fresh: Boolean) {
                        val r = min(size.width, size.height) / 2f
                        val dx = p.x - size.width / 2f
                        val dy = p.y - size.height / 2f
                        var deg = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                        if (deg < 0) deg += 360f
                        val sat = (hypot(dx, dy) / r).coerceIn(0f, 1f)
                        // Coming from black or white, jump back to the full colour so the wheel does something.
                        val l = if (fresh && (latest.l < 0.12f || latest.l > 0.88f)) 0.5f else latest.l
                        change(Hsl(deg, sat, l))
                    }
                    detectTapGestures { pick(it, true) }
                }
                .pointerInput(Unit) {
                    fun pick(p: Offset, fresh: Boolean) {
                        val r = min(size.width, size.height) / 2f
                        val dx = p.x - size.width / 2f
                        val dy = p.y - size.height / 2f
                        var deg = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                        if (deg < 0) deg += 360f
                        val l = if (fresh && (latest.l < 0.12f || latest.l > 0.88f)) 0.5f else latest.l
                        change(Hsl(deg, (hypot(dx, dy) / r).coerceIn(0f, 1f), l))
                    }
                    detectDragGestures(onDragStart = { pick(it, true) }) { ch, _ -> pick(ch.position, false) }
                },
        ) {
            val r = size.minDimension / 2f
            val hues = (0..12).map { Color.hsl((it * 30f) % 360f, 1f, 0.5f) }
            drawCircle(Brush.sweepGradient(hues, center), r)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF808080), Color(0x00808080)), center, r), r)
            // Show how dark or light the slider has made it.
            if (latest.l < 0.5f) drawCircle(Color.Black.copy(alpha = (0.5f - latest.l) * 2f), r)
            if (latest.l > 0.5f) drawCircle(Color.White.copy(alpha = (latest.l - 0.5f) * 2f), r)
            drawCircle(Color.Black.copy(alpha = 0.12f), r, style = Stroke(1.dp.toPx()))
            // The handle.
            val a = Math.toRadians(latest.h.toDouble())
            val p = Offset(center.x + (cos(a) * latest.s * r).toFloat(), center.y + (sin(a) * latest.s * r).toFloat())
            drawCircle(latest.toColor(), 14.dp.toPx(), p)
            drawCircle(Color.White, 14.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.3f), 15.5.dp.toPx(), p, style = Stroke(1.dp.toPx()))
        }
        Spacer(Modifier.height(14.dp))
        BlackWhiteSlider(hsl) { onChange(hsl.copy(l = it)) }
    }
}

/** Black on the left, the full colour in the middle, white on the right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlackWhiteSlider(hsl: Hsl, onLightness: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(18.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color.Black, hsl.pure(), Color.White)))
                    .border(1.dp, Color.Black.copy(alpha = 0.15f), CircleShape),
            )
            Slider(
                value = hsl.l, onValueChange = onLightness, valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = hsl.toColor(),
                    activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent,
                    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
                ),
                thumb = {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(hsl.toColor())
                            .border(3.dp, Color.White, CircleShape)
                            .border(4.dp, Color.Black.copy(alpha = 0.25f), CircleShape),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text("Black", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("Full colour", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { onLightness(0.5f) })
            Spacer(Modifier.weight(1f))
            Text("White", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Favourite colours row with a heart to save the current one.
 * Tap a favourite to use it; press and hold to remove it.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun FavouriteColorsRow(current: Color, onPick: (Color) -> Unit) {
    val context = LocalContext.current
    val favs by FavouriteColors.colors.collectAsState()
    val currentArgb = current.toArgbLong()
    val saved = currentArgb in favs
    var removing by remember { mutableStateOf<Long?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("FAVOURITE COLOURS", style = com.tickit.app.ui.theme.SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            val pop by animateFloatAsState(if (saved) 1.15f else 1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium), label = "heart")
            FilledTonalButton(
                onClick = { if (saved) FavouriteColors.remove(context, currentArgb) else FavouriteColors.add(context, currentArgb) },
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(if (saved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, Modifier.size(18.dp).scale(pop),
                    tint = if (saved) Color(0xFFE03131) else LocalContentColor.current)
                Spacer(Modifier.width(6.dp))
                Text(if (saved) "Saved" else "Save colour")
            }
        }
        if (favs.isEmpty()) {
            Text("Pick a colour you like on the wheel, then tap Save colour to keep it here.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                favs.forEach { argb ->
                    val c = Color(argb.toInt())
                    val sel = argb == currentArgb
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(c)
                            .border(if (sel) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .combinedClickable(onClick = { onPick(c) }, onLongClick = { removing = argb }, onLongClickLabel = "Remove from favourites"),
                        contentAlignment = Alignment.Center,
                    ) { if (sel) Icon(Icons.Rounded.Check, "Selected", tint = contentOn(c), modifier = Modifier.size(18.dp)) }
                }
            }
        }
    }
    removing?.let { argb ->
        AlertDialog(
            onDismissRequest = { removing = null },
            icon = { Box(Modifier.size(32.dp).clip(CircleShape).background(Color(argb.toInt()))) },
            title = { Text("Remove this favourite?") },
            confirmButton = { TextButton(onClick = { FavouriteColors.remove(context, argb); removing = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Keep") } },
        )
    }
}
