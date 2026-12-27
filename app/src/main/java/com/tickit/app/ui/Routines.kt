package com.tickit.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tickit.app.data.Impact
import com.tickit.app.data.Repeat
import com.tickit.app.data.Task
import com.tickit.app.logic.Format
import com.tickit.app.logic.Importance
import com.tickit.app.logic.Repeats

val DailyColor = Color(0xFF0277BD)
val WeeklyColor = Color(0xFF0C7F7E)
val MonthlyColor = Color(0xFFBE185D)

private class Routine(val repeat: Repeat, val key: String, val label: String, val color: Color, val done: String, val example: String)

private val routines = listOf(
    Routine(Repeat.DAILY, TodoViewModel.DAILY, "Today", DailyColor, "All done today", "Wash up or Feed the dog"),
    Routine(Repeat.WEEKLY, TodoViewModel.WEEKLY, "This week", WeeklyColor, "All done this week", "Put the bins out"),
    Routine(Repeat.MONTHLY, TodoViewModel.MONTHLY, "This month", MonthlyColor, "All done this month", "Pay the rent"),
)

private const val MAX_ROWS = 4

/** Everyday, weekly and monthly jobs on the front page: pick one of the three and tick things off right there. */
@Composable
fun RoutinesCard(
    tasks: List<Task>, now: Long,
    onToggle: (Task) -> Unit, onEdit: (Task) -> Unit, onOpen: (String) -> Unit, onAdd: (Repeat) -> Unit,
    startWith: Repeat? = null,
) {
    val byRepeat = remember(tasks) { tasks.groupBy { it.repeat } }
    // Opens on today's jobs, or the next set with something left. Never switches by itself after that.
    var picked by rememberSaveable {
        mutableStateOf(startWith ?: routines.firstOrNull { r -> byRepeat[r.repeat].orEmpty().any { !it.done } }?.repeat ?: Repeat.DAILY)
    }
    val routine = routines.first { it.repeat == picked }
    val all = byRepeat[picked].orEmpty()
    // Ones ticked while you're looking stay where they are; ones ticked before sit at the bottom.
    val doneBefore = remember(picked) { all.filter { it.done }.map { it.id }.toSet() }
    val rows = remember(all, now, doneBefore) {
        all.sortedWith(compareBy<Task>({ it.done && it.id in doneBefore }, { (it.dueAt ?: Long.MAX_VALUE) > now }, { it.dueAt ?: Long.MAX_VALUE }, { it.priority.ordinal }, { it.createdAt }))
    }

    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp)) {
            Row(Modifier.height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                routines.forEach { r -> Segment(r, byRepeat[r.repeat].orEmpty(), r.repeat == picked, now, Modifier.weight(1f)) { picked = r.repeat } }
            }
            Spacer(Modifier.height(4.dp))
            when {
                all.isEmpty() -> Text(
                    "Nothing here yet. Add things like ${routine.example}.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
                )
                all.all { it.done } -> Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(10.dp))
                    Text("${routine.done}. ${if (picked == Repeat.DAILY) "Starts again at midnight" else Repeats.resetLabel(picked, now)}", style = MaterialTheme.typography.bodyMedium)
                }
                else -> rows.take(MAX_ROWS).forEach { RoutineRow(it, routine.color, now, { onToggle(it) }, { onEdit(it) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onAdd(picked) }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add") }
                Spacer(Modifier.weight(1f))
                val more = if (all.any { !it.done }) all.size - MAX_ROWS else 0
                TextButton(onClick = { onOpen(routine.key) }) { Text(if (more > 0) "$more more · Open" else "Open") }
            }
        }
    }
}

@Composable
private fun Segment(r: Routine, tasks: List<Task>, selected: Boolean, now: Long, modifier: Modifier, onClick: () -> Unit) {
    val done = tasks.count { it.done }
    val late = tasks.any { !it.done && it.dueAt != null && it.dueAt <= now }
    val paint = boxPaint(r.color)
    val on = if (selected) paint.on else MaterialTheme.colorScheme.onSurface
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier.fillMaxHeight().clip(shape)
            .then(if (selected) Modifier.background(paint.brush) else Modifier.background(r.color.copy(alpha = 0.12f)))
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = "${r.label}, $done of ${tasks.size} ticked" + if (late) ", something is overdue" else "" }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(r.label, style = MaterialTheme.typography.labelLarge, color = on, textAlign = TextAlign.Center)
            Text("$done/${tasks.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = on)
        }
        if (late) Box(
            Modifier.align(Alignment.TopEnd).padding(end = 4.dp).size(10.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.error).border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
        )
    }
}

@Composable
private fun RoutineRow(t: Task, color: Color, now: Long, onToggle: () -> Unit, onEdit: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        CheckCircle(t.done, color, t.title, onToggle)
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Edit", onClick = onEdit).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                t.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textDecoration = if (t.done) TextDecoration.LineThrough else null,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (t.done) 0.55f else 1f), modifier = Modifier.weight(1f),
            )
            if (t.dueAt != null && !t.done) {
                val late = t.dueAt <= now
                Spacer(Modifier.width(8.dp))
                Text(
                    when { late -> "Overdue"; t.repeat == Repeat.DAILY -> Format.time(t.dueAt); else -> Format.whenLabel(t.dueAt, now) },
                    style = MaterialTheme.typography.labelMedium, color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---- Why it matters ------------------------------------------------------------------------------

val Impact.icon: ImageVector
    get() = when (this) {
        Impact.SAFETY -> Icons.Rounded.Shield
        Impact.DAMAGE -> Icons.AutoMirrored.Rounded.TrendingUp
        Impact.HEALTH -> Icons.Rounded.Favorite
        Impact.MONEY -> Icons.Rounded.Payments
        Impact.NONE -> Icons.Rounded.Remove
    }

/** Says why a job matters: the reason someone typed, or else the kind of reason. Nothing if there's none. */
@Composable
fun WhyChip(task: Task) {
    val impact = Importance.of(task)
    if (task.repeat != Repeat.NONE || (impact == Impact.NONE && task.why.isBlank())) return
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(c.tertiaryContainer).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (impact == Impact.NONE) Icons.Rounded.Info else impact.icon, null, Modifier.size(14.dp), tint = c.onTertiaryContainer)
        Spacer(Modifier.width(5.dp))
        Text(task.why.ifBlank { impact.label }, style = MaterialTheme.typography.labelMedium, color = c.onTertiaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The "WHY IT MATTERS" part of the edit page. [impact] null = let Tickit work it out from the title. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhyPicker(title: String, impact: Impact?, onImpact: (Impact?) -> Unit, why: String, onWhy: (String) -> Unit) {
    val guess = remember(title) { Importance.guess(title) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = impact == null, onClick = { onImpact(null) }, label = { Text("Auto") }, leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp)) })
            Impact.entries.forEach { i ->
                FilterChip(selected = impact == i, onClick = { onImpact(i) }, label = { Text(i.label) }, leadingIcon = { Icon(i.icon, null, Modifier.size(16.dp)) })
            }
        }
        if (impact == null && title.isNotBlank()) Text(
            "Tickit's guess: ${guess.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = why, onValueChange = { onWhy(it.take(80)) }, singleLine = true,
            placeholder = { Text("Say why (optional)") },
            supportingText = { Text("Shown on both phones, e.g. Water is getting into the wall") },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small,
        )
    }
}
