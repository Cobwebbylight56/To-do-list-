package com.tickit.app.ui

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tickit.app.calendar.CalendarSync
import com.tickit.app.calendar.PhoneCalendar
import com.tickit.app.data.AppSettings
import com.tickit.app.data.Pushy
import com.tickit.app.logic.Format
import com.tickit.app.notify.Notifications
import com.tickit.app.ui.theme.SectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---- Permissions -----------------------------------------------------------------------------

/** Whether reminders can appear, and appear on time. Checked again each time the app comes back. */
data class ReminderAccess(val canShow: Boolean = true, val onTime: Boolean = true) {
    val ok get() = canShow && onTime
}

private fun readAccess(c: Context) = ReminderAccess(
    canShow = NotificationManagerCompat.from(c).areNotificationsEnabled(),
    onTime = Build.VERSION.SDK_INT < 31 || (c.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true),
)

@Composable
fun rememberReminderAccess(): State<ReminderAccess> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(ReminderAccess()) }
    LifecycleResumeEffect(Unit) {
        state.value = runCatching { readAccess(context) }.getOrDefault(ReminderAccess())
        onPauseOrDispose { }
    }
    return state
}

/** Opens whichever settings page is needed to let reminders through. */
fun fixReminderAccess(context: Context, access: ReminderAccess) {
    val intent = if (!access.canShow) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    else if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
    else return
    runCatching { context.startActivity(intent) }
}

// ---- Choosing a calendar ---------------------------------------------------------------------

class CalendarConnector(val start: () -> Unit)

/** Asks for permission, then which calendar. [onResult] is true once connected. */
@Composable
fun rememberCalendarConnector(calendar: CalendarSync?, onResult: (Boolean) -> Unit = {}): CalendarConnector {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choices by remember { mutableStateOf<List<PhoneCalendar>?>(null) }
    val result by rememberUpdatedState(onResult)

    fun choose() {
        scope.launch {
            val found = withContext(Dispatchers.IO) { calendar?.calendars().orEmpty() }
            if (found.isEmpty()) {
                Toast.makeText(context, "No calendar found. Open your calendar app once, then try again.", Toast.LENGTH_LONG).show()
                result(false)
            } else choices = found
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (calendar?.allowed() == true) choose() else {
            Toast.makeText(context, "No problem. You can turn this on in Settings.", Toast.LENGTH_LONG).show()
            result(false)
        }
    }
    choices?.let { list ->
        val current = AppSettings.state.value.calendarId
        CalendarPicker(list, list.firstOrNull { it.id == current } ?: list.first(), onDismiss = { choices = null; result(false) }) {
            choices = null
            calendar?.connect(it)
            result(true)
        }
    }
    return remember(calendar) {
        CalendarConnector { if (calendar?.allowed() == true) choose() else ask.launch(CalendarSync.permissions) }
    }
}

@Composable
private fun CalendarPicker(list: List<PhoneCalendar>, initial: PhoneCalendar, onDismiss: () -> Unit, onPick: (PhoneCalendar) -> Unit) {
    var picked by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Which calendar?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                list.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = c == picked, role = Role.RadioButton) { picked = c }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = c == picked, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(c.name, style = MaterialTheme.typography.titleSmall)
                            if (c.account.isNotBlank() && c.account != c.name) Text(c.account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onPick(picked) }) { Text("Use this one") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- Pieces shared by setup and settings -----------------------------------------------------

private val Pushy.icon: ImageVector
    get() = when (this) {
        Pushy.GENTLE -> Icons.Rounded.Notifications
        Pushy.FIRM -> Icons.Rounded.NotificationsActive
        Pushy.RELENTLESS -> Icons.Rounded.Alarm
    }

@Composable
fun PushyChoices(selected: Pushy, onSelect: (Pushy) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Pushy.entries.forEach { p ->
            val sel = p == selected
            val c = MaterialTheme.colorScheme
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (sel) c.primaryContainer else c.surface,
                modifier = Modifier.fillMaxWidth().border(2.dp, if (sel) c.primary else c.outlineVariant, MaterialTheme.shapes.medium),
            ) {
                Row(
                    Modifier.selectable(selected = sel, role = Role.RadioButton) { onSelect(p) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val on = if (sel) c.onPrimaryContainer else c.onSurface
                    Icon(p.icon, null, tint = if (sel) on else c.onSurfaceVariant)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = on)
                        Text(p.blurb, style = MaterialTheme.typography.bodyMedium, color = if (sel) on else c.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    RadioButton(selected = sel, onClick = null)
                }
            }
        }
    }
}

