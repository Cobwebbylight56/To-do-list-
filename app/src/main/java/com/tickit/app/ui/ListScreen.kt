package com.tickit.app.ui

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tickit.app.data.Priority
import com.tickit.app.data.Repeat
import com.tickit.app.logic.Format
import com.tickit.app.logic.Repeats
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import com.tickit.app.data.Task
import com.tickit.app.data.TaskList
import com.tickit.app.data.TodoData
import com.tickit.app.logic.CalendarHelper
import com.tickit.app.logic.Clashes
import com.tickit.app.ui.theme.ListColors
import com.tickit.app.ui.theme.listColor
import com.tickit.app.ui.theme.deepenForWhite
import com.tickit.app.ui.theme.SectionLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Describes one of the boxes on the home page. */
data class ViewInfo(val key: String, val name: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val color: Color, val list: TaskList?, val repeat: Repeat)

@Composable
fun viewInfo(key: String, data: TodoData): ViewInfo = when (key) {
    TodoViewModel.DAILY -> ViewInfo(key, "Every day", Icons.Rounded.WbSunny, DailyColor, null, Repeat.DAILY)
    TodoViewModel.WEEKLY -> ViewInfo(key, "Weekly", Icons.Rounded.EventRepeat, WeeklyColor, null, Repeat.WEEKLY)
    TodoViewModel.MONTHLY -> ViewInfo(key, "Monthly", Icons.Rounded.CalendarMonth, MonthlyColor, null, Repeat.MONTHLY)
    TodoViewModel.ALL -> ViewInfo(key, "All tasks", Icons.Rounded.Star, MaterialTheme.colorScheme.primary, null, Repeat.NONE)
    else -> {
        val l = data.visibleLists.firstOrNull { it.id == key }
        if (l == null) ViewInfo(TodoViewModel.ALL, "All tasks", Icons.Rounded.Star, MaterialTheme.colorScheme.primary, null, Repeat.NONE)
        else ViewInfo(key, l.name, Symbols.of(l.icon).icon, listColor(l), l, Repeat.NONE)
    }
}

