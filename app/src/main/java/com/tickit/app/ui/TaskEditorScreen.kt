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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.draw.scale
import com.tickit.app.data.TodoData
import com.tickit.app.logic.IconGuess
import com.tickit.app.data.Priority
import com.tickit.app.data.Repeat
import com.tickit.app.data.Task
import com.tickit.app.data.TaskList
import com.tickit.app.logic.CalendarHelper
import com.tickit.app.logic.Clashes
import com.tickit.app.logic.Format
import com.tickit.app.ui.theme.ListColors
import com.tickit.app.ui.theme.listColor
import com.tickit.app.ui.theme.SectionLabel
import com.tickit.app.ui.theme.color
import java.util.Calendar
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.TimeZone

private val reminderOptions = listOf<Int?>(null, 0, 15, 60, 1440)
private val durationOptions = listOf(15, 30, 60, 120, 240)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    existing: Task?,
    initialTitle: String,
    initialRepeat: Repeat,
    lists: List<TaskList>,
    defaultListId: String,
    allTasks: List<Task>,
    onClose: () -> Unit,
    onSave: (Task) -> Unit,
    onDelete: (Task) -> Unit,
    calendar: com.tickit.app.calendar.CalendarSync? = null,
    /** Something else wants to open: leave, asking about unsaved changes first. */
    leaveNow: Boolean = false,
    onStay: () -> Unit = {},
    previewEvents: List<com.tickit.app.calendar.CalEvent> = emptyList(),
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()

    var title by rememberSaveable { mutableStateOf(existing?.title ?: initialTitle) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var priority by rememberSaveable { mutableStateOf(existing?.priority ?: Priority.SOON) }
    var dueAt by rememberSaveable { mutableStateOf(existing?.dueAt) }
    var remindBefore by rememberSaveable { mutableStateOf<Int?>(if (existing != null) existing.remindBeforeMinutes else 0) }
    var duration by rememberSaveable { mutableIntStateOf(existing?.durationMinutes ?: 30) }
    var listId by rememberSaveable { mutableStateOf(existing?.listId ?: defaultListId) }
    var repeat by rememberSaveable { mutableStateOf(existing?.repeat ?: initialRepeat) }
    var icon by rememberSaveable { mutableStateOf(existing?.icon) } // null = pick from the title
    val steps = remember { mutableStateListOf<com.tickit.app.data.Step>().apply { addAll(existing?.steps ?: emptyList()) } }
    var impact by rememberSaveable { mutableStateOf(existing?.impact) } // null = worked out from the title
    var why by rememberSaveable { mutableStateOf(existing?.why ?: "") }
    var newStep by rememberSaveable { mutableStateOf("") } // typed but not added yet
    var addToCalendar by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var askDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val base = remember { existing ?: Task(listId = defaultListId, title = "") }
    val draft = base.copy(
        title = title.trim(), notes = notes.trim(), priority = priority, dueAt = dueAt,
        remindBeforeMinutes = remindBefore, durationMinutes = duration, listId = listId, icon = icon, repeat = repeat, impact = impact, why = why.trim(),
        steps = steps.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() },
        // A snooze belongs to the old time; keep it only if the time hasn't changed.
        snoozedUntil = if (dueAt == base.dueAt && remindBefore == base.remindBeforeMinutes) base.snoozedUntil else null,
    ).let { d ->
        // Ticking every step doesn't tick the job, but a new open step re-opens a finished one.
        if (d.done && d.steps.any { !it.done } && d.steps != (existing?.steps ?: emptyList<com.tickit.app.data.Step>())) d.copy(done = false, doneAt = null, archived = false) else d
    }
    val clashes = remember(dueAt, duration, remindBefore, allTasks) { Clashes.clashesWith(draft, allTasks) }
    val changed = if (existing == null) title.isNotBlank() || notes.isNotBlank() || newStep.isNotBlank() || steps.isNotEmpty() else
        title.trim() != existing.title.trim() || notes.trim() != existing.notes.trim() || priority != existing.priority ||
            dueAt != existing.dueAt || remindBefore != existing.remindBeforeMinutes || duration != existing.durationMinutes ||
            listId != existing.listId || newStep.isNotBlank() || impact != existing.impact || why.trim() != existing.why || icon != existing.icon || repeat != existing.repeat || draft.steps != existing.steps

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (existing == null && initialTitle.isBlank()) runCatching { focus.requestFocus() } }

    val settings by com.tickit.app.data.AppSettings.state.collectAsStateWithLifecycle()
    val connected = settings.calendarId != null
    // What's already in the phone's calendar at that time.
    val events by produceState(previewEvents, dueAt, duration, connected) {
        val at = dueAt
        if (calendar != null) value = if (at == null || !connected) emptyList() else withContext(Dispatchers.IO) { calendar.clashes(at, duration) }
    }

    fun save() {
        if (title.isBlank()) return
        val typed = newStep.trim()
        val saved = draft.copy(lastCheckedAt = System.currentTimeMillis()).let {
            // A step still sitting in the box counts too, and re-opens a finished job like any new step.
            if (typed.isEmpty()) it else it.copy(
                steps = it.steps + com.tickit.app.data.Step(text = typed, addedLater = existing != null),
                done = false, doneAt = null, archived = false,
            )
        }
        onSave(saved)
        if (addToCalendar && !connected && saved.dueAt != null) CalendarHelper.addToCalendar(context, saved)
    }

    fun back() {
        if (changed) askDiscard = true else onClose()
    }
    BackHandler { back() }
    LaunchedEffect(leaveNow) { if (leaveNow) back() }

    Backdrop {
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New task" else "Edit task") },
                navigationIcon = { IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    if (existing != null) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = ::save, enabled = title.isNotBlank()) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Save")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Button(
                    onClick = ::save, enabled = title.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 10.dp).height(54.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(8.dp))
                    Text(if (existing == null) "Add task" else "Save changes", style = MaterialTheme.typography.titleMedium)
                }
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SymbolBubble(icon ?: IconGuess.guess(title), size = 52.dp)
                Spacer(Modifier.width(12.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                placeholder = { Text("What needs doing?") },
                textStyle = MaterialTheme.typography.titleMedium,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.weight(1f).focusRequester(focus),
                shape = MaterialTheme.shapes.small,
            )
            }

            // Steps: for jobs that turn out bigger than they looked.
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(if (steps.isEmpty()) "STEPS" else "STEPS · ${steps.count { it.done }}/${steps.size} DONE")
                EditorSteps(steps, priority.color(dark), editing = existing != null, newStep = newStep, onNewStep = { newStep = it })
            }

            // Symbol picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("SYMBOL")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        SymbolChoice("Auto", Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.primary, icon == null) { icon = null }
                    }
                    items(Symbols.all) { s ->
                        SymbolChoice(s.label, s.icon, s.color, icon == s.key) { icon = s.key }
                    }
                }
            }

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

            // Routine jobs have their own place, so only one-off jobs are weighed up against each other.
            AnimatedVisibility(repeat == Repeat.NONE) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label("WHY IT MATTERS")
                    WhyPicker(title, impact, { impact = it }, why, { why = it })
                }
            }

            // Repeat
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("REPEAT")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Repeat.entries.forEach { r ->
                        FilterChip(
                            selected = repeat == r, onClick = { repeat = r }, label = { Text(r.label) },
                            leadingIcon = if (repeat == r && r != Repeat.NONE) { { Icon(Icons.Rounded.Autorenew, null, Modifier.size(16.dp)) } } else null,
                        )
                    }
                }
                if (repeat != Repeat.NONE) {
                    Text("${repeat.resetsText}, so you can tick it again.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // When
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("WHEN?")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    remember { quickTimes() }.forEach { (label, t) ->
                        FilterChip(selected = dueAt == t, onClick = { dueAt = t }, label = { Text(label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(dueAt?.let { Format.date(it).substringBeforeLast(' ') } ?: "Pick date")
                    }
                    OutlinedButton(onClick = { pickTime = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(dueAt?.let { Format.time(it) } ?: "Pick time")
                    }
                    if (dueAt != null) {
                        IconButton(onClick = { dueAt = null }) { Icon(Icons.Rounded.Close, "Clear date") }
                    }
                }
            }

            if (dueAt != null && dueAt != existing?.dueAt && dueAt!! < System.currentTimeMillis()) {
                Text("That time has already passed, so it will show as overdue.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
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

                    if (clashes.isNotEmpty() || events.isNotEmpty()) {
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.errorContainer) {
                            Row(Modifier.fillMaxWidth().padding(12.dp)) {
                                Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("This clashes with:", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    clashes.take(3).forEach {
                                        Text("• ${it.title} (${Format.whenLabel(it.dueAt!!)})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                    events.take(3).forEach {
                                        Text("• ${it.title} (in your calendar, ${Format.time(it.begin)})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                    Text("You can still save it, or pick another time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            }
                        }
                    }

                    if (connected) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.EventAvailable, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Goes into your calendar (${settings.calendarName}) when you save", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer, onClick = { addToCalendar = !addToCalendar }) {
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

            if (lists.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label("LIST")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = listId == TodoData.MAIN_LIST_ID, onClick = { listId = TodoData.MAIN_LIST_ID }, label = { Text("No list") })
                        lists.forEach { l ->
                            FilterChip(
                                selected = listId == l.id, onClick = { listId = l.id }, label = { Text(l.name) },
                                leadingIcon = { Icon(Symbols.of(l.icon).icon, null, Modifier.size(16.dp), tint = listColor(l)) },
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

        }
    }
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false; onStay() },
            title = { Text("Save your changes?") },
            confirmButton = { Button(onClick = { askDiscard = false; save() }, enabled = title.isNotBlank()) { Text("Save") } },
            dismissButton = { TextButton(onClick = { askDiscard = false; onClose() }) { Text("Don't save") } },
        )
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${existing.title}\"?") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(existing) }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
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
                        timeInMillis = dueAt ?: defaultTime()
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
private fun SymbolChoice(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: androidx.compose.ui.graphics.Color, selected: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (selected) 1.12f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "sym")
    Column(
        Modifier.width(64.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(44.dp).scale(scale).clip(CircleShape).background(if (selected) color else color.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = if (selected) androidx.compose.ui.graphics.Color.White else color, modifier = Modifier.size(22.dp)) }
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant)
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
    val out = mutableListOf("In 1 hour" to (now / 60_000L + 60) * 60_000L)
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
