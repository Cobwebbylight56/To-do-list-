package com.tickit.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.tickit.app.ui.theme.AppTheme
import com.tickit.app.ui.theme.DarkStyle
import com.tickit.app.ui.theme.LocalAppTheme
import com.tickit.app.ui.theme.LocalDarkStyle
import com.tickit.app.ui.theme.LocalHeroColors
import com.tickit.app.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * The page background: the theme colour plus a calm, slowly drifting pattern
 * that matches the theme (citrus circles, waves, leaves, hearts or clouds).
 * Screens sit on top with see-through backgrounds; cards stay solid.
 */
@Composable
fun Backdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val theme = LocalAppTheme.current
    val dark = isSystemInDarkTheme()
    val style = LocalDarkStyle.current
    val accent = MaterialTheme.colorScheme.primary
    val second = LocalHeroColors.current.last()
    var alpha = if (dark) 0.11f else 0.085f
    if (dark && style == DarkStyle.BLACK) alpha /= 2f
    val drift: State<Float> = if (LocalReduceMotion.current) remember { mutableFloatStateOf(0.5f) } else {
        rememberInfiniteTransition(label = "backdrop").animateFloat(
            0f, 1f, infiniteRepeatable(tween(21_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift",
        )
    }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Canvas(Modifier.fillMaxSize()) {
            val t = drift.value
            when (theme) {
                AppTheme.TANGERINE -> citrus(t, accent, second, alpha)
                AppTheme.LAGOON -> waves(t, accent, alpha)
                AppTheme.MEADOW -> leaves(t, accent, alpha)
                AppTheme.BERRY -> hearts(t, accent, alpha)
                AppTheme.SKY -> clouds(t, accent, alpha)
            }
        }
        content()
    }
}

/** A gentle back-and-forth of ±6dp, each shape on its own timing. */
private fun DrawScope.wobble(t: Float, i: Int): Offset {
    val phase = (t + i * 0.37f) * 2f * PI.toFloat()
    val d = 6f * density
    return Offset(sin(phase) * d, sin(phase * 0.8f + i) * d)
}

private fun DrawScope.citrus(t: Float, a: Color, b: Color, alpha: Float) {
    val w = size.width; val h = size.height; val dp = density
    // Corners and edges only, never the middle.
    val spots = listOf(
        Triple(0.02f, 0.06f, 110f), Triple(0.98f, 0.18f, 80f), Triple(0.0f, 0.55f, 60f),
        Triple(1.0f, 0.62f, 100f), Triple(0.12f, 0.98f, 90f), Triple(0.9f, 0.96f, 50f),
    )
    spots.forEachIndexed { i, (x, y, r) ->
        val c = (if (i % 2 == 0) a else b).copy(alpha = alpha)
        val o = Offset(x * w, y * h) + wobble(t, i)
        drawCircle(c, r * dp, o)
        // A slice ring inside, like a cut orange.
        drawCircle(c, r * dp * 0.72f, o, style = Stroke(3f * dp))
    }
}

private fun DrawScope.waves(t: Float, a: Color, alpha: Float) {
    val w = size.width; val h = size.height; val dp = density
    repeat(3) { i ->
        val base = h * (0.72f + i * 0.1f)
        val p = Path().apply {
            moveTo(0f, h)
            var x = 0f
            while (x <= w + 4f) {
                val y = base + sin((x / w + t + i * 0.3f) * 2f * PI.toFloat()) * 10f * dp
                lineTo(x, y); x += 8f
            }
            lineTo(w, h); close()
        }
        drawPath(p, a.copy(alpha = alpha))
    }
}

private fun DrawScope.leaves(t: Float, a: Color, alpha: Float) {
    val w = size.width; val h = size.height; val dp = density
    val rnd = java.util.Random(7)
    repeat(8) { i ->
        val left = i % 2 == 0
        val x = if (left) w * (0.02f + rnd.nextFloat() * 0.1f) else w * (0.88f + rnd.nextFloat() * 0.1f)
        val y = h * (0.08f + i * 0.11f)
        val o = Offset(x, y) + wobble(t, i)
        val angle = rnd.nextFloat() * 180f - 90f + (t - 0.5f) * 10f
        rotate(angle, o) {
            drawOval(a.copy(alpha = alpha), Offset(o.x - 9f * dp, o.y - 18f * dp), Size(18f * dp, 36f * dp))
            drawLine(a.copy(alpha = alpha * 1.4f), Offset(o.x, o.y - 16f * dp), Offset(o.x, o.y + 16f * dp), 1.5f * dp)
        }
    }
}

private fun DrawScope.hearts(t: Float, a: Color, alpha: Float) {
    val w = size.width; val h = size.height; val dp = density
    // One big soft blob at the top-right.
    drawCircle(a.copy(alpha = alpha), 150f * dp, Offset(w * 1.02f, h * 0.02f) + wobble(t, 9))
    val rnd = java.util.Random(11)
    repeat(10) { i ->
        val col = i % 3; val row = i / 3
        val x = w * (0.08f + col * 0.42f + rnd.nextFloat() * 0.12f)
        val y = h * (0.12f + row * 0.24f + rnd.nextFloat() * 0.08f)
        val s = (8f + rnd.nextFloat() * 10f) * dp
        heart(Offset(x, y) + wobble(t, i), s, a.copy(alpha = alpha * 1.2f))
    }
}

private fun DrawScope.heart(c: Offset, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + s * 0.9f)
        cubicTo(c.x - s * 1.4f, c.y - s * 0.1f, c.x - s * 0.7f, c.y - s * 1.1f, c.x, c.y - s * 0.35f)
        cubicTo(c.x + s * 0.7f, c.y - s * 1.1f, c.x + s * 1.4f, c.y - s * 0.1f, c.x, c.y + s * 0.9f)
        close()
    }
    drawPath(p, color)
}

private fun DrawScope.clouds(t: Float, a: Color, alpha: Float) {
    val w = size.width; val h = size.height; val dp = density
    val spots = listOf(Offset(0.12f, 0.08f), Offset(0.82f, 0.16f), Offset(0.2f, 0.36f), Offset(0.9f, 0.46f))
    spots.forEachIndexed { i, s ->
        val o = Offset(s.x * w, s.y * h) + wobble(t, i) + Offset((t - 0.5f) * 24f * dp * (if (i % 2 == 0) 1 else -1), 0f)
        val r = (30f + i * 7f) * dp
        val c = a.copy(alpha = alpha)
        drawCircle(c, r, o)
        drawCircle(c, r * 0.75f, o + Offset(-r * 1.0f, r * 0.25f))
        drawCircle(c, r * 0.8f, o + Offset(r * 1.0f, r * 0.2f))
    }
}
