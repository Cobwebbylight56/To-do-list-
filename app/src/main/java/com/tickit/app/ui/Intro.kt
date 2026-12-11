package com.tickit.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tickit.app.ui.theme.LocalHeroColors
import kotlinx.coroutines.launch

private val EaseOutCubic = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

/** Where [p] is between [a] and [b], as 0..1. */
private fun part(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)

/**
 * The 1.2-second welcome after the system loading screen: the card pops in, the tick
 * draws itself, the spark spins, "Tickit" slides up, then it all fades into the home page.
 * Tap to skip.
 */
@Composable
fun IntroOverlay(onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1200, easing = LinearEasing))
        done()
    }
    IntroScreen(
        progress.value,
        Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {
            // Skip straight to the fade.
            scope.launch {
                if (progress.value < 0.75f) progress.snapTo(0.75f)
                progress.animateTo(1f, tween(250))
                done()
            }
        },
    )
}

/** One frame of the intro; [progress] goes 0 → 1. */
@Composable
fun IntroScreen(progress: Float, modifier: Modifier = Modifier) {
    val hero = LocalHeroColors.current
    val p = progress
    val fade = 1f - part(p, 0.75f, 1f)
    Box(
        modifier.fillMaxSize().alpha(fade).background(Brush.linearGradient(hero)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(180.dp)) {
                val u = size.minDimension / 108f // logo units → pixels
                val cardScale = 0.8f + 0.2f * FastOutSlowInEasing.transform(part(p, 0f, 0.25f))
                val cardAlpha = part(p, 0f, 0.12f)
                scale(cardScale, Offset(52f * u, 56f * u)) {
                    rotate(-6f, Offset(52f * u, 56f * u)) {
                        drawRoundRect(Color.Black.copy(alpha = 0.2f * cardAlpha), Offset(35f * u, 40f * u), Size(38f * u, 38f * u), CornerRadius(9f * u))
                        drawRoundRect(Color.White.copy(alpha = cardAlpha), Offset(33f * u, 37f * u), Size(38f * u, 38f * u), CornerRadius(9f * u))
                    }
                }
                // The tick draws itself.
                val tickT = EaseOutCubic.transform(part(p, 0.167f, 0.5f))
                if (tickT > 0f) {
                    val full = Path().apply { moveTo(40f * u, 56f * u); lineTo(50f * u, 66f * u); lineTo(77f * u, 34f * u) }
                    val pm = PathMeasure().apply { setPath(full, false) }
                    val seg = Path()
                    pm.getSegment(0f, pm.length * tickT, seg, true)
                    drawPath(seg, Color.White, style = Stroke(11f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(seg, Color(0xFFC2410C), style = Stroke(7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                // The spark pops and spins.
                val sp = part(p, 0.458f, 0.667f)
                if (sp > 0f) {
                    val pop = if (sp < 0.6f) 1.2f * (sp / 0.6f) else 1.2f - 0.2f * ((sp - 0.6f) / 0.4f)
                    val c = Offset(34f * u, 31f * u)
                    rotate(90f * sp, c) {
                        scale(pop, c) {
                            val star = Path().apply {
                                moveTo(c.x, c.y - 6f * u); lineTo(c.x + 1.27f * u, c.y - 1.27f * u)
                                lineTo(c.x + 6f * u, c.y); lineTo(c.x + 1.27f * u, c.y + 1.27f * u)
                                lineTo(c.x, c.y + 6f * u); lineTo(c.x - 1.27f * u, c.y + 1.27f * u)
                                lineTo(c.x - 6f * u, c.y); lineTo(c.x - 1.27f * u, c.y - 1.27f * u); close()
                            }
                            drawPath(star, Color(0xFFFFE066))
                        }
                    }
                    drawCircle(Color.White.copy(alpha = 0.8f * sp), 1.5f * u, Offset(80f * u, 46f * u))
                }
            }
            // "Tickit" fades in and slides up.
            val w = FastOutSlowInEasing.transform(part(p, 0.54f, 0.75f))
            Text(
                "Tickit",
                style = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp),
                color = Color.White,
                modifier = Modifier.alpha(w).offset(y = (12f * (1f - w)).dp),
            )
            Text(
                "Tick it off. Feel good.",
                style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(top = 4.dp).alpha(w).offset(y = (12f * (1f - w)).dp),
            )
        }
    }
}
