package com.tickit.app.ui

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tickit.app.data.Repeat
import com.tickit.app.data.Task
import com.tickit.app.data.TaskList
import com.tickit.app.data.TodoData
import com.tickit.app.logic.Attention
import com.tickit.app.logic.Clashes
import com.tickit.app.ui.theme.ListColors
import com.tickit.app.ui.theme.listColor
import com.tickit.app.ui.theme.SectionLabel
import kotlinx.coroutines.launch

/** The home page: the top 5 things to do, then a box for each list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: TodoViewModel,
    onOpenView: (String) -> Unit,
    onEdit: (Task) -> Unit,
    onNew: (title: String, listId: String, repeat: Repeat) -> Unit,
    onOpenSync: () -> Unit,
) {
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val current = data.currentTasks
    val lists = remember(data) { data.visibleLists.filter { it.id != TodoData.MAIN_LIST_ID } }
    val listNames = remember(lists) { lists.associate { it.id to it.name } }
    val attention = remember(current, now) { Attention.items(current, now) }
    val clashes = remember(current, now) { Clashes.findAll(current, now) }
    val clashingIds = remember(clashes) { clashes.flatMap { listOf(it.first.id, it.second.id) }.toSet() }

    // Things ticked while on this page stay in the top 5 (with a tick) until you leave it.
    val justTicked = remember { mutableStateListOf<String>() }
    val top5 = remember(current, now, justTicked.toList()) {
        // Overdue first, then anything due today or tomorrow (soonest first), then by priority.
        current.filter { !it.done || it.id in justTicked }
            .sortedWith(Attention.topOrder(now))
            .take(5)
    }

    var newListDialog by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val primary = MaterialTheme.colorScheme.primary
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val playIntro = remember { !vm.homeIntroPlayed }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(900); vm.homeIntroPlayed = true }
    var listDialog by remember { mutableStateOf<TaskList?>(null) }

    fun buzz() {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    }

    val jobs = rememberJobUi(vm, snackbar, scope, ::buzz)

    fun toggle(t: Task) {
        if (jobs.needsAsking(t)) return
        if (!t.done) { buzz(); justTicked += t.id }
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
    val menu = rememberTaskMenu(vm, ::delete, jobs)
    JobDialogs(jobs, onFinished = { t -> justTicked += t.id })

    // Re-check exact-alarm permission whenever we come back to the app.
    var exactAllowed by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                exactAllowed = Build.VERSION.SDK_INT < 31 ||
                    (context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Tickit", style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(onClick = { themeDialog = true }) { Icon(Icons.Rounded.Palette, "Colours") }
                    IconButton(onClick = onOpenSync) { Icon(Icons.Rounded.SwapHoriz, "Sync with another phone") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onNew("", TodoData.MAIN_LIST_ID, Repeat.NONE) },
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
                Box(Modifier.staggerIn(0, playIntro)) {
                    HeroCard(title = "Your day", left = current.count { !it.done }, doneToday = current.count { it.done }, now = now)
                }
            }
            item(key = "quick") {
                QuickAddBar(
                    onAdd = { vm.repo.upsertTask(Task(listId = TodoData.MAIN_LIST_ID, title = it)); buzz() },
                    onMore = { onNew(it, TodoData.MAIN_LIST_ID, Repeat.NONE) },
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
                            Text("Tap to allow on-time reminders. Without this, Android may deliver them a few minutes late.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // --- Top 5 ---
            item(key = "top-h") {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("TOP 5 TO DO", style = SectionLabel, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onOpenView(TodoViewModel.ALL) }) { Text("See all") }
                }
            }
            if (top5.isEmpty()) {
                item(key = "top-empty") {
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                        Text("Nothing waiting. Add something above, or enjoy the free time! 🌿",
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
                    }
                }
            }
            top5.forEachIndexed { i, t ->
                item(key = "top-" + t.id) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.animateItem().staggerIn(2 + i, playIntro)) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.width(22.dp))
                        SwipeableTask(
                            task = t, now = now, listName = listNames[t.listId], clashes = t.id in clashingIds,
                            onToggle = { toggle(t) }, onDelete = { delete(t) },
                            onClick = { vm.repo.markChecked(t.id); onEdit(t) }, menu = menu,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (attention.isNotEmpty()) {
                item(key = "attention") {
                    Box(Modifier.padding(top = 10.dp)) {
                        AttentionCard(
                            items = attention, now = now,
                            onOpen = { vm.repo.markChecked(it.id); onEdit(it) },
                            onDone = { toggle(it) },
                            onStillOnIt = { vm.repo.markChecked(it.id); buzz() },
                            onSnooze = { vm.repo.snooze(it.id, 60 * 3) },
                        )
                    }
                }
            }
            if (clashes.isNotEmpty()) {
                item(key = "clashes") { ClashCard(clashes, onOpen = onEdit) }
            }

            // --- Boxes for each list ---
            item(key = "boxes-h") {
                Text("YOUR LISTS", style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 18.dp, start = 4.dp, bottom = 2.dp))
            }
            val boxes = buildList {
                add(BoxData(TodoViewModel.ALL, "All tasks", Icons.Rounded.Star, primary, current, null, null))
                add(BoxData(TodoViewModel.WEEKLY, "Weekly", Icons.Rounded.EventRepeat, Color(0xFF0EA5A4),
                    tasksFor(TodoViewModel.WEEKLY, current), "Resets Monday", null))
                add(BoxData(TodoViewModel.MONTHLY, "Monthly", Icons.Rounded.CalendarMonth, Color(0xFFBE185D),
                    tasksFor(TodoViewModel.MONTHLY, current), "Resets on the 1st", null))
                lists.forEach { l ->
                    add(BoxData(l.id, l.name, Symbols.of(l.icon).icon, listColor(l), tasksFor(l.id, current), null, l))
                }
                add(null) // the "New list" box
            }
            boxes.chunked(2).forEachIndexed { row, pair ->
                item(key = "boxes-$row") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 2.dp)) {
                        pair.forEachIndexed { col, b ->
                            // Boxes ripple in diagonally on first view.
                            val m = Modifier.weight(1f).staggerIn(7 + row * 2 + col, playIntro)
                            if (b == null) {
                                NewListBox(m) { newListDialog = true }
                            } else {
                                ListBox(b, m, onClick = { origin -> vm.openOrigin.value = origin; onOpenView(b.key) },
                                    onLongClick = b.list?.let { l -> { listDialog = l } })
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (themeDialog) ThemePicker(onDismiss = { themeDialog = false })

    if (newListDialog) {
        ListDialog(null, onDismiss = { newListDialog = false }, onSave = { name, color, icon, custom ->
            val l = TaskList(name = name, colorIndex = color, icon = icon, customColor = custom)
            vm.repo.upsertList(l)
            newListDialog = false
            onOpenView(l.id)
        })
    }
    listDialog?.let { l ->
        ListDialog(
            existing = l,
            onDismiss = { listDialog = null },
            onSave = { name, color, icon, custom -> vm.repo.upsertList(l.copy(name = name, colorIndex = color, icon = icon, customColor = custom)); listDialog = null },
            onDelete = { vm.repo.deleteList(l.id); listDialog = null },
        )
    }
}

private class BoxData(
    val key: String, val name: String, val icon: ImageVector, val color: Color,
    val tasks: List<Task>, val note: String?, val list: TaskList?,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListBox(b: BoxData, modifier: Modifier, onClick: (TransformOrigin) -> Unit, onLongClick: (() -> Unit)?) {
    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    val left = b.tasks.count { !it.done }
    val done = b.tasks.count { it.done }
    val total = b.tasks.size
    val progress by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, label = "box")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = modifier.height(132.dp).scale(scale).onGloballyPositioned { c ->
            val root = c.findRootCoordinates().size
            val centre = c.boundsInRoot().center
            if (root.width > 0 && root.height > 0) origin = TransformOrigin(centre.x / root.width, centre.y / root.height)
        },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .combinedClickable(
                    interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current,
                    onClick = { onClick(origin) },
                    onLongClick = onLongClick?.let { lc -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); lc() } },
                )
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(b.color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(b.icon, null, tint = b.color, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.weight(1f))
                if (left > 0) {
                    Box(Modifier.clip(CircleShape).background(b.color).padding(horizontal = 9.dp, vertical = 2.dp)) {
                        RollingNumber(left, MaterialTheme.typography.labelLarge, com.tickit.app.ui.theme.contentOn(b.color))
                    }
                }
                // A little reward when a list is cleared.
                androidx.compose.animation.AnimatedVisibility(
                    left == 0 && total > 0,
                    enter = androidx.compose.animation.scaleIn(spring(Spring.DampingRatioMediumBouncy)) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut(),
                ) { Icon(Icons.Rounded.CheckCircle, "All done", tint = b.color) }
            }
            Spacer(Modifier.weight(1f))
            Text(b.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    total == 0 -> b.note ?: "Empty"
                    left == 0 -> "All done ✓"
                    else -> "$done of $total ticked"
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress }, color = b.color, trackColor = b.color.copy(alpha = 0.15f),
                strokeCap = StrokeCap.Round, drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().height(4.dp),
            )
        }
    }
}

@Composable
private fun NewListBox(modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        modifier = modifier.height(132.dp).border(2.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(4.dp))
            Text("New list", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text("e.g. House, Car, Shop", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Pick the app's colours. */