/** Which tasks belong in a box. */
fun tasksFor(key: String, tasks: List<Task>): List<Task> = when (key) {
    TodoViewModel.ALL -> tasks
    TodoViewModel.DAILY -> tasks.filter { it.repeat == Repeat.DAILY }
    TodoViewModel.WEEKLY -> tasks.filter { it.repeat == Repeat.WEEKLY }
    TodoViewModel.MONTHLY -> tasks.filter { it.repeat == Repeat.MONTHLY }
    else -> tasks.filter { it.listId == key }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(
    vm: TodoViewModel,
    onBack: () -> Unit,
    onEdit: (Task) -> Unit,
    onNew: (title: String, listId: String, repeat: Repeat) -> Unit,
) {
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val viewKey by vm.selectedView.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val info = viewInfo(viewKey, data)
    val showingAll = info.key == TodoViewModel.ALL || info.list == null
    val listNames = remember(data) { data.visibleLists.filter { it.id != TodoData.MAIN_LIST_ID }.associate { it.id to it.name } }
    val current = remember(data) { data.currentTasks }
    val shown = remember(current, info.key) { tasksFor(info.key, current) }
    val clashes = remember(current, now) { Clashes.findAll(current, now) }
    val clashingIds = remember(clashes) { clashes.flatMap { listOf(it.first.id, it.second.id) }.toSet() }
    val cleared = remember(data, info.key) {
        tasksFor(info.key, data.liveTasks.filter { it.archived }).sortedByDescending { it.doneAt ?: 0 }
    }

    var showCleared by rememberSaveable { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    // Overdue, due today or due tomorrow go to the top (UX Architect's rule).
    val comingUp = remember(shown, now) {
        shown.filter { com.tickit.app.logic.Attention.isComingUp(it, now) }
            .sortedWith(compareBy<Task>({ it.done }, { it.dueAt }))
    }
    val comingUpIds = remember(comingUp) { comingUp.map { it.id }.toSet() }
    val groups = remember(shown, comingUpIds) {
        shown.filter { it.id !in comingUpIds }
            .sortedWith(compareBy<Task>({ it.done }, { it.dueAt ?: Long.MAX_VALUE }, { it.createdAt }))
            .groupBy { it.priority }
    }
    var editList by remember { mutableStateOf(false) }
    var celebrating by remember { mutableStateOf(false) }

    fun buzz() {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    }

    // Ticked tasks stay (with a tick) until everything here is ticked. Then celebrate and clear
    // the one-off ones away. Weekly/monthly ones stay ticked until their reset day.
    val allDone = shown.isNotEmpty() && shown.all { it.done }
    val latestShown by rememberUpdatedState(shown)
    LaunchedEffect(allDone, info.key) {
        if (!allDone) { celebrating = false; return@LaunchedEffect }
        celebrating = true
        delay(2800)
        celebrating = false
        val ids = latestShown.filter { it.done && it.repeat == Repeat.NONE }.map { it.id }
        if (ids.isEmpty()) return@LaunchedEffect
        vm.repo.archive(ids)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Cleared ${ids.size} ticked task${if (ids.size == 1) "" else "s"}", "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.repo.unarchive(ids)
        }
    }

    val jobs = rememberJobUi(vm, snackbar, scope, ::buzz)

    fun toggle(t: Task) {
        if (jobs.needsAsking(t)) return
        if (!t.done) buzz()
        vm.repo.setDone(t.id, !t.done)
    }

    fun delete(t: Task) {
        vm.repo.deleteTask(t.id)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Deleted \"${t.title}\"", "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.repo.restoreTask(t.id)
        }
    }

    val newListId = info.list?.id ?: TodoData.MAIN_LIST_ID
    val menu = rememberTaskMenu(vm, ::delete, jobs)
    JobDialogs(jobs)

    Box(Modifier.fillMaxSize()) {
        Backdrop {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to home") } },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(info.icon, null, tint = info.color, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(info.name, style = MaterialTheme.typography.titleLarge)
                        }
                    },
                    actions = {
                        if (info.list != null) IconButton(onClick = { editList = true }) { Icon(Icons.Rounded.Edit, "Edit list") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.88f)),
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { onNew("", newListId, info.repeat) },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text("New task") },
                    expanded = fabExpanded,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            },
        ) { pad ->
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = pad.calculateBottomPadding() + 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "hero") {
                    // A list's header takes the list's own colour, so it feels like the box opened up.
                    val heroColors = if (info.key == TodoViewModel.ALL) null else listOf(
                        info.color.deepenForWhite(), info.color.deepenForWhite().copy(alpha = 0.82f).compositeOver(Color.Black),
                    )
                    HeroCard(title = info.name, left = shown.count { !it.done }, doneToday = shown.count { it.done }, now = now, colors = heroColors)
                }
                if (info.repeat != Repeat.NONE) {
                    item(key = "resets") {
                        Surface(shape = MaterialTheme.shapes.medium, color = info.color.copy(alpha = 0.12f)) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Autorenew, null, tint = info.color)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    if (info.repeat == Repeat.DAILY) "${info.repeat.resetsText}." else "${info.repeat.resetsText}. Next reset: ${Format.date(Repeats.nextReset(info.repeat, now)).substringBeforeLast(' ')}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
                item(key = "quick") {
                    QuickAddBar(
                        onAdd = { title ->
                            vm.repo.upsertTask(Task(listId = newListId, title = title, repeat = info.repeat))
                            buzz()
                        },
                        onMore = { title -> onNew(title, newListId, info.repeat) },
                    )
                }

                if (celebrating) {
                    item(key = "celebrate") { CelebrationCard(shown.size, info.repeat) }
                } else if (allDone && info.repeat != Repeat.NONE) {
                    item(key = "done-period") {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                if (info.repeat == Repeat.DAILY) "✓ All done for today! The ticks clear at midnight."
                                else "✓ All done for this ${if (info.repeat == Repeat.WEEKLY) "week" else "month"}! The ticks clear on ${Format.date(Repeats.nextReset(info.repeat, now)).substringBeforeLast(' ')}.",
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(14.dp),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }

                if (shown.isEmpty()) {
                    item(key = "empty") { EmptyState(cleared.isNotEmpty(), info.repeat) }
                }

                if (comingUp.isNotEmpty()) {
                    item(key = "h-coming") {
                        ComingUpHeader(comingUp.count { !it.done && (it.dueAt ?: Long.MAX_VALUE) <= now }, comingUp.count { !it.done }, Modifier.animateItem())
                    }
                    items(comingUp, key = { it.id }) { t ->
                        SwipeableTask(
                            task = t, now = now,
                            listName = if (showingAll) listNames[t.listId] else null,
                            clashes = t.id in clashingIds,
                            onToggle = { toggle(t) },
                            onDelete = { delete(t) },
                            onClick = { vm.repo.markChecked(t.id); onEdit(t) },
                            menu = menu,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }

                Priority.entries.forEach { p ->
                    val group = groups[p].orEmpty()
                    if (group.isNotEmpty()) {
                        item(key = "h-$p") { SectionHeader(p, group.count { it.done }, group.size, Modifier.animateItem()) }
                        items(group, key = { it.id }) { t ->
                            SwipeableTask(
                                task = t, now = now,
                                listName = if (showingAll) listNames[t.listId] else null,
                                clashes = t.id in clashingIds,
                                onToggle = { toggle(t) },
                                onDelete = { delete(t) },
                                onClick = { vm.repo.markChecked(t.id); onEdit(t) },
                                menu = menu,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }

                if (cleared.isNotEmpty()) {
                    item(key = "cleared-h") {
                        val rot by animateFloatAsState(if (showCleared) 180f else 0f, label = "rot")
                        Row(
                            Modifier.fillMaxWidth().padding(top = 18.dp).clip(MaterialTheme.shapes.small)
                                .clickable { showCleared = !showCleared }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("FINISHED EARLIER  ${cleared.size}", style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.ExpandMore, if (showCleared) "Hide" else "Show", Modifier.rotate(rot))
                        }
                    }
                    if (showCleared) {
                        items(cleared.take(50), key = { "c-" + it.id }) { t ->
                            ClearedRow(t, onRestore = { vm.repo.restore(t.id) }, modifier = Modifier.animateItem())
                        }
                    }
                }
            }
        }
        }
        AnimatedVisibility(celebrating, enter = fadeIn(), exit = fadeOut()) {
            Confetti(Modifier.fillMaxSize())
        }
    }

    if (editList && info.list != null) {
        val l = info.list
        ListDialog(
            existing = l,
            onDismiss = { editList = false },
            onSave = { name, color, icon, custom -> vm.repo.upsertList(l.copy(name = name, colorIndex = color, icon = icon, customColor = custom)); editList = false },
            onDelete = { vm.repo.deleteList(l.id); editList = false; onBack() },
            taskCount = data.currentTasks.count { it.listId == l.id },
        )
    }
}

@Composable
private fun ComingUpHeader(overdue: Int, left: Int, modifier: Modifier = Modifier) {
    val c = if (overdue > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
    // The clock gives one bouncy "boing" when the section appears.
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1.35f, androidx.compose.animation.core.tween(140))
        pop.animateTo(1f, androidx.compose.animation.core.spring(androidx.compose.animation.core.Spring.DampingRatioHighBouncy))
    }
    Row(modifier.padding(top = 14.dp, bottom = 6.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Schedule, null, tint = c, modifier = Modifier.size(18.dp).scale(pop.value))
        Spacer(Modifier.width(8.dp))
        Text("COMING UP", style = SectionLabel, color = c)
        Spacer(Modifier.width(8.dp))
        Text(
            if (overdue > 0) "$overdue overdue · due today & tomorrow" else "Due today & tomorrow",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
        )
        RollingNumber(left, SectionLabel, c)
    }
}

/** The press-and-hold menu actions, shared by the home page and list pages. */
@Composable
fun rememberTaskMenu(vm: TodoViewModel, delete: (Task) -> Unit, jobs: JobUi? = null): TaskMenuActions {
    val context = LocalContext.current
    val latestDelete by rememberUpdatedState(delete)
    val settings by com.tickit.app.data.AppSettings.state.collectAsStateWithLifecycle()
    val calendarConnected = settings.calendarId != null
    return remember(vm, jobs, calendarConnected) {
        TaskMenuActions(
            setPriority = { t, p -> vm.repo.editTask(t.id) { it.copy(priority = p) } },
            snooze = { t ->
                vm.repo.snooze(listOf(t.id), 60)
                android.widget.Toast.makeText(context, "I'll remind you at ${Format.time(System.currentTimeMillis() + 3_600_000L)}", android.widget.Toast.LENGTH_SHORT).show()
            },
            addToCalendar = { t -> CalendarHelper.addToCalendar(context, t) },
            delete = { t -> latestDelete(t) },
            jobs = jobs,
            explain = { t -> android.widget.Toast.makeText(context, com.tickit.app.logic.Importance.explain(t, System.currentTimeMillis()), android.widget.Toast.LENGTH_LONG).show() },
            calendarConnected = calendarConnected,
        )
    }
}

@Composable
fun SwipeableTask(
    task: Task, now: Long, listName: String?, clashes: Boolean,
    onToggle: () -> Unit, onDelete: () -> Unit, onClick: () -> Unit, menu: TaskMenuActions, modifier: Modifier = Modifier,
) {
    SwipeRow(
        right = SwipeAction(
            if (task.done) "Untick" else "Tick off",
            if (task.done) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.Check,
            MaterialTheme.colorScheme.secondary, onToggle,
        ),
        left = SwipeAction("Delete", Icons.Rounded.Delete, MaterialTheme.colorScheme.error, onDelete, slidesAway = true),
        modifier = modifier,
    ) {
        TaskCard(task, now, listName, clashes, onToggle, onClick, menu)
    }
}

@Composable
private fun ClearedRow(task: Task, onRestore: () -> Unit, modifier: Modifier = Modifier) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SymbolBubble(com.tickit.app.logic.IconGuess.iconFor(task), size = 30.dp, faded = true)
            Spacer(Modifier.width(10.dp))
            Text(task.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough, modifier = Modifier.weight(1f), maxLines = 1)
            TextButton(onClick = onRestore) { Text("Bring back") }
        }
    }
}

