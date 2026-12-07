package com.tickit.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.tickit.app.data.Priority
import com.tickit.app.data.Task
import com.tickit.app.data.TaskList
import com.tickit.app.logic.CalendarHelper
import com.tickit.app.logic.Clashes
import com.tickit.app.logic.Format
import com.tickit.app.ui.theme.ListColors
import com.tickit.app.ui.theme.SectionLabel
import com.tickit.app.ui.theme.color
import java.util.Calendar
import java.util.TimeZone

private val reminderOptions = listOf<Int?>(null, 0, 15, 60, 1440)
private val durationOptions = listOf(15, 30, 60, 120, 240)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    existing: Task?,
    lists: List<TaskList>,
    defaultListId: String,
    allTasks: List<Task>,
    onDismiss: () -> Unit,
    onSave: (Task) -> Unit,
    onDelete: (Task) -> Unit,
) {
    val context = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dark = isSystemInDarkTheme()

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var priority by remember { mutableStateOf(existing?.priority ?: Priority.SOON) }
    var dueAt by remember { mutableStateOf(existing?.dueAt) }
    var remindBefore by remember { mutableStateOf<Int?>(if (existing != null) existing.remindBeforeMinutes else 0) }
    var duration by remember { mutableIntStateOf(existing?.durationMinutes ?: 30) }
    var listId by remember { mutableStateOf(existing?.listId ?: defaultListId) }
    var addToCalendar by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    val draft = (existing ?: Task(listId = listId, title = "")).copy(
        title = title.trim(), notes = notes.trim(), priority = priority, dueAt = dueAt,
        remindBeforeMinutes = remindBefore, durationMinutes = duration, listId = listId,
    )
    val clashes = remember(dueAt, duration, remindBefore, allTasks) { Clashes.clashesWith(draft, allTasks) }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (existing == null) runCatching { focus.requestFocus() } }

    fun save() {
        if (title.isBlank()) return
        val saved = draft.copy(lastCheckedAt = System.currentTimeMillis(), snoozedUntil = null)
        onSave(saved)
        if (addToCalendar && saved.dueAt != null) CalendarHelper.addToCalendar(context, saved)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(if (existing == null) "New task" else "Edit task", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(
                value = title, onValueChange = { title = it },
                placeholder = { Text("What needs doing?") },
                textStyle = MaterialTheme.typography.titleMedium,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                shape = MaterialTheme.shapes.small,
            )

            // Priority picker: 2 x 2 grid of big, easy-to-hit cards.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("HOW SOON?")
                Priority.entries.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { p ->
                            val c = p.color(dark)
                            val sel = p == priority
                            Surface(
                                onClick = { priority = p },
                                shape = MaterialTheme.shapes.small,
                                color = if (sel) c.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.weight(1f).border(2.dp, if (sel) c else androidx.compose.ui.graphics.Color.Transparent, MaterialTheme.shapes.small),
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
                                        Spacer(Modifier.width(8.dp))
                                        Text(p.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    Text(p.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // When
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("WHEN?")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickTimes().forEach { (label, t) ->
                        FilterChip(selected = dueAt == t, onClick = { dueAt = t }, label = { Text(label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(dueAt?.let { Format.date(it).substringBeforeLast(' ') } ?: "Pick date")
                    }
                    OutlinedButton(onClick = { if (dueAt == null) dueAt = defaultTime(); pickTime = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(dueAt?.let { Format.time(it) } ?: "Pick time")
                    }
                    if (dueAt != null) {
                        IconButton(onClick = { dueAt = null }) { Icon(Icons.Rounded.Close, "Clear date") }
                    }
                }
            }

            AnimatedVisibility(dueAt != null) {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Label("REMIND ME")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            reminderOptions.forEach { m ->
                                FilterChip(
                                    selected = remindBefore == m, onClick = { remindBefore = m },
                                    label = { Text(Format.reminderLabel(m)) },
                                    leadingIcon = if (remindBefore == m) { { Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(16.dp)) } } else null,
                                )
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Label("HOW LONG WILL IT TAKE?")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            durationOptions.forEach { m ->
                                FilterChip(selected = duration == m, onClick = { duration = m }, label = { Text(Format.durationLabel(m)) })
                            }
                        }
                    }

                    if (clashes.isNotEmpty()) {
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.errorContainer) {
                            Row(Modifier.fillMaxWidth().padding(12.dp)) {
                                Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("This clashes with:", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    clashes.take(3).forEach {
                                        Text("• ${it.title} (${Format.whenLabel(it.dueAt!!)})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                    Text("You can still save it, or pick another time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            }
                        }
                    }

                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer, onClick = { addToCalendar = !addToCalendar }) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Event, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Also save to my calendar", style = MaterialTheme.typography.titleSmall)
                                Text("Opens Samsung / Google Calendar after saving", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = addToCalendar, onCheckedChange = { addToCalendar = it })
                        }
                    }
                }
            }

            if (lists.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label("LIST")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        lists.forEach { l ->
                            FilterChip(
                                selected = listId == l.id, onClick = { listId = l.id }, label = { Text(l.name) },
                                leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(ListColors[l.colorIndex % ListColors.size])) },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes, onValueChange = { notes = it },
                placeholder = { Text("Notes (optional)") },
                leadingIcon = { Icon(Icons.Rounded.Notes, null) },
                modifier = Modifier.fillMaxWidth(), minLines = 2,
                shape = MaterialTheme.shapes.small,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (existing != null) {
                    IconButton(onClick = { onDelete(existing) }) { Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
                    if (existing.dueAt != null) {
                        IconButton(onClick = { CalendarHelper.addToCalendar(context, draft) }) { Icon(Icons.Rounded.Event, "Add to calendar") }
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(onClick = ::save, enabled = title.isNotBlank(), contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)) {
                    Text(if (existing == null) "Add task" else "Save")
                }
            }
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = toUtcMidnight(dueAt ?: System.currentTimeMillis()))
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dueAt = combine(it, dueAt ?: defaultTime()) }
                    pickDate = false
                    pickTime = true
                }) { Text("Next") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
    if (pickTime) {
        val c = Calendar.getInstance().apply { timeInMillis = dueAt ?: defaultTime() }
        val state = rememberTimePickerState(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Pick a time") },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    dueAt = Calendar.getInstance().apply {
                        timeInMillis = dueAt ?: System.currentTimeMillis()
                        set(Calendar.HOUR_OF_DAY, state.hour); set(Calendar.MINUTE, state.minute)
                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    pickTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun at(daysFromNow: Int, hour: Int): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, daysFromNow)
    set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun defaultTime(): Long {
    // Next whole hour.
    return Calendar.getInstance().apply {
        add(Calendar.HOUR_OF_DAY, 1); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun quickTimes(): List<Pair<String, Long>> {
    val now = System.currentTimeMillis()
    val out = mutableListOf("In 1 hour" to defaultTime())
    val tonight = at(0, 19)
    if (tonight > now + 30 * 60_000L) out += "Tonight" to tonight
    out += "Tomorrow 9am" to at(1, 9)
    // Next Monday 9am
    val c = Calendar.getInstance()
    val daysToMonday = ((Calendar.MONDAY - c.get(Calendar.DAY_OF_WEEK) + 7) % 7).let { if (it == 0) 7 else it }
    out += "Next week" to at(daysToMonday, 9)
    return out
}

/** The date picker works in UTC midnights. */
private fun toUtcMidnight(local: Long): Long {
    val l = Calendar.getInstance().apply { timeInMillis = local }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear(); set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun combine(utcDate: Long, timeSource: Long): Long {
    val d = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDate }
    val t = Calendar.getInstance().apply { timeInMillis = timeSource }
    return Calendar.getInstance().apply {
        clear()
        set(d.get(Calendar.YEAR), d.get(Calendar.MONTH), d.get(Calendar.DAY_OF_MONTH), t.get(Calendar.HOUR_OF_DAY), t.get(Calendar.MINUTE))
    }.timeInMillis
}
