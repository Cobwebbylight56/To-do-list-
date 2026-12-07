package com.tickit.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class SwipeAction(val label: String, val icon: ImageVector, val color: Color, val onSwiped: () -> Unit, val slidesAway: Boolean = false)

/**
 * A deliberate swipe: the row has to be dragged more than [threshold] of its width
 * and let go there. A quick flick does nothing, so tasks aren't ticked by accident.
 * The background fills in and the phone buzzes once you've dragged far enough.
 */
@Composable
fun SwipeRow(
    right: SwipeAction,
    left: SwipeAction,
    modifier: Modifier = Modifier,
    threshold: Float = 0.5f,
    content: @Composable () -> Unit,
) {
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val limit = width * threshold
    val armed = abs(offset.value) >= limit && offset.value != 0f
    LaunchedEffect(armed) { if (armed) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }

    val action = if (offset.value >= 0) right else left
    val bg by animateColorAsState(if (armed) action.color else action.color.copy(alpha = 0.12f), label = "swipeBg")
    val fg = if (armed) Color.White else action.color

    Box(modifier.onSizeChanged { width = it.width }) {
        if (offset.value != 0f) {
            Box(
                Modifier.matchParentSize().clip(MaterialTheme.shapes.medium).background(bg).padding(horizontal = 20.dp),
                contentAlignment = if (offset.value > 0) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(action.icon, null, tint = fg, modifier = Modifier.scale(if (armed) 1.2f else 1f))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (armed) "Let go to ${action.label.lowercase()}" else "Keep swiping to ${action.label.lowercase()}",
                        color = fg, style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            // A little resistance so it takes a proper drag.
                            offset.snapTo((offset.value + delta * 0.75f).coerceIn(-width.toFloat(), width.toFloat()))
                        }
                    },
                    onDragStopped = {
                        val v = offset.value
                        val a = if (v > 0) right else left
                        if (abs(v) >= limit) {
                            if (a.slidesAway) {
                                offset.animateTo(if (v > 0) width.toFloat() else -width.toFloat(), tween(180))
                                a.onSwiped()
                            } else {
                                a.onSwiped()
                                offset.animateTo(0f)
                            }
                        } else {
                            offset.animateTo(0f)
                        }
                    },
                ),
        ) { content() }
    }
}