@Composable
private fun ThemePicker(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current by com.tickit.app.ui.theme.ThemeStore.theme.collectAsStateWithLifecycle()
    val darkStyle by com.tickit.app.ui.theme.ThemeStore.darkStyle.collectAsStateWithLifecycle()
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Colours") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                com.tickit.app.ui.theme.AppTheme.entries.forEach { t ->
                    val sel = t == current
                    val scale by animateFloatAsState(if (sel) 1.03f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "theme")
                    Surface(
                        onClick = { com.tickit.app.ui.theme.ThemeStore.set(context, t) },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().scale(scale)
                            .border(2.dp, if (sel) MaterialTheme.colorScheme.primary else Color.Transparent, MaterialTheme.shapes.medium),
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(width = 64.dp, height = 40.dp).clip(MaterialTheme.shapes.small)
                                    .background(androidx.compose.ui.graphics.Brush.linearGradient(if (dark) t.heroDark(darkStyle) else t.heroLight)),
                                contentAlignment = Alignment.Center,
                            ) { Text(t.emoji) }
                            Spacer(Modifier.width(12.dp))
                            Text(t.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            val scheme = if (dark) t.dark(darkStyle) else t.light
                            listOf(scheme.primary, scheme.secondary, scheme.tertiary).forEach { c ->
                                Box(Modifier.padding(start = 4.dp).size(14.dp).clip(CircleShape).background(c))
                            }
                            if (sel) Icon(Icons.Rounded.Check, "Chosen", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
                // Dark mode background style
                Text("DARK MODE", style = SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.tickit.app.ui.theme.DarkStyle.entries.forEach { st ->
                        val sel = st == darkStyle
                        val scale by animateFloatAsState(if (sel) 1.05f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "dark")
                        Surface(
                            onClick = { com.tickit.app.ui.theme.ThemeStore.setDark(context, st) },
                            shape = MaterialTheme.shapes.medium,
                            color = Color(0xFF000000 or st.bg),
                            modifier = Modifier.weight(1f).scale(scale)
                                .border(2.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
                        ) {
                            Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.fillMaxWidth().height(22.dp).clip(MaterialTheme.shapes.small)
                                        .background(Color(0xFF000000 or st.surf)),
                                    contentAlignment = Alignment.Center,
                                ) { Box(Modifier.size(10.dp).clip(CircleShape).background(current.dark(st).primary)) }
                                Spacer(Modifier.height(6.dp))
                                Text(st.label, color = Color(0xFF000000 or st.ink), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                Text("Used when your phone is in dark mode.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