private fun clock(minutes: Int): String = Format.time(
    java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, minutes / 60); set(java.util.Calendar.MINUTE, minutes % 60) }.timeInMillis,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuietHoursRow() {
    val context = LocalContext.current
    val s by AppSettings.state.collectAsStateWithLifecycle()
    var editing by remember { mutableIntStateOf(0) } // 1 = from, 2 = to
    Column {
        SettingRow(
            Icons.Rounded.Bedtime, "Quiet hours",
            if (s.quietOn) "No repeat reminders ${clock(s.quietFrom)} to ${clock(s.quietTo)}" else "Off: repeats can come at night",
            onClick = { AppSettings.update(context) { it.copy(quietOn = !it.quietOn) } },
        ) { Switch(checked = s.quietOn, onCheckedChange = { on -> AppSettings.update(context) { it.copy(quietOn = on) } }) }
        if (s.quietOn) {
            Row(Modifier.padding(start = 54.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { editing = 1 }) { Text("From ${clock(s.quietFrom)}") }
                OutlinedButton(onClick = { editing = 2 }) { Text("To ${clock(s.quietTo)}") }
            }
        }
    }
    if (editing != 0) {
        val start = if (editing == 1) s.quietFrom else s.quietTo
        val time = rememberTimePickerState(start / 60, start % 60, is24Hour = false)
        AlertDialog(
            onDismissRequest = { editing = 0 },
            title = { Text(if (editing == 1) "Quiet from" else "Quiet until") },
            text = { TimePicker(time) },
            confirmButton = {
                TextButton(onClick = {
                    val m = time.hour * 60 + time.minute
                    val from = editing == 1
                    AppSettings.update(context) { if (from) it.copy(quietFrom = m) else it.copy(quietTo = m) }
                    editing = 0
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { editing = 0 }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector, title: String, detail: String, onClick: (() -> Unit)? = null,
    warn: Boolean = false, trailing: @Composable (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        }
    }
    if (onClick != null) Surface(onClick = onClick, color = Color.Transparent, content = content) else content()
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) { Column(content = content) }
    }
}

// ---- Settings page ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: TodoViewModel, onBack: () -> Unit, onOpenSync: () -> Unit, onRunSetup: () -> Unit) {
    val context = LocalContext.current
    val s by AppSettings.state.collectAsStateWithLifecycle()
    val access by rememberReminderAccess()
    val partner by com.tickit.app.sync.PairStore.partner.collectAsStateWithLifecycle()
    val connector = rememberCalendarConnector(vm.calendar)
    var pickLevel by rememberSaveable { mutableStateOf(false) }
    var themeDialog by rememberSaveable { mutableStateOf(false) }
    val connected = s.calendarId != null

    Backdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Settings") },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { pad ->
            Column(
                Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Group("REMINDERS") {
                    if (!access.ok) SettingRow(
                        Icons.Rounded.NotificationsOff, if (access.canShow) "Reminders may be late" else "Reminders are blocked", "Tap to fix this",
                        onClick = { fixReminderAccess(context, access) }, warn = true,
                    )
                    SettingRow(s.pushy.icon, "How pushy: ${s.pushy.label}", s.pushy.blurb, onClick = { pickLevel = true })
                    QuietHoursRow()
                    SettingRow(Icons.Rounded.PlayArrow, "Try it", "Shows what an overdue reminder looks and sounds like", onClick = { Notifications.showTest(context, s.pushy) })
                }
                Group("CALENDAR") {
                    SettingRow(
                        Icons.Rounded.Event, if (connected) "Connected to ${s.calendarName}" else "Connect my calendar",
                        if (connected) "Tasks with a date go in by themselves. Move one there and it moves here too."
                        else "Put tasks with a date in your Samsung or Google calendar",
                        onClick = { if (connected) vm.calendar?.disconnect() else connector.start() },
                    ) { Switch(checked = connected, onCheckedChange = { if (it) connector.start() else vm.calendar?.disconnect() }) }
                    if (connected) SettingRow(Icons.Rounded.EditCalendar, "Use a different calendar", "Moves Tickit's events across", onClick = connector.start)
                }
                Group("OTHER PHONE") {
                    SettingRow(
                        Icons.Rounded.PhoneAndroid, partner?.let { "Paired with ${it.name}" } ?: "Pair with another phone",
                        if (partner != null) "Sync status, sync now and unpair" else "Keep two phones on the same list",
                        onClick = onOpenSync,
                    )
                }
                Group("LOOK") {
                    SettingRow(Icons.Rounded.Palette, "Colours and dark mode", "Pick a theme", onClick = { themeDialog = true })
                }
                Group("ABOUT") {
                    SettingRow(Icons.Rounded.Refresh, "Run setup again", "Go through the first questions again", onClick = onRunSetup)
                    SettingRow(Icons.Rounded.Info, "Tickit", "Version ${com.tickit.app.BuildConfig.VERSION_NAME}")
                }
            }
        }
    }
    if (themeDialog) ThemePicker(onDismiss = { themeDialog = false })
    if (pickLevel) AlertDialog(
        onDismissRequest = { pickLevel = false },
        title = { Text("How pushy should Tickit be?") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { PushyChoices(s.pushy) { p -> AppSettings.update(context) { it.copy(pushy = p) } } } },
        confirmButton = { TextButton(onClick = { pickLevel = false }) { Text("Done") } },
    )
}

