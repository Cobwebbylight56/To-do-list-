package com.tickit.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tickit.app.data.Repeat
import com.tickit.app.data.Task
import com.tickit.app.data.TodoData
import com.tickit.app.logic.Repeats
import com.tickit.app.ui.theme.LocalReduceMotion
import com.tickit.app.ui.theme.SectionLabel
import com.tickit.app.ui.theme.listColor

/** Numbers behind the Progress page, worked out from the saved tasks. */
data class ProgressStats(
    val tickedThisWeek: Int,
    val openThisWeek: Int,
    /** Ticked per day, Monday first. */
    val perDay: List<Int>,
    val todayIndex: Int,
) {
    companion object {
        fun of(data: TodoData, now: Long): ProgressStats {
            val start = Repeats.periodStart(Repeat.WEEKLY, now)
            // Includes earlier ticks of repeating jobs, so yesterday's everyday jobs still count.
            val ticked = data.liveTasks.flatMap { t -> (t.pastDone + listOfNotNull(t.doneAt.takeIf { t.done })).filter { it >= start } }
            // Days from Monday, done by calendar so clock changes don't shift a bar.
            val cal = java.util.Calendar.getInstance()
            fun dayIndex(t: Long): Int { cal.timeInMillis = t; return (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 }
            val perDay = MutableList(7) { 0 }
            ticked.forEach { perDay[dayIndex(it)]++ }
            val open = data.currentTasks.count { !it.done }
            return ProgressStats(ticked.size, open, perDay, dayIndex(now))
        }
    }
}

@Composable
fun ProgressPage(
    data: TodoData,
    now: Long,
    contentPadding: PaddingValues,
    onOpenView: (String) -> Unit,
    onOpenTask: (Task) -> Unit,
) {
    val stats = remember(data, now) { ProgressStats.of(data, now) }
    val current = data.currentTasks
    val daily = remember(current) { tasksFor(TodoViewModel.DAILY, current) }
    val weekly = remember(current) { tasksFor(TodoViewModel.WEEKLY, current) }
    val monthly = remember(current) { tasksFor(TodoViewModel.MONTHLY, current) }
    val lists = remember(data) { data.visibleLists.filter { it.id != TodoData.MAIN_LIST_ID } }
    val listRows = remember(lists, current) { lists.map { it to tasksFor(it.id, current) }.filter { it.second.isNotEmpty() } }
    val jobs = remember(current) {
        current.filter { !it.done && it.steps.isNotEmpty() }.sortedByDescending { it.openSteps }
    }
    val nothing = stats.tickedThisWeek == 0 && current.isEmpty()

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "ring") { WeekRingCard(stats) }
        if (nothing) {
            item(key = "empty") {
                Text("Tick something off and your progress shows up here.", style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
        }
        item(key = "days") { DaysCard(stats) }
        item(key = "periods-h") { Heading("REGULAR JOBS") }
        item(key = "daily") {
            BarRow("Every day jobs", DailyColor, daily.count { it.done }, daily.size, "ticked", onClick = { onOpenView(TodoViewModel.DAILY) })
        }
        item(key = "weekly") {
            BarRow("Weekly jobs", WeeklyColor, weekly.count { it.done }, weekly.size, "ticked", onClick = { onOpenView(TodoViewModel.WEEKLY) })
        }
        item(key = "monthly") {
            BarRow("Monthly jobs", MonthlyColor, monthly.count { it.done }, monthly.size, "ticked", onClick = { onOpenView(TodoViewModel.MONTHLY) })
        }
        if (listRows.isNotEmpty()) {
            item(key = "lists-h") { Heading("YOUR LISTS") }
            listRows.forEach { (l, tasks) ->
                item(key = "list-" + l.id) {
                    BarRow(l.name, listColor(l), tasks.count { it.done }, tasks.size, "done", onClick = { onOpenView(l.id) })
                }
            }
        }
        if (jobs.isNotEmpty()) {
            item(key = "jobs-h") { Heading("JOBS WITH STEPS") }
            jobs.forEach { t ->
                item(key = "job-" + t.id) {
                    BarRow(t.title, MaterialTheme.colorScheme.tertiary, t.stepsDone, t.steps.size, "steps", onClick = { onOpenTask(t) },
                        icon = Symbols.of(com.tickit.app.logic.IconGuess.iconFor(t)))
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
}

/** "This week so far": a big ring that fills as you tick things off. */
@Composable
private fun WeekRingCard(stats: ProgressStats) {
    val total = stats.tickedThisWeek + stats.openThisWeek
    val target = if (total == 0) 0f else stats.tickedThisWeek.toFloat() / total
    val sweep by animateFloatAsState(target, tween(900), label = "ring")
    val ring = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 14.dp.toPx()
                    val inset = w / 2
                    val sz = Size(size.width - w, size.height - w)
                    drawArc(track, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
                    drawArc(ring, -90f, 360f * sweep, false, Offset(inset, inset), sz, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CountingText(stats.tickedThisWeek, MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), MaterialTheme.colorScheme.onSurface)
                    Text("ticked", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text("This week so far", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Since Monday", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Text(
                    when {
                        total == 0 -> "Nothing on your lists"
                        stats.openThisWeek == 0 -> "Everything's ticked off! 🎉"
                        else -> "${stats.openThisWeek} still to do"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** "Ticked each day": seven bars, Monday to Sunday. */
@Composable
private fun DaysCard(stats: ProgressStats) {
    val max = (stats.perDay.maxOrNull() ?: 0).coerceAtLeast(1)
    val labels = listOf("M", "T", "W", "T", "F", "S", "S")
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Insights, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Ticked each day", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                stats.perDay.forEachIndexed { i, n ->
                    val today = i == stats.todayIndex
                    val future = i > stats.todayIndex
                    val h by animateFloatAsState(n.toFloat() / max, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow), label = "bar$i")
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(if (n > 0) "$n" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            Modifier.padding(top = 2.dp).width(22.dp).height((76f * h).dp.coerceAtLeast(4.dp))
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        today -> MaterialTheme.colorScheme.primary
                                        future -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    },
                                ),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            labels[i], style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (today) FontWeight.Bold else null,
                            color = if (today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Weekly and monthly jobs only count since they last started again.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A row with a name, a progress bar and "3 of 5 ticked". */
@Composable
private fun BarRow(name: String, color: Color, done: Int, total: Int, word: String, onClick: () -> Unit, icon: Symbol? = null) {
    val progress by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, spring(stiffness = Spring.StiffnessLow), label = "row")
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon.icon, null, tint = icon.color, modifier = Modifier.size(18.dp))
                } else {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(color))
                }
                Spacer(Modifier.width(10.dp))
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    when {
                        total == 0 -> "Nothing yet"
                        done == total && word != "steps" -> "All done ✓"
                        else -> "$done of $total $word"
                    },
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress }, color = color, trackColor = color.copy(alpha = 0.18f),
                strokeCap = StrokeCap.Round, drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().height(8.dp),
            )
        }
    }
}
