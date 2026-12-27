package com.tickit.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.tickit.app.logic.IconGuess
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import com.tickit.app.ui.theme.LocalHeroColors
import com.tickit.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tickit.app.data.Priority
import com.tickit.app.data.Task
import com.tickit.app.logic.AttentionItem
import com.tickit.app.logic.AttentionReason
import com.tickit.app.logic.Clash
import com.tickit.app.logic.Format
import com.tickit.app.ui.theme.SectionLabel
import com.tickit.app.ui.theme.color

@Composable
fun CheckCircle(checked: Boolean, color: Color, name: String, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(if (checked) color else Color.Transparent, label = "fill")
    // Little "pop" when ticked.
    val pop = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(checked) {
        if (first) { first = false; return@LaunchedEffect }
        if (checked) {
            pop.animateTo(1.35f, tween(110))
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }
    Box(
        modifier
            .size(48.dp) // big touch target
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics { contentDescription = if (checked) "$name, ticked. Tap to untick" else "Tick off $name" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .scale(pop.value)
                .clip(CircleShape)
                .background(fill)
                .border(2.5.dp, color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedVisibility(checked, enter = scaleIn(spring(Spring.DampingRatioMediumBouncy)), exit = scaleOut()) {
                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** A coloured chip showing when something is due and whether it's late. */
@Composable
fun DueChip(task: Task, now: Long) {
    val due = task.dueAt ?: return
    val overdue = !task.done && due <= now
    val soon = !task.done && !overdue && due - now < 2 * 3_600_000L
    val (bg, fg) = when {
        overdue -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        soon -> Priority.SOON.color(isSystemInDarkTheme()).copy(alpha = 0.16f) to Priority.SOON.color(isSystemInDarkTheme())
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val text = when {
        overdue -> "Overdue · ${Format.relative(due, now)}"
        soon -> "${Format.time(due)} · ${Format.relative(due, now)}"
        else -> Format.whenLabel(due, now)
    }
    // Gentle pulse on overdue / due-soon chips (colour only, so nothing jiggles).
    // Three times when it appears, then it rests.
    val pulse = remember { Animatable(0.5f) }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(overdue, soon) {
        if ((overdue || soon) && !reduce) repeat(3) {
            pulse.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            pulse.animateTo(0.5f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    Row(
        Modifier.clip(RoundedCornerShape(8.dp))
            .drawBehind {
                val p = pulse.value
                drawRect(bg.copy(alpha = (bg.alpha * (0.6f + 0.8f * p)).coerceAtMost(1f)))
            }
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (task.remindBeforeMinutes != null) Icons.Rounded.NotificationsActive else Icons.Rounded.Schedule,
            null, tint = fg, modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    task: Task,
    now: Long,
    listName: String?,
    clashes: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    menu: TaskMenuActions,
    modifier: Modifier = Modifier,
) {
    val pColor = task.priority.color(isSystemInDarkTheme())
    val alpha by animateFloatAsState(if (task.done) 0.55f else 1f, label = "alpha")
    val haptic = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (task.done) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
        shadowElevation = if (task.done) 0.dp else 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Box {
            Row(
                Modifier
                    .height(IntrinsicSize.Min)
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menuOpen = true },
                        onClickLabel = "Edit",
                        onLongClickLabel = "More options",
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(5.dp).fillMaxHeight().background(pColor.copy(alpha = alpha)))
                CheckCircle(task.done, pColor, task.title, onToggle, Modifier.padding(start = 2.dp))
                SymbolBubble(IconGuess.iconFor(task), faded = task.done)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (task.done) TextDecoration.LineThrough else null,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (task.notes.isNotBlank()) {
                        Text(
                            task.notes, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (task.done) {
                        Text(
                            if (task.repeat == com.tickit.app.data.Repeat.NONE) "Ticked off ✓" else "Ticked off ✓ · ${task.repeat.resetsText.lowercase()}",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 2.dp),
                        )
                    } else if (task.dueAt != null || listName != null || clashes || task.repeat != com.tickit.app.data.Repeat.NONE ||
                        task.steps.isNotEmpty() || task.started) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (task.steps.isEmpty()) JobStatusChip(task)
                            if (task.repeat != com.tickit.app.data.Repeat.NONE) {
                                Row(
                                    Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Autorenew, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Spacer(Modifier.width(3.dp))
                                    Text(when (task.repeat) { com.tickit.app.data.Repeat.DAILY -> "Daily"; com.tickit.app.data.Repeat.WEEKLY -> "Weekly"; else -> "Monthly" },
                                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                            }
                            DueChip(task, now)
                            if (clashes) {
                                Icon(Icons.Rounded.Warning, "Clashes with another task", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            }
                            if (listName != null) {
                                Text(listName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                        CardSteps(task, pColor, menu.jobs)
                    }
                    if (!task.done) Box(Modifier.padding(top = 6.dp)) { WhyChip(task) }
                }
                IconButton(onClick = onClick) {
                    Icon(Icons.Rounded.Edit, "Edit ${task.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                }
            }
            TaskMenu(task, menuOpen, onDismiss = { menuOpen = false }, actions = menu, onEdit = onClick, onToggle = onToggle)
        }
    }
}

/** What the press-and-hold menu can do. */
class TaskMenuActions(
    val setPriority: (Task, Priority) -> Unit,
    val snooze: (Task) -> Unit,
    val addToCalendar: (Task) -> Unit,
    val delete: (Task) -> Unit,
    val jobs: JobUi? = null,
    val explain: ((Task) -> Unit)? = null,
    /** Dated tasks go into the calendar by themselves, so there's nothing to save by hand. */
    val calendarConnected: Boolean = false,
)

@Composable
private fun TaskMenu(task: Task, open: Boolean, onDismiss: () -> Unit, actions: TaskMenuActions, onEdit: () -> Unit, onToggle: () -> Unit) {
    val dark = isSystemInDarkTheme()
    DropdownMenu(expanded = open, onDismissRequest = onDismiss, shape = MaterialTheme.shapes.medium) {
        DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { onDismiss(); onEdit() })
        DropdownMenuItem(
            text = { Text(if (task.done) "Untick" else "Tick off") },
            leadingIcon = { Icon(if (task.done) Icons.Rounded.Undo else Icons.Rounded.Check, null) },
            onClick = { onDismiss(); onToggle() },
        )
        if (actions.jobs != null) {
            DropdownMenuItem(
                text = { Text("Found more to do") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                onClick = { onDismiss(); actions.jobs.foundMore = task },
            )
            if (!task.started && task.steps.isEmpty() && !task.done) {
                DropdownMenuItem(
                    text = { Text("I've started this") },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                    onClick = { onDismiss(); actions.jobs.setStarted(task) },
                )
            }
        }
        HorizontalDivider()
        Priority.entries.forEach { p ->
            DropdownMenuItem(
                text = { Text(p.label, fontWeight = if (p == task.priority) FontWeight.Bold else null) },
                leadingIcon = { Box(Modifier.size(14.dp).clip(CircleShape).background(p.color(dark))) },
                trailingIcon = { if (p == task.priority) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) },
                onClick = { onDismiss(); actions.setPriority(task, p) },
            )
        }
        HorizontalDivider()
        if (actions.explain != null && !task.done && task.repeat == com.tickit.app.data.Repeat.NONE) {
            DropdownMenuItem(text = { Text("Why is this here?") }, leadingIcon = { Icon(Icons.Rounded.HelpOutline, null) }, onClick = { onDismiss(); actions.explain.invoke(task) })
        }
        if (!task.done) {
            DropdownMenuItem(text = { Text("Remind me in 1 hour") }, leadingIcon = { Icon(Icons.Rounded.Snooze, null) }, onClick = { onDismiss(); actions.snooze(task) })
        }
        if (!actions.calendarConnected) DropdownMenuItem(text = { Text("Save to calendar") }, leadingIcon = { Icon(Icons.Rounded.Event, null) }, onClick = { onDismiss(); actions.addToCalendar(task) })
        DropdownMenuItem(
            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); actions.delete(task) },
        )
    }
}

@Composable
fun SectionHeader(priority: Priority, done: Int, total: Int, modifier: Modifier = Modifier) {
    val c = priority.color(isSystemInDarkTheme())
    val progress by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, label = "sec")
    Column(modifier.padding(top = 18.dp, bottom = 6.dp, start = 4.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(c))
            Spacer(Modifier.width(8.dp))
            Text(priority.label.uppercase(), style = SectionLabel, color = c)
            Spacer(Modifier.width(8.dp))
            Text(priority.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            RollingNumber(done, SectionLabel, MaterialTheme.colorScheme.onSurfaceVariant)
            Text("/$total", style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { progress },
            color = c, trackColor = c.copy(alpha = 0.15f), strokeCap = StrokeCap.Round,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp),
            drawStopIndicator = {},
        )
    }
}

/** The colourful card at the top: greeting and progress. The gradient drifts very slowly. */
@Composable
fun HeroCard(
    title: String, left: Int, doneToday: Int, now: Long, colors: List<Color>? = null,
    leftWord: String = "to do", nothing: String = "Nothing here yet - add something below",
) {
    val total = left + doneToday
    val progress by animateFloatAsState(if (total == 0) 0f else doneToday.toFloat() / total, tween(700), label = "progress")
    val gradient = colors ?: LocalHeroColors.current
    val drift = rememberSlowDrift(10_000)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .drawBehind {
                val s = drift.value
                val w = size.width
                drawRect(
                    Brush.linearGradient(
                        gradient,
                        start = Offset(-w * 0.6f + s * w * 0.6f, 0f),
                        end = Offset(w * 0.9f + s * w * 0.6f, size.height),
                        tileMode = TileMode.Mirror,
                    )
                )
            }
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${Format.greeting(now)} ${Format.greetingEmoji(now)}", color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyMedium)
                Text(title, color = Color.White, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                val line = MaterialTheme.typography.bodyMedium
                when {
                    total == 0 -> Text(nothing, color = Color.White.copy(alpha = 0.92f), style = line)
                    left == 0 -> Text("All done. Nice work! 🎉", color = Color.White.copy(alpha = 0.92f), style = line)
                    else -> Row {
                        CountingText(left, line, Color.White.copy(alpha = 0.92f), suffix = " $leftWord · ")
                        CountingText(doneToday, line, Color.White.copy(alpha = 0.92f), suffix = " ticked off")
                    }
                }
            }
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(64.dp),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    strokeWidth = 6.dp,
                    strokeCap = StrokeCap.Round,
                )
                CountingText(if (total == 0) 0 else doneToday * 100 / total, MaterialTheme.typography.labelLarge, Color.White, suffix = "%")
            }
        }
    }
}

@Composable
private fun AlertCardFrame(
    icon: ImageVector,
    tint: Color,
    container: Color,
    title: String,
    subtitle: String,
    initiallyOpen: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    Surface(shape = MaterialTheme.shapes.medium, color = container, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Hide" else "Show")
            }
            AnimatedVisibility(open, enter = expandVertically(), exit = shrinkVertically()) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    content()
                }
            }
        }
    }
}

/** "Needs attention": overdue, due soon, and things not checked on in a while. */
@Composable
fun AttentionCard(
    items: List<AttentionItem>,
    now: Long,
    onOpen: (Task) -> Unit,
    onDone: (Task) -> Unit,
    onStillOnIt: (Task) -> Unit,
    onSnooze: (Task) -> Unit,
) {
    val overdue = items.count { it.reason == AttentionReason.OVERDUE }
    val subtitle = buildList {
        if (overdue > 0) add("$overdue overdue")
        val soon = items.count { it.reason == AttentionReason.DUE_SOON }
        if (soon > 0) add("$soon due soon")
        val stale = items.count { it.reason == AttentionReason.NOT_CHECKED }
        if (stale > 0) add("$stale not checked on")
    }.joinToString(" · ")
    AlertCardFrame(
        icon = Icons.Rounded.NotificationsActive,
        tint = if (overdue > 0) MaterialTheme.colorScheme.error else Priority.SOON.color(isSystemInDarkTheme()),
        container = MaterialTheme.colorScheme.surface,
        title = "Needs your attention",
        subtitle = subtitle,
        initiallyOpen = true,
    ) {
        items.take(5).forEach { item ->
            Surface(
                onClick = { onOpen(item.task) },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SymbolBubble(IconGuess.iconFor(item.task), size = 28.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(item.task.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        when (item.reason) {
                            AttentionReason.NOT_CHECKED -> "Not checked on for ${Format.relative(item.task.lastCheckedAt, now).removeSuffix(" ago")}"
                            else -> item.reason.label + (item.task.dueAt?.let { " · ${Format.whenLabel(it, now)}" } ?: "")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.reason == AttentionReason.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 36.dp, top = 2.dp),
                    )
                    Row(Modifier.padding(start = 28.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { onDone(item.task) }) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Done")
                        }
                        if (item.reason == AttentionReason.NOT_CHECKED) {
                            TextButton(onClick = { onStillOnIt(item.task) }) { Text("Still on it") }
                        }
                        TextButton(onClick = { onSnooze(item.task) }) {
                            Icon(Icons.Rounded.Snooze, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Later (3 h)")
                        }
                    }
                }
            }
        }
        if (items.size > 5) {
            Text("+${items.size - 5} more", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
fun ClashCard(clashes: List<Clash>, onOpen: (Task) -> Unit) {
    AlertCardFrame(
        icon = Icons.Rounded.Warning,
        tint = MaterialTheme.colorScheme.error,
        container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
        title = "${clashes.size} clashing reminder${if (clashes.size == 1) "" else "s"}",
        subtitle = "These overlap - move one so you're not in two places",
        initiallyOpen = false,
    ) {
        clashes.take(6).forEach { c ->
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                    ClashLine(c.first, onOpen)
                    Text("clashes with", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp))
                    ClashLine(c.second, onOpen)
                }
            }
        }
    }
}

@Composable
private fun ClashLine(t: Task, onOpen: (Task) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onOpen(t) }.padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(t.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "${Format.whenLabel(t.dueAt!!)} – ${Format.time(t.endAt!!)}",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A pill for a list. Long-press for options. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListPill(
    name: String,
    color: Color,
    icon: ImageVector,
    selected: Boolean,
    count: Int,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val bg by animateColorAsState(if (selected) color else MaterialTheme.colorScheme.surface, label = "pill")
    val onC = com.tickit.app.ui.theme.contentOn(color)
    val fg = if (selected) onC else MaterialTheme.colorScheme.onSurface
    val scale by animateFloatAsState(if (selected) 1.05f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "pillScale")
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier
            .scale(scale)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick?.let { lc -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); lc() } })
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) onC else color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(name, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        if (count > 0) {
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.clip(CircleShape).background(if (selected) onC.copy(alpha = 0.25f) else color.copy(alpha = 0.15f)).padding(horizontal = 7.dp, vertical = 1.dp),
            ) { Text("$count", color = if (selected) onC else color, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

/** Shown when everything in the list is ticked, just before the ticked tasks clear away. */
@Composable
fun CelebrationCard(count: Int, repeat: com.tickit.app.data.Repeat = com.tickit.app.data.Repeat.NONE) {
    val bounce = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { bounce.animateTo(1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessLow)) }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().scale(bounce.value)) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🎉", style = MaterialTheme.typography.displaySmall)
            Text("All done!", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(
                when (repeat) {
                    com.tickit.app.data.Repeat.DAILY -> "You ticked off all $count for today."
                    com.tickit.app.data.Repeat.WEEKLY -> "You ticked off all $count for this week."
                    com.tickit.app.data.Repeat.MONTHLY -> "You ticked off all $count for this month."
                    else -> "You ticked off all $count. Clearing them away…"
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/** A short burst of falling confetti over the whole screen. */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    val pieces = remember {
        val r = java.util.Random()
        val colors = listOf(0xFFC2410C, 0xFFE11D48, 0xFFF59E0B, 0xFF16A34A, 0xFF0EA5A4, 0xFF0277BD, 0xFFFACC15, 0xFFBE185D)
        List(90) {
            ConfettiPiece(
                x = r.nextFloat(), delay = r.nextFloat() * 0.35f, speed = 0.7f + r.nextFloat() * 0.6f,
                drift = (r.nextFloat() - 0.5f) * 0.3f, spin = (r.nextFloat() - 0.5f) * 1440f,
                size = 6f + r.nextFloat() * 8f, color = Color(colors[it % colors.size]),
            )
        }
    }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(2600, easing = LinearEasing)) }
    Canvas(modifier) {
        pieces.forEach { p ->
            val local = ((t.value - p.delay) / (1f - p.delay)).coerceIn(0f, 1f)
            if (local <= 0f || local >= 1f) return@forEach
            val y = -20f + local * p.speed * (size.height + 40f)
            val x = (p.x + p.drift * local) * size.width
            rotate(p.spin * local, pivot = Offset(x, y)) {
                drawRect(p.color.copy(alpha = 1f - local * 0.6f), topLeft = Offset(x, y), size = Size(p.size, p.size * 0.6f))
            }
        }
    }
}

private class ConfettiPiece(val x: Float, val delay: Float, val speed: Float, val drift: Float, val spin: Float, val size: Float, val color: Color)

/** Type a task and press enter. The symbol updates as you type. */
@Composable
fun QuickAddBar(onAdd: (String) -> Unit, onMore: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val spin = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }
    fun add() {
        if (text.isNotBlank()) {
            onAdd(text.trim()); text = ""
            // A little flourish so you know it landed, even if the new task is off-screen.
            scope.launch { spin.snapTo(0f); spin.animateTo(360f, tween(450, easing = FastOutSlowInEasing)) }
            scope.launch { pop.animateTo(1.25f, tween(120)); pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) }
        }
    }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (text.isBlank()) {
                Box(
                    Modifier.size(38.dp).graphicsLayer { rotationZ = spin.value; scaleX = pop.value; scaleY = pop.value }
                        .clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                SymbolBubble(IconGuess.guess(text))
            }
            TextField(
                value = text, onValueChange = { text = it },
                placeholder = { Text("Quick add… e.g. Buy milk") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add(); if (text.isBlank()) focus.clearFocus() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f),
            )
            AnimatedVisibility(text.isNotBlank()) {
                Row {
                    IconButton(onClick = { onMore(text.trim()); text = "" }) { Icon(Icons.Rounded.Tune, "More options") }
                    FilledIconButton(onClick = ::add) { Icon(Icons.AutoMirrored.Rounded.Send, "Add") }
                }
            }
        }
    }
}
