package com.tickit.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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

/** Hue / saturation / brightness of a colour. */
data class Hsv(val h: Float, val s: Float, val v: Float) {
    fun toColor(): Color = Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))

    companion object {
        fun of(c: Color): Hsv {
            val mx = maxOf(c.red, c.green, c.blue)
            val mn = minOf(c.red, c.green, c.blue)
            val d = mx - mn
            val h = when {
                d == 0f -> 0f
                mx == c.red -> 60f * (((c.green - c.blue) / d) % 6f)
                mx == c.green -> 60f * ((c.blue - c.red) / d + 2f)
                else -> 60f * ((c.red - c.green) / d + 4f)
            }.let { if (it < 0) it + 360f else it }
            return Hsv(h, if (mx == 0f) 0f else d / mx, mx)
        }
    }
}

fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

/**
 * A round colour wheel: drag round for the colour, in and out for how strong,
 * plus a brightness slider underneath.
 */
@Composable
fun ColorWheel(hsv: Hsv, onChange: (Hsv) -> Unit, modifier: Modifier = Modifier) {
    val latest by rememberUpdatedState(hsv)
    val change by rememberUpdatedState(onChange)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(200.dp)
                .pointerInput(Unit) {
                    fun pick(p: Offset) {
                        val r = min(size.width, size.height) / 2f
                        val dx = p.x - size.width / 2f
                        val dy = p.y - size.height / 2f
                        var deg = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                        if (deg < 0) deg += 360f
                        val sat = (hypot(dx, dy) / r).coerceIn(0f, 1f)
                        change(latest.copy(h = deg, s = sat, v = if (latest.v < 0.25f) 0.85f else latest.v))
                    }
                    detectTapGestures { pick(it) }
                }
                .pointerInput(Unit) {
                    fun pick(p: Offset) {
                        val r = min(size.width, size.height) / 2f
                        val dx = p.x - size.width / 2f
                        val dy = p.y - size.height / 2f
                        var deg = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                        if (deg < 0) deg += 360f
                        change(latest.copy(h = deg, s = (hypot(dx, dy) / r).coerceIn(0f, 1f)))
                    }
                    detectDragGestures(onDragStart = { pick(it) }) { ch, _ -> pick(ch.position) }
                },
        ) {
            val r = size.minDimension / 2f
            val hues = (0..12).map { Color.hsv((it * 30f) % 360f, 1f, 1f) }
            drawCircle(Brush.sweepGradient(hues, center), r)
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center, r), r)
            // Darken for the brightness setting.
            drawCircle(Color.Black.copy(alpha = 1f - latest.v), r)
            // The handle.
            val a = Math.toRadians(latest.h.toDouble())
            val p = Offset(center.x + (cos(a) * latest.s * r).toFloat(), center.y + (sin(a) * latest.s * r).toFloat())
            drawCircle(latest.toColor(), 14.dp.toPx(), p)
            drawCircle(Color.White, 14.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.25f), 15.5.dp.toPx(), p, style = Stroke(1.dp.toPx()))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Dark", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(
                value = hsv.v, onValueChange = { onChange(hsv.copy(v = it)) }, valueRange = 0.2f..1f,
                colors = SliderDefaults.colors(thumbColor = hsv.toColor(), activeTrackColor = hsv.toColor()),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Text("Bright", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
