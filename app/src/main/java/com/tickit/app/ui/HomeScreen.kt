package com.tickit.app.ui

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import com.tickit.app.data.Task
import com.tickit.app.data.TaskList
import com.tickit.app.data.TodoData
import com.tickit.app.logic.Attention
import com.tickit.app.logic.CalendarHelper
import com.tickit.app.logic.Clashes
import com.tickit.app.ui.theme.ListColors
import com.tickit.app.ui.theme.SectionLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: TodoViewModel,
    onEdit: (Task) -> Unit,
    onNew: (title: String, listId: String) -> Unit,
    onOpenSync: () -> Unit,
) {
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val selected by vm.selectedListId.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // "All" is always first; the user's own lists follow. The built-in list is just "no list".
    val lists = remember(data) { data.visibleLists.filter { it.id != TodoData.MAIN_LIST_ID } }
    val currentList = lists.firstOrNull { it.id == selected } // null = All
    val showingAll = currentList == null
    val listNames = remember(lists) { lists.associate { it.id to it.name } }

    val current = data.currentTasks
    val shown = remember(current, currentList) { if (showingAll) current else current.filter { it.listId == currentList!!.id } }
    val attention = remember(current, now) { Attention.items(current, now) }
    val clashes = remember(current, now) { Clashes.findAll(current, now) }
    val clashingIds = remember(clashes) { clashes.flatMap { listOf(it.first.id, it.second.id) }.toSet() }
    val cleared = remember(data, currentList) {
        data.liveTasks.filter { it.archived && (showingAll || it.listId == currentList!!.id) }.sortedByDescending { it.doneAt ?: 0 }
    }

    var showCleared by rememberSaveable { mutableStateOf(false) }
    var listDialog by remember { mutableStateOf<TaskList?>(null) }
    var newListDialog by remember { mutableStateOf(false) }
    var celebrating by remember { mutableStateOf(false) }

    fun buzz() {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    }

    // Ticked tasks stay (with a tick) until everything here is ticked. Then: celebrate, and clear them away.
    val allDone = shown.isNotEmpty() && shown.all { it.done }
    val latestShown by rememberUpdatedState(shown)
    LaunchedEffect(allDone, currentList?.id) {
        if (!allDone) { celebrating = false; return@LaunchedEffect }
        celebrating = true
        delay(2800)
        val ids = latestShown.filter { it.done }.map { it.id }
        vm.repo.archive(ids)
        celebrating = false
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Cleared ${ids.size} ticked task${if (ids.size == 1) "" else "s"}", "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.repo.unarchive(ids)
        }
    }

    // Re-check exact-alarm permission whenever we come back to the app.
    var exactAllowed by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                exactAllowed = Build.VERSION.SDK_INT < 31 ||
                    context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    fun toggle(t: Task) {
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

    val defaultListId = currentList?.id ?: TodoData.MAIN_LIST_ID
    val menu = remember(vm) {
        TaskMenuActions(
            setPriority = { t, p -> vm.repo.editTask(t.id) { it.copy(priority = p) } },
            snooze = { t ->
                vm.repo.editTask(t.id) { it.copy(dueAt = System.currentTimeMillis() + 3_600_000L, remindBeforeMinutes = 0) }
            },
            addToCalendar = { t -> CalendarHelper.addToCalendar(context, t) },
            delete = { t -> delete(t) },
        )
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = { Text("Tickit", style = MaterialTheme.typography.titleLarge) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    actions = {
                        IconButton(onClick = onOpenSync) { Icon(Icons.Rounded.SwapHoriz, "Sync with another phone") }
                    },
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { onNew("", defaultListId) },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text("New task") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            },
        ) { pad ->
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "lists") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 6.dp, horizontal = 2.dp)) {
                        item(key = "all") {
                            ListPill(
                                "All", MaterialTheme.colorScheme.primary, Icons.Rounded.Star, showingAll,
                                current.count { !it.done },
                                onClick = { vm.selectedListId.value = null }, onLongClick = null,
                            )
                        }
                        items(lists, key = { it.id }) { l ->
                            ListPill(
                                name = l.name,
                                color = ListColors[l.colorIndex % ListColors.size],
                                icon = Symbols.of(l.icon).icon,
                                selected = l.id == currentList?.id,
                                count = current.count { it.listId == l.id && !it.done },
                                onClick = { vm.selectedListId.value = l.id },
                                onLongClick = { listDialog = l },
                            )
                        }
                        item(key = "new") {
                            AssistChip(onClick = { newListDialog = true }, label = { Text("New list") },
                                leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(16.dp)) }, shape = CircleShape)
                        }
                    }
                }

                item(key = "hero") {
                    HeroCard(
                        title = currentList?.name ?: "All tasks",
                        left = shown.count { !it.done },
                        doneToday = shown.count { it.done },
                        now = now,
                    )
                }

                item(key = "quick") {
                    QuickAddBar(
                        onAdd = { title ->
                            vm.repo.upsertTask(Task(listId = defaultListId, title = title))
                            buzz()
                        },
                        onMore = { title -> onNew(title, defaultListId) },
                    )
                }

                if (!exactAllowed) {
                    item(key = "exact") {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer, onClick = {
                            if (Build.VERSION.SDK_INT >= 31) {
                                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                            }
                        }) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Alarm, null)
                                Spacer(Modifier.width(12.dp))
                                Text("Tap to allow on-time reminders. Without this, Android may deliver them a few minutes late.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                if (attention.isNotEmpty()) {
                    item(key = "attention") {
                        AttentionCard(
                            items = attention, now = now,
                            onOpen = { vm.repo.markChecked(it.id); onEdit(it) },
                            onDone = { toggle(it) },
                            onStillOnIt = { vm.repo.markChecked(it.id); buzz() },
                            onSnooze = { vm.repo.snooze(it.id, 60 * 3) },
                        )
                    }
                }
                if (clashes.isNotEmpty()) {
                    item(key = "clashes") { ClashCard(clashes, onOpen = onEdit) }
                }

                if (celebrating) {
                    item(key = "celebrate") { CelebrationCard(shown.size) }
                }

                if (shown.isEmpty()) {
                    item(key = "empty") { EmptyState(cleared.isNotEmpty()) }
                }

                Priority.entries.forEach { p ->
                    // Ticked tasks stay in their place, below the ones still to do.
                    val group = shown.filter { it.priority == p }
                        .sortedWith(compareBy<Task>({ it.done }, { it.dueAt ?: Long.MAX_VALUE }, { it.createdAt }))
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
        AnimatedVisibility(celebrating, enter = fadeIn(), exit = fadeOut()) {
            Confetti(Modifier.fillMaxSize())
        }
    }

    if (newListDialog) {
        ListDialog(null, onDismiss = { newListDialog = false }, onSave = { name, color, icon ->
            val l = TaskList(name = name, colorIndex = color, icon = icon)
            vm.repo.upsertList(l)
            vm.selectedListId.value = l.id
            newListDialog = false
        })
    }
    listDialog?.let { l ->
        ListDialog(
            existing = l,
            onDismiss = { listDialog = null },
            onSave = { name, color, icon -> vm.repo.upsertList(l.copy(name = name, colorIndex = color, icon = icon)); listDialog = null },
            onDelete = { vm.repo.deleteList(l.id); vm.selectedListId.value = null; listDialog = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTask(
    task: Task, now: Long, listName: String?, clashes: Boolean,
    onToggle: () -> Unit, onDelete: () -> Unit, onClick: () -> Unit, menu: TaskMenuActions, modifier: Modifier = Modifier,
) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        when (v) {
            SwipeToDismissBoxValue.StartToEnd -> { onToggle(); false }
            SwipeToDismissBoxValue.EndToStart -> { onDelete(); true }
            else -> false
        }
    })
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val color = if (toRight) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
            Box(
                Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium).background(color.copy(alpha = 0.18f)).padding(horizontal = 20.dp),
                contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (toRight) (if (task.done) Icons.Rounded.Undo else Icons.Rounded.Check) else Icons.Rounded.Delete, null, tint = color)
                    Spacer(Modifier.width(6.dp))
                    Text(if (toRight) (if (task.done) "Untick" else "Tick off") else "Delete", color = color, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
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
private fun EmptyState(hadTasks: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(if (hadTasks) "🎉" else "✓", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(16.dp))
        Text(if (hadTasks) "All clear!" else "Nothing to do yet", style = MaterialTheme.typography.titleLarge)
        Text(
            "Type in the box above or tap New task.\nTap the circle to tick off · Swipe left to delete\nHold a task for more options",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListDialog(
    existing: TaskList?,
    onDismiss: () -> Unit,
    onSave: (String, Int, String?) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var color by remember { mutableIntStateOf(existing?.colorIndex ?: 1) }
    var icon by remember { mutableStateOf(existing?.icon ?: "task") }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New list" else "Edit list") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name, e.g. House, Car, Shopping") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Symbol", style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Symbols.all.forEach { s ->
                        val sel = s.key == icon
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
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
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ListColors.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(c).clickable { color = i },
                            contentAlignment = Alignment.Center,
                        ) { if (i == color) Icon(Icons.Rounded.Check, "Selected", tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
                if (existing != null && onDelete != null) {
                    TextButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text(if (confirmDelete) "Tap again to delete list and its tasks" else "Delete list")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim(), color, icon) }, enabled = name.isNotBlank()) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