// ---- First-launch setup ----------------------------------------------------------------------

private enum class SetupStep { PUSHY, REMINDERS, CALENDAR, DONE }

/** The questions asked the first time Tickit opens (and once after updating to 2.2). */
@Composable
fun SetupScreen(vm: TodoViewModel, onDone: () -> Unit, previewStep: Int = 0) {
    val context = LocalContext.current
    val s by AppSettings.state.collectAsStateWithLifecycle()
    val access by rememberReminderAccess()
    val isNew = remember { vm.repo.data.value.tasks.isEmpty() }
    // No need to ask for reminders if they're already allowed.
    val steps = remember {
        val needsAsking = runCatching { !readAccess(context).ok }.getOrDefault(true)
        SetupStep.entries.filter { it != SetupStep.REMINDERS || needsAsking }
    }
    var at by rememberSaveable { mutableIntStateOf(previewStep) }
    // Firm is suggested the first time; running setup again starts from the current choice.
    var level by rememberSaveable { mutableStateOf(if (s.setupDone) s.pushy else Pushy.FIRM) }
    fun next() { at = (at + 1).coerceAtMost(steps.lastIndex) }
    fun finish() { AppSettings.update(context) { it.copy(setupDone = true) }; onDone() }

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) fixReminderAccess(context, ReminderAccess(canShow = false))
    }
    val connector = rememberCalendarConnector(vm.calendar) { ok -> if (ok) next() }
    BackHandler(enabled = at > 0) { at-- }

    val step = steps[at.coerceIn(0, steps.lastIndex)]
    Backdrop {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Step ${at + 1} of ${steps.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (step != SetupStep.DONE) TextButton(onClick = ::next) { Text("Skip") }
            }
            LinearProgressIndicator(
                progress = { (at + 1f) / steps.size }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {},
            )
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (step) {
                    SetupStep.PUSHY -> {
                        SetupTitle(if (isNew || s.setupDone) null else "New in Tickit", "How pushy should Tickit be?", "For when something hasn't been done.")
                        PushyChoices(level) { level = it }
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) { QuietHoursRow() }
                    }
                    SetupStep.REMINDERS -> {
                        SetupTitle(null, "Let Tickit remind you", "Without this, Tickit can't remind you about anything.")
                        BigSymbol(if (access.ok) Icons.Rounded.CheckCircle else Icons.Rounded.NotificationsActive)
                    }
                    SetupStep.CALENDAR -> {
                        SetupTitle(null, "Put tasks in your calendar?", "Tasks with a date show up in your Samsung or Google calendar. Move one there and it moves here too.")
                        BigSymbol(if (s.calendarId != null) Icons.Rounded.EventAvailable else Icons.Rounded.Event)
                        Text("Tickit will also warn you when a task clashes with something already in your calendar.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SetupStep.DONE -> {
                        SetupTitle(null, "All set", "You can change any of this in Settings (the cog at the top).")
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                            Column {
                                SettingRow(s.pushy.icon, "How pushy: ${s.pushy.label}", s.pushy.blurb)
                                SettingRow(Icons.Rounded.Bedtime, "Quiet hours", if (s.quietOn) "${clock(s.quietFrom)} to ${clock(s.quietTo)}" else "Off")
                                SettingRow(Icons.Rounded.Notifications, "Reminders", if (access.canShow) "Allowed" else "Blocked: Tickit can't remind you", warn = !access.canShow)
                                SettingRow(Icons.Rounded.Event, "Calendar", if (s.calendarId != null) s.calendarName else "Not connected")
                            }
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val asking = step == SetupStep.CALENDAR && s.calendarId == null || step == SetupStep.REMINDERS && !access.ok
                Button(
                    onClick = {
                        when (step) {
                            SetupStep.PUSHY -> { AppSettings.update(context) { it.copy(pushy = level) }; next() }
                            SetupStep.REMINDERS -> when {
                                access.ok -> next()
                                !access.canShow && Build.VERSION.SDK_INT >= 33 -> askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else -> fixReminderAccess(context, access)
                            }
                            SetupStep.CALENDAR -> if (s.calendarId != null) next() else connector.start()
                            SetupStep.DONE -> finish()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(54.dp), shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        when {
                            step == SetupStep.DONE -> "Start using Tickit"
                            !asking -> "Next"
                            step == SetupStep.REMINDERS -> "Allow reminders"
                            else -> "Connect calendar"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (asking) TextButton(onClick = ::next, modifier = Modifier.fillMaxWidth()) { Text("Not now") }
            }
        }
    }
}

@Composable
private fun SetupTitle(over: String?, title: String, text: String) {
    Column {
        if (over != null) Text(over.uppercase(), style = SectionLabel, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BigSymbol(icon: ImageVector) {
    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
        Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(32.dp).size(72.dp))
        }
    }
}

// ---- Today's calendar on the home page ---------------------------------------------------------

@Composable
fun TodayCalendarCard(events: List<com.tickit.app.calendar.CalEvent>, onOpen: (com.tickit.app.calendar.CalEvent) -> Unit) {
    val shown = remember(events) { events.sortedBy { !it.allDay } }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 10.dp)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Event, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Today's calendar", style = MaterialTheme.typography.titleSmall)
            }
            shown.take(3).forEach { e ->
                Surface(onClick = { onOpen(e) }, color = Color.Transparent) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (e.allDay) "All day" else Format.time(e.begin), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(76.dp))
                        Surface(color = Color(e.color or (0xFF shl 24)), shape = MaterialTheme.shapes.small, modifier = Modifier.width(4.dp).height(26.dp)) { }
                        Spacer(Modifier.width(12.dp))
                        Text(e.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (shown.size > 3) Text("+${shown.size - 3} more", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 4.dp))
        }
    }
}