@Composable
private fun EmptyState(hadTasks: Boolean, repeat: Repeat) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(if (hadTasks) "🎉" else "✓", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(16.dp))
        Text(
            when {
                hadTasks -> "All clear!"
                repeat == Repeat.DAILY -> "No everyday tasks yet"
                repeat == Repeat.WEEKLY -> "No weekly tasks yet"
                repeat == Repeat.MONTHLY -> "No monthly tasks yet"
                else -> "Nothing to do yet"
            },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            (if (repeat != Repeat.NONE) "Add things you do ${repeat.label.lowercase()}, like ${when (repeat) { Repeat.DAILY -> "dishes or feeding the cat"; Repeat.WEEKLY -> "bins or hoovering"; else -> "bills" }}.\n" else "") +
                "Type in the box above or tap New task.\nTap the circle to tick off · Hold a task for more options",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListDialog(
    existing: TaskList?,
    onDismiss: () -> Unit,
    onSave: (String, Int, String?, Long?) -> Unit,
    onDelete: (() -> Unit)? = null,
    startWithWheel: Boolean = false,
    taskCount: Int = 0,
) {
    var custom by remember { mutableStateOf(existing?.customColor) }
    var wheelOpen by remember { mutableStateOf(startWithWheel || existing?.customColor != null) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var color by remember { mutableIntStateOf(existing?.colorIndex ?: 1) }
    var icon by remember { mutableStateOf(existing?.icon ?: "task") }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New list" else "Edit list") },
        text = {
            val chosen = custom?.let { Color(it.toInt()) } ?: ListColors[color % ListColors.size]
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Live preview of the list's box colour.
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(chosen).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val on = com.tickit.app.ui.theme.contentOn(chosen)
                    Icon(Symbols.of(icon).icon, null, tint = on, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(name.ifBlank { "Your list" }, color = on, style = MaterialTheme.typography.titleMedium)
                }
                OutlinedTextField(name, { name = it }, label = { Text("Name, e.g. House, Car, Shopping") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Symbol", style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Symbols.all.forEach { s ->
                        val sel = s.key == icon
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .background(if (sel) s.color else s.color.copy(alpha = 0.12f))
                                .clickable {
                                    icon = s.key
                                    if (name.isBlank()) name = s.label
                                },
                            contentAlignment = Alignment.Center,
                        ) { Icon(s.icon, s.label, tint = if (sel) Color.White else s.color, modifier = Modifier.size(20.dp)) }
                    }
                }
                Text("Colour", style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow {
                    ListColors.forEachIndexed { i, c ->
                        Box(
                            // The dot is small, the part you can tap is finger-sized.
                            Modifier.size(48.dp).clip(CircleShape)
                                .selectable(i == color && custom == null, role = androidx.compose.ui.semantics.Role.RadioButton) { color = i; custom = null }
                                .semantics { contentDescription = com.tickit.app.ui.theme.ListColorNames[i] },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                                if (i == color && custom == null) Icon(Icons.Rounded.Check, null, tint = com.tickit.app.ui.theme.contentOn(c), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
                // Any colour at all: the colour wheel, with saved favourites underneath.
                OutlinedButton(onClick = { wheelOpen = !wheelOpen }, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(Brush.sweepGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) })))
                    Spacer(Modifier.width(8.dp))
                    Text(if (wheelOpen) "Hide colour wheel" else "More colours: colour wheel")
                }
                AnimatedVisibility(wheelOpen) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ColorWheel(
                            hsl = Hsl.of(chosen),
                            onChange = { custom = it.toColor().toArgbLong() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FavouriteColorsRow(chosen, onPick = { custom = it.toArgbLong() })
                    }
                }
                if (existing != null && onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text("Delete list")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim(), color, icon, custom) }, enabled = name.isNotBlank()) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (confirmDelete && existing != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${existing.name}?") },
            text = { Text(if (taskCount == 0) "The list is empty." else "Its $taskCount task${if (taskCount == 1) "" else "s"} will be deleted too. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
}
