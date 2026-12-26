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
import com.tickit.app.logic.Repeats
import com.tickit.app.ui.theme.ListColors
import com.tickit.app.ui.theme.listColor
import androidx.compose.ui.graphics.Brush
import com.tickit.app.ui.theme.deepenForWhite
import androidx.compose.ui.graphics.luminance
import com.tickit.app.ui.theme.SectionLabel
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape

/** The home page: the top 5 things to do, then a box for each list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: TodoViewModel,
    onOpenView: (String) -> Unit,
    onEdit: (Task) -> Unit,
    onNew: (title: String, listId: String, repeat: Repeat) -> Unit,
    onOpenSettings: () -> Unit,
    startPage: Int = 0,
    previewRefreshing: Boolean = false,
    previewEvents: List<com.tickit.app.calendar.CalEvent> = emptyList(),
) {
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val snackbar = remember { SnackbarHostState() }
    var refreshing by remember { mutableStateOf(previewRefreshing) }
    val scope = rememberCoroutineScope()
    // Pull down (or the ↻ button): catch up on weekly/monthly resets and sync with the paired phone.
    fun refreshNow() {
        vm.repo.refreshRepeating()
        val partner = com.tickit.app.sync.PairStore.partner.value
        vm.autoSync?.syncNow()
        vm.calendar?.refresh()
        scope.launch {
            refreshing = true
            kotlinx.coroutines.delay(1_100)
            refreshing = false
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(
                if (partner == null) "All up to date" else when (val s = vm.autoSync?.state?.value) {
                    null -> "All up to date"
                    is com.tickit.app.sync.AutoState.Connected -> "Synced with ${s.name} ✓"
                    is com.tickit.app.sync.AutoState.Blocked -> "Can't sync: ${s.why}"
                    com.tickit.app.sync.AutoState.Off -> "Automatic sync is off. Turn it on in Settings › Other phone"
                    else -> "Looking for ${partner.name}… open Tickit on it too"
                },
                duration = SnackbarDuration.Short,
            )
        }
    }

    val current = remember(data) { data.currentTasks }
    val lists = remember(data) { data.visibleLists.filter { it.id != TodoData.MAIN_LIST_ID } }
    val listNames = remember(lists) { lists.associate { it.id to it.name } }
    val attention = remember(current, now) { Attention.items(current, now) }
    val clashes = remember(current, now) { Clashes.findAll(current, now) }
    val clashingIds = remember(clashes) { clashes.flatMap { listOf(it.first.id, it.second.id) }.toSet() }

    // Things ticked while on this page stay in the top 5 (with a tick) until you leave it.
    val justTicked = remember { mutableStateListOf<String>() }
    val top5 = remember(current, now, justTicked.toList()) {
        // Overdue first, then anything due today or tomorrow (soonest first), then by priority.
        // Just-ticked ones keep their place, on top of the five still to do.
        var open = 0
        current.filter { !it.done || it.id in justTicked }
            .sortedWith(compareBy(Attention.topOrder(now)) { it.copy(done = false) })
            .takeWhile { t -> open < 5 && true.also { if (!t.done) open++ } }
    }

    // "Your day" is about today: late or due today, and what's been ticked since midnight.
    val today = remember(now / 60_000L) {
        val zone = java.time.ZoneId.systemDefault()
        java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().let { it.atStartOfDay(zone).toInstant().toEpochMilli() to it.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() }
    }
    val dueToday = remember(current, today) { current.count { !it.done && it.dueAt != null && it.dueAt < today.second } }
    val tickedToday = remember(data, today) { data.liveTasks.count { it.done && (it.doneAt ?: 0L) >= today.first } }

    var newListDialog by remember { mutableStateOf(false) }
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

    // Checked again whenever we come back to the app.
    val access by rememberReminderAccess()
    val events by (vm.calendar?.today ?: remember { kotlinx.coroutines.flow.MutableStateFlow(previewEvents) }).collectAsStateWithLifecycle()
    // Drop events as they finish, without asking the calendar again.
    val eventsLeft = remember(events, now) { events.filter { it.allDay || it.end > now } }

    // Automatic sync with the paired phone.
    val paired by com.tickit.app.sync.PairStore.partner.collectAsStateWithLifecycle()
    val autoState by (vm.autoSync?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(com.tickit.app.sync.AutoState.Off) }).collectAsStateWithLifecycle()
    val syncNote by (vm.autoSync?.lastResult ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsStateWithLifecycle()
    var seenNote by remember { mutableStateOf(syncNote?.at ?: 0L) }
    LaunchedEffect(syncNote) {
        val n = syncNote ?: return@LaunchedEffect
        if (n.at <= seenNote) return@LaunchedEffect
        seenNote = n.at
        if (n.added + n.changed > 0) {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar("Updated from ${n.from}: ${n.text}", duration = SnackbarDuration.Short)
        }
    }

    // Two pages: Today, and Progress (swipe left or tap the tab).
    val pager = rememberPagerState(initialPage = startPage) { 2 }
    val prefs = remember { runCatching { context.getSharedPreferences("tickit_prefs", android.content.Context.MODE_PRIVATE) }.getOrNull() }
    var hintSeen by remember { mutableStateOf(prefs?.getBoolean("progress_hint_seen", false) ?: false) }
    fun dismissHint() { hintSeen = true; prefs?.edit()?.putBoolean("progress_hint_seen", true)?.apply() }
    LaunchedEffect(pager.currentPage) { if (pager.currentPage == 1 && !hintSeen) dismissHint() }
    BackHandler(enabled = pager.currentPage == 1) { scope.launch { pager.animateScrollToPage(0) } }

    Backdrop {
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Tickit", style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                actions = {
                    if (paired != null) {
                        // Refresh: sync with the paired phone now.
                        val spin = remember { androidx.compose.animation.core.Animatable(0f) }
                        IconButton(onClick = {
                            refreshNow()
                            scope.launch { spin.snapTo(0f); spin.animateTo(360f, androidx.compose.animation.core.tween(700)) }
                        }) {
                            // Green dot = connected to the paired phone; grey = waiting for it.
                            val connected = autoState is com.tickit.app.sync.AutoState.Connected
                            BadgedBox(badge = { Badge(containerColor = if (connected) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.outline) }) {
                                Icon(Icons.Rounded.Sync, if (connected) "Sync now: connected to ${paired?.name}" else "Sync now",
                                    Modifier.graphicsLayer { rotationZ = -spin.value })
                            }
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        BadgedBox(badge = { if (!access.ok) Badge() }) {
                            Icon(Icons.Rounded.Settings, if (access.ok) "Settings" else "Settings: reminders need fixing")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (pager.currentPage == 0) ExtendedFloatingActionButton(
                onClick = { onNew("", TodoData.MAIN_LIST_ID, Repeat.NONE) },
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("New task") },
                expanded = fabExpanded,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { pad ->
      Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
        HomeTabs(pager.currentPage, { pager.currentPageOffsetFraction }) { scope.launch { pager.animateScrollToPage(it) } }
        androidx.compose.animation.AnimatedVisibility(!hintSeen && pager.currentPage == 0) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp).fillMaxWidth()) {
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Swipe, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Spacer(Modifier.width(8.dp))
                    Text("Swipe left to see your progress →", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.weight(1f))
                    IconButton(onClick = ::dismissHint) { Icon(Icons.Rounded.Close, "Hide tip", tint = MaterialTheme.colorScheme.onSecondaryContainer) }
                }
            }
        }
        HorizontalPager(pager, beyondViewportPageCount = 1, modifier = Modifier.weight(1f), verticalAlignment = Alignment.Top) { page ->
        if (page == 1) {
            ProgressPage(
                data = data, now = now,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = pad.calculateBottomPadding() + 32.dp),
                onOpenView = onOpenView, onOpenTask = { vm.repo.markChecked(it.id); onEdit(it) },
            )
        } else
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = refreshing, onRefresh = { refreshNow() }, modifier = Modifier.fillMaxSize(),
        ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = pad.calculateBottomPadding() + 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "hero") {
                Box(Modifier.staggerIn(0, playIntro)) {
                    val open = current.count { !it.done }
                    HeroCard(
                        title = "Your day", left = dueToday, doneToday = tickedToday, now = now, leftWord = "due today",
                        nothing = if (open == 0) "Nothing here yet - add something below" else "Nothing due today · $open on your lists",
                    )
                }
            }
            if (!access.ok) {
                item(key = "access") {
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer, onClick = { fixReminderAccess(context, access) }) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (access.canShow) Icons.Rounded.Alarm else Icons.Rounded.NotificationsOff, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                if (access.canShow) "Reminders may come late. Tap to allow on-time reminders." else "Reminders are off, so Tickit can't remind you. Tap to turn them on.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
            if (eventsLeft.isNotEmpty()) {
                item(key = "calendar") { TodayCalendarCard(eventsLeft) { com.tickit.app.logic.CalendarHelper.openEvent(context, it) } }
            }
            // Weekly and monthly sit at the top, side by side.
            item(key = "periods") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.staggerIn(1, playIntro)) {
                    PeriodCard(
                        "This week", Icons.Rounded.EventRepeat, WeeklyColor, tasksFor(TodoViewModel.WEEKLY, current),
                        Repeats.resetLabel(Repeat.WEEKLY, now), Modifier.weight(1f),
                    ) { origin -> vm.openOrigin.value = origin; onOpenView(TodoViewModel.WEEKLY) }
                    PeriodCard(
                        "This month", Icons.Rounded.CalendarMonth, MonthlyColor, tasksFor(TodoViewModel.MONTHLY, current),
                        Repeats.resetLabel(Repeat.MONTHLY, now), Modifier.weight(1f),
                    ) { origin -> vm.openOrigin.value = origin; onOpenView(TodoViewModel.MONTHLY) }
                }
            }
            item(key = "quick") {
                QuickAddBar(
                    onAdd = { vm.repo.upsertTask(Task(listId = TodoData.MAIN_LIST_ID, title = it)); buzz() },
                    onMore = { onNew(it, TodoData.MAIN_LIST_ID, Repeat.NONE) },
                )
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
                        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(com.tickit.app.ui.theme.LocalAppTheme.current.emoji, style = MaterialTheme.typography.displaySmall)
                            Spacer(Modifier.height(6.dp))
                            Text("All clear! Enjoy your day.", style = MaterialTheme.typography.titleMedium)
                            Text("Add something above when it comes up.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            top5.forEachIndexed { i, t ->
                item(key = "top-" + t.id) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.animateItem().staggerIn(2 + i, playIntro)) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.width(22.dp))
                        // No swipe here: sideways swipes on this page change to Progress.
                        Box(Modifier.weight(1f)) {
                            TaskCard(
                                task = t, now = now, listName = listNames[t.listId], clashes = t.id in clashingIds,
                                onToggle = { toggle(t) }, onClick = { vm.repo.markChecked(t.id); onEdit(t) }, menu = menu,
                            )
                        }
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
                            onSnooze = {
                                vm.repo.snooze(listOf(it.id), 60 * 3)
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    snackbar.showSnackbar("I'll remind you at ${com.tickit.app.logic.Format.time(System.currentTimeMillis() + 3 * 3_600_000L)}")
                                }
                            },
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
        }
      }
    }
    }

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
            taskCount = current.count { it.listId == l.id },
        )
    }
}

/** "Today | Progress" tabs, with an underline that follows your finger as you swipe. */
@Composable
private fun HomeTabs(page: Int, offset: () -> Float, onSelect: (Int) -> Unit) {
    val titles = listOf("Today" to Icons.Rounded.Today, "Progress" to Icons.Rounded.BarChart)
    TabRow(
        selectedTabIndex = page,
        containerColor = Color.Transparent,
        indicator = { positions ->
            if (positions.size == 2) {
                // Read while placing, so a swipe only moves the line instead of rebuilding the page.
                fun left() = androidx.compose.ui.unit.lerp(positions[0].left, positions[1].left, (page + offset()).coerceIn(0f, 1f))
                Box(
                    Modifier.fillMaxWidth().wrapContentSize(Alignment.BottomStart).offset { androidx.compose.ui.unit.IntOffset((left() + 24.dp).roundToPx(), 0) }.width(positions[0].width - 48.dp).height(3.dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(MaterialTheme.colorScheme.primary),
                )
            }
        },
        divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) },
    ) {
        titles.forEachIndexed { i, (label, icon) ->
            Tab(
                selected = page == i, onClick = { onSelect(i) },
                text = { Text(label, style = MaterialTheme.typography.titleSmall) },
                icon = { Icon(icon, null, Modifier.size(20.dp)) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** How a coloured box is painted (UI Designer's recipe). */
class BoxPaint(val brush: Brush, val base: Color, val on: Color, val border: Color?, val elevation: androidx.compose.ui.unit.Dp)

@Composable
fun boxPaint(c: Color): BoxPaint {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val start = if (dark) androidx.compose.ui.graphics.lerp(c, Color.Black, 0.12f) else c
    val end = androidx.compose.ui.graphics.lerp(c, Color.Black, if (dark) 0.28f else 0.14f)
    val on = com.tickit.app.ui.theme.contentOn(androidx.compose.ui.graphics.lerp(start, end, 0.5f))
    val lum = c.luminance()
    val needsEdge = (!dark && lum > 0.85f) || (dark && lum < 0.04f)
    return BoxPaint(
        Brush.linearGradient(listOf(start, end)), start, on,
        if (needsEdge) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f) else null,
        if (dark) 0.dp else 2.dp,
    )
}

val WeeklyColor = Color(0xFF0C7F7E)
val MonthlyColor = Color(0xFFBE185D)

/** Weekly / Monthly card at the top of the home page. */
@Composable
fun PeriodCard(
    title: String, icon: ImageVector, color: Color, tasks: List<Task>, resetText: String,
    modifier: Modifier = Modifier, onClick: (TransformOrigin) -> Unit,
) {
    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    val done = tasks.count { it.done }
    val total = tasks.size
    val progress by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, spring(stiffness = Spring.StiffnessLow), label = "period")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    val paint = boxPaint(color)
    val on = paint.on
    Surface(
        onClick = { onClick(origin) },
        interactionSource = interaction,
        shape = MaterialTheme.shapes.large,
        color = paint.base, contentColor = on, shadowElevation = paint.elevation,
        border = paint.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
        modifier = modifier.scale(scale).onGloballyPositioned { c ->
            val root = c.findRootCoordinates().size
            val centre = c.boundsInRoot().center
            if (root.width > 0 && root.height > 0) origin = TransformOrigin(centre.x / root.width, centre.y / root.height)
        },
    ) {
        Column(Modifier.background(paint.brush).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(on.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = on, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.weight(1f))
                androidx.compose.animation.AnimatedVisibility(
                    total > 0 && done == total,
                    enter = androidx.compose.animation.scaleIn(spring(Spring.DampingRatioMediumBouncy)) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut(),
                ) { Icon(Icons.Rounded.CheckCircle, "All done", tint = on, modifier = Modifier.size(20.dp)) }
            }
            Spacer(Modifier.height(8.dp))
            val allDone = total > 0 && done == total
            Text(
                when {
                    total == 0 -> "Tap to add"
                    allDone -> if (title == "This week") "All done this week" else "All done this month"
                    else -> "$done of $total ticked"
                },
                style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                color = if (allDone) on else on.copy(alpha = 0.85f),
                fontWeight = if (allDone) androidx.compose.ui.text.font.FontWeight.Bold else null,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress }, color = on, trackColor = on.copy(alpha = 0.25f),
                strokeCap = StrokeCap.Round, drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(resetText, style = MaterialTheme.typography.labelSmall, color = on, maxLines = 1)
        }
    }
}

internal class BoxData(
    val key: String, val name: String, val icon: ImageVector, val color: Color,
    val tasks: List<Task>, val note: String?, val list: TaskList?,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ListBox(b: BoxData, modifier: Modifier, onClick: (TransformOrigin) -> Unit, onLongClick: (() -> Unit)?) {
    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    val left = b.tasks.count { !it.done }
    val done = b.tasks.count { it.done }
    val total = b.tasks.size
    val progress by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, label = "box")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    val haptic = LocalHapticFeedback.current
    val paint = boxPaint(b.color)
    val on = paint.on
    Surface(
        shape = MaterialTheme.shapes.large,
        color = paint.base, contentColor = on,
        shadowElevation = paint.elevation,
        border = paint.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
        modifier = modifier.height(132.dp).scale(scale).onGloballyPositioned { c ->
            val root = c.findRootCoordinates().size
            val centre = c.boundsInRoot().center
            if (root.width > 0 && root.height > 0) origin = TransformOrigin(centre.x / root.width, centre.y / root.height)
        },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(paint.brush)
                .combinedClickable(
                    interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current,
                    onClick = { onClick(origin) },
                    onLongClick = onLongClick?.let { lc -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); lc() } },
                )
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(on.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Icon(b.icon, null, tint = on, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.weight(1f))
                if (left > 0) {
                    Box(Modifier.clip(CircleShape).background(on).padding(horizontal = 9.dp, vertical = 2.dp)) {
                        RollingNumber(left, MaterialTheme.typography.labelLarge,
                            if (on == Color.White) b.color.deepenForWhite() else b.color)
                    }
                }
                // A little reward when a list is cleared.
                androidx.compose.animation.AnimatedVisibility(
                    left == 0 && total > 0,
                    enter = androidx.compose.animation.scaleIn(spring(Spring.DampingRatioMediumBouncy)) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut(),
                ) { Icon(Icons.Rounded.CheckCircle, "All done", tint = on) }
            }
            Spacer(Modifier.weight(1f))
            Text(b.name, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    total == 0 -> b.note ?: "Empty"
                    left == 0 -> "All done ✓"
                    else -> "$done of $total ticked"
                },
                style = MaterialTheme.typography.bodySmall, color = on.copy(alpha = 0.78f), maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress }, color = on, trackColor = on.copy(alpha = 0.25f),
                strokeCap = StrokeCap.Round, drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().height(4.dp),
            )
        }
    }
}

@Composable
internal fun NewListBox(modifier: Modifier, onClick: () -> Unit) {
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
fun ThemePicker(onDismiss: () -> Unit) {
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
