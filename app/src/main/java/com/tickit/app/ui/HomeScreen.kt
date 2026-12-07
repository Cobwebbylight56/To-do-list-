package com.tickit.app.ui

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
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
import com.tickit.app.logic.Clashes
import com.tickit.app.ui.theme.ListColors
import com.tickit.app.ui.theme.SectionLabel
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: TodoViewModel,
    openTaskId: String?,
    onOpenedTask: () -> Unit,
    onOpenSync: () -> Unit,
) {
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val mainId by vm.repo.mainListId.collectAsStateWithLifecycle()
    val selected by vm.selectedListId.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Main list first, then the rest in the order they were made.
    val lists = remember(data, mainId) {
        val visible = data.visibleLists
        val main = visible.firstOrNull { it.id == mainId } ?: visible.firstOrNull()
        listOfNotNull(main) + visible.filter { it.id != main?.id }
    }
    // Fall back to the main list if the chosen one was deleted (e.g. on the other phone).
    val currentId = selected?.takeIf { s -> s == TodoViewModel.ALL || lists.any { it.id == s } }
        ?: lists.firstOrNull()?.id ?: TodoData.MAIN_LIST_ID
    val showingAll = currentId == TodoViewModel.ALL
    val currentList = lists.firstOrNull { it.id == currentId }
    val listNames = remember(lists) { lists.associate { it.id to it.name } }

    val live = data.liveTasks
    val shown = remember(live, currentId) { if (showingAll) live else live.filter { it.listId == currentId } }
    val attention = remember(live, now) { Attention.items(live, now) }
    val clashes = remember(live, now) { Clashes.findAll(live, now) }
    val clashingIds = remember(clashes) { clashes.flatMap { listOf(it.first.id, it.second.id) }.toSet() }
    val startOfDay = remember(now) {
        Calendar.getInstance().apply {
            timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
        }.timeInMillis
    }

    var editing by remember { mutableStateOf<Task?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var listDialog by remember { mutableStateOf<TaskList?>(null) }
    var newListDialog by remember { mutableStateOf(false) }

    LaunchedEffect(openTaskId, data) {
        if (openTaskId != null) {
            vm.repo.task(openTaskId)?.let { editing = it; vm.repo.markChecked(it.id) }
            onOpenedTask()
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
        vm.repo.setDone(t.id, !t.done)
        if (!t.done) scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Ticked off \"${t.title}\"", "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.repo.setDone(t.id, false)
        }
    }

    fun delete(t: Task) {
        vm.repo.deleteTask(t.id)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Deleted \"${t.title}\"", "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.repo.restoreTask(t.id)
        }
    }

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
                onClick = { creating = true },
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
            // List switcher: main list pinned first.
            item(key = "lists") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                    items(lists, key = { it.id }) { l ->
                        ListPill(
                            name = l.name,
                            color = ListColors[l.colorIndex % ListColors.size],
                            selected = l.id == currentId,
                            isMain = l.id == lists.first().id,
                            count = live.count { it.listId == l.id && !it.done },
                            onClick = { vm.selectedListId.value = l.id },
                            onLongClick = { listDialog = l },
                        )
                    }
                    item(key = "all") {
                        ListPill("All", MaterialTheme.colorScheme.onSurfaceVariant, showingAll, false, 0,
                            onClick = { vm.selectedListId.value = TodoViewModel.ALL }, onLongClick = null)
                    }
                    item(key = "new") {
                        AssistChip(onClick = { newListDialog = true }, label = { Text("New list") },
                            leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(16.dp)) }, shape = CircleShape)
                    }
                }
            }

            item(key = "hero") {
                HeroCard(
                    title = if (showingAll) "Everything" else currentList?.name ?: "My tasks",
                    left = shown.count { !it.done },
                    doneToday = shown.count { it.done && (it.doneAt ?: 0) >= startOfDay },
                    now = now,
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
                        onOpen = { editing = it; vm.repo.markChecked(it.id) },
                        onDone = { toggle(it) },
                        onStillOnIt = { vm.repo.markChecked(it.id) },
                        onSnooze = { vm.repo.snooze(it.id, 60 * 3) },
                    )
                }
            }
            if (clashes.isNotEmpty()) {
                item(key = "clashes") { ClashCard(clashes, onOpen = { editing = it }) }
            }

            val active = shown.filter { !it.done }
            if (active.isEmpty() && shown.none { it.done }) {
                item(key = "empty") { EmptyState() }
            }
            Priority.entries.forEach { p ->
                val group = active.filter { it.priority == p }
                    .sortedWith(compareBy({ it.dueAt ?: Long.MAX_VALUE }, { it.createdAt }))
                if (group.isNotEmpty()) {
                    item(key = "h-$p") { SectionHeader(p, group.size, Modifier.animateItem()) }
                    items(group, key = { it.id }) { t ->
                        SwipeableTask(
                            task = t, now = now,
                            listName = if (showingAll) listNames[t.listId] else null,
                            clashes = t.id in clashingIds,
                            onToggle = { toggle(t) },
                            onDelete = { delete(t) },
                            onClick = { editing = t; vm.repo.markChecked(t.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            val done = shown.filter { it.done }.sortedByDescending { it.doneAt ?: 0 }
            if (done.isNotEmpty()) {
                item(key = "done-h") {
                    val rot by animateFloatAsState(if (showDone) 180f else 0f, label = "rot")
                    Row(
                        Modifier.fillMaxWidth().padding(top = 18.dp).clip(MaterialTheme.shapes.small)
                            .clickable { showDone = !showDone }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.TaskAlt, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("DONE  ${done.size}", style = SectionLabel, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ExpandMore, if (showDone) "Hide done" else "Show done", Modifier.rotate(rot))
                    }
                }
                if (showDone) {
                    items(done, key = { it.id }) { t ->
                        SwipeableTask(t, now, if (showingAll) listNames[t.listId] else null, false,
                            onToggle = { toggle(t) }, onDelete = { delete(t) }, onClick = { editing = t },
                            modifier = Modifier.animateItem())
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        TaskEditorSheet(
            existing = editing,
            lists = lists,
            defaultListId = if (showingAll) lists.first().id else currentId,
            allTasks = live,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.repo.upsertTask(it); creating = false; editing = null },
            onDelete = { delete(it); creating = false; editing = null },
        )
    }

    if (newListDialog) {
        ListDialog(null, onDismiss = { newListDialog = false }, onSave = { name, color ->
            val l = TaskList(name = name, colorIndex = color)
            vm.repo.upsertList(l)
            vm.selectedListId.value = l.id
            newListDialog = false
        })
    }
    listDialog?.let { l ->
        ListDialog(
            existing = l,
            isMain = l.id == lists.first().id,
            onDismiss = { listDialog = null },
            onSave = { name, color -> vm.repo.upsertList(l.copy(name = name, colorIndex = color)); listDialog = null },
            onMakeMain = { vm.repo.setMainList(l.id); listDialog = null },
            onDelete = if (l.id == TodoData.MAIN_LIST_ID) null else {
                { vm.repo.deleteList(l.id); vm.selectedListId.value = null; listDialog = null }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTask(
    task: Task, now: Long, listName: String?, clashes: Boolean,
    onToggle: () -> Unit, onDelete: () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier,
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
                Icon(if (toRight) Icons.Rounded.Check else Icons.Rounded.Delete, null, tint = color)
            }
        },
    ) {
        TaskCard(task, now, listName, clashes, onToggle, onClick)
    }
}

@Composable
private fun EmptyState() {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text("✓", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(16.dp))
        Text("A clear list!", style = MaterialTheme.typography.titleLarge)
        Text(
            "Tap New task to add something.\nSwipe right to tick off, left to delete.",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListDialog(
    existing: TaskList?,
    isMain: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (String, Int) -> Unit,
    onMakeMain: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var color by remember { mutableIntStateOf(existing?.colorIndex ?: 1) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New list" else "Edit list") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ListColors.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(c).clickable { color = i },
                            contentAlignment = Alignment.Center,
                        ) { if (i == color) Icon(Icons.Rounded.Check, "Selected", tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
                if (existing != null && onMakeMain != null && !isMain) {
                    OutlinedButton(onClick = onMakeMain, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Star, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Make this my main list")
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text(if (confirmDelete) "Tap again to delete list and its tasks" else "Delete list")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim(), color) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
