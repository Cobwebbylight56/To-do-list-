package com.tickit.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.tickit.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

/**
 * Animation helpers (planned with the agency-agents Whimsy Injector).
 * Rule: motion explains a change or is a one-off reward. Nothing loops except tiny, slow touches.
 */

/** Rises and fades in, one after another by [index]. Only when [enabled] (first view after launch). */
@Composable
fun Modifier.staggerIn(index: Int, enabled: Boolean): Modifier {
    if (!enabled || LocalReduceMotion.current) return this
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(45L * index.coerceAtMost(10))
        a.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
    }
    return graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 28.dp.toPx()
        val s = 0.96f + 0.04f * a.value
        scaleX = s; scaleY = s
    }
}

/** A number that counts up/down to its new value. */
@Composable
fun CountingText(value: Int, style: TextStyle, color: Color, prefix: String = "", suffix: String = "") {
    val v by animateIntAsState(
        value,
        if (LocalReduceMotion.current) snap() else tween(650, easing = FastOutSlowInEasing),
        label = "count",
    )
    Text("$prefix$v$suffix", style = style, color = color)
}

/** A small number that rolls up or down like an odometer when it changes. */
@Composable
fun RollingNumber(value: Int, style: TextStyle, color: Color, suffix: String = "") {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically { if (up) it else -it } + fadeIn()) togetherWith
                (slideOutVertically { if (up) -it else it } + fadeOut()) using SizeTransform(clip = false)
        },
        label = "roll",
    ) { n -> Text("$n$suffix", style = style, color = color) }
}

/**
 * Goes slowly from 0 to 1 once, then rests. Redraws about 15 times a second instead of the screen's
 * full 120, which looks the same for something this slow and lets the phone idle in between.
 */
@Composable
fun rememberSlowDrift(durationMs: Int): State<Float> {
    val drift = remember { mutableFloatStateOf(0f) }
    if (!LocalReduceMotion.current) LaunchedEffect(Unit) {
        val start = android.os.SystemClock.uptimeMillis()
        while (drift.floatValue < 1f) {
            delay(66)
            val t = ((android.os.SystemClock.uptimeMillis() - start).toFloat() / durationMs).coerceIn(0f, 1f)
            drift.floatValue = FastOutSlowInEasing.transform(t)
        }
    }
    return drift
}
