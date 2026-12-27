package com.tickit.app

import android.app.Application
import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.tickit.app.data.Priority
import com.tickit.app.data.Repeat
import com.tickit.app.data.Task
import com.tickit.app.data.Step
import com.tickit.app.data.TaskList
import com.tickit.app.data.TodoData
import com.tickit.app.data.TodoRepository
import com.tickit.app.ui.HomeScreen
import com.tickit.app.ui.ListScreen
import com.tickit.app.ui.TaskEditorScreen
import com.tickit.app.ui.TodoViewModel
import com.tickit.app.ui.theme.TickitTheme
import com.tickit.app.ui.theme.AppTheme
import com.tickit.app.ui.theme.DarkStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.tickit.app.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tickit.app.ui.ColorWheel
import com.tickit.app.ui.FavouriteColorsRow
import com.tickit.app.ui.Hsl
import com.tickit.app.ui.theme.FavouriteColors
import com.tickit.app.ui.theme.contentOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.CalendarMonth
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Renders the main screens with sample tasks, no phone needed.
 * `./gradlew recordPaparazziDebug` saves PNGs to app/src/test/snapshots/images.
 */
class Screenshots {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6.copy(softButtons = false), maxPercentDifference = 0.1)

    private fun sampleVm(): TodoViewModel {
        val file = File.createTempFile("tickit", ".json").apply { delete() }
        val repo = TodoRepository(file)
        val now = System.currentTimeMillis()
        val h = 3_600_000L
        val house = TaskList(id = "house", name = "House", colorIndex = 2, icon = "house")
        val car = TaskList(id = "car", name = "Car", colorIndex = 0, icon = "car")
        val shop = TaskList(id = "shop", name = "Shopping", colorIndex = 4, icon = "shop")
        val garden = TaskList(id = "garden", name = "Garden", icon = "garden", customColor = 0xFF8BC34AL) // picked on the colour wheel
        fun t(title: String, p: Priority, due: Long?, list: String = TodoData.MAIN_LIST_ID, done: Boolean = false, repeat: Repeat = Repeat.NONE, checked: Long = now, notes: String = "") =
            Task(listId = list, title = title, priority = p, dueAt = due, done = done, doneAt = if (done) now else null, repeat = repeat, lastCheckedAt = checked, notes = notes, createdAt = now)
        repo.update {
            TodoData(
                lists = listOf(TaskList(id = TodoData.MAIN_LIST_ID, name = "My tasks", updatedAt = 0), house, car, shop, garden),
                tasks = listOf(
                    t("Pay the electric bill", Priority.URGENT, now - 2 * h, notes = "Account number is on the fridge"),
                    t("Pick up prescription", Priority.SOON, now + 3 * h),
                    t("Book MOT for the car", Priority.CAN_WAIT, now + 30 * h, list = "car"),
                    t("Call the dentist", Priority.URGENT, null),
                    t("Paint the hallway", Priority.SOON, now + 6 * 24 * h, list = "house").copy(
                        steps = listOf(Step(text = "Buy paint and brushes", done = true), Step(text = "Fill the cracks"), Step(text = "Two coats")),
                    ),
                    t("Clean the kitchen", Priority.SOON, null, list = "house", done = true),
                    t("Fix the leaky tap", Priority.SOON, null, list = "house").copy(
                        steps = listOf(
                            Step(text = "Turn the water off", done = true),
                            Step(text = "Take the tap apart", done = true),
                            Step(text = "Buy a new washer", addedLater = true),
                            Step(text = "Pipe is cracked - call a plumber", addedLater = true),
                        ),
                    ),
                    t("Mow the lawn", Priority.CAN_WAIT, null, list = "garden").copy(started = true),
                    t("Buy milk and bread", Priority.URGENT, null, list = "shop"),
                    t("Birthday present for Sam", Priority.SOON, now + 9 * 24 * h, checked = now - 5 * 24 * h),
                    t("Wash up", Priority.SOON, null, repeat = Repeat.DAILY, done = true),
                    t("Feed the dog", Priority.SOON, now - h / 2, repeat = Repeat.DAILY),
                    t("Wipe down the kitchen", Priority.SOON, null, repeat = Repeat.DAILY),
                    t("Fit the CCTV cameras", Priority.URGENT, null, list = "house").copy(createdAt = now - 20 * 24 * h),
                    t("Fix the gutter", Priority.SOON, null, list = "house").copy(why = "Water is getting into the wall", createdAt = now - 30 * 24 * h),
                    t("Put the bins out", Priority.SOON, null, repeat = Repeat.WEEKLY, done = true),
                    t("Water the plants", Priority.CAN_WAIT, null, repeat = Repeat.WEEKLY),
                    t("Pay the rent", Priority.URGENT, null, repeat = Repeat.MONTHLY),
                    t("Sort old photos", Priority.SOMEDAY, null),
                ) + listOf(1, 1, 2, 3, 3, 3, 4).mapIndexed { i, daysAgo ->
                    // Finished earlier this week, for the Progress page.
                    val at = now - daysAgo * 24 * h
                    if (at < com.tickit.app.logic.Repeats.periodStart(Repeat.WEEKLY, now)) null
                    else t("Done earlier $i", Priority.SOON, null, list = if (i % 2 == 0) "house" else "car", done = true).copy(doneAt = at, archived = true)
                }.filterNotNull(),
            )
        }
        return TodoViewModel(Application(), repo).apply { homeIntroPlayed = true }
    }

    private fun shot(name: String, dark: Boolean = false, theme: AppTheme = AppTheme.TANGERINE, style: DarkStyle = DarkStyle.CHARCOAL, content: @Composable () -> Unit) {
        if (dark) paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6.copy(softButtons = false, nightMode = NightMode.NIGHT))
        paparazzi.snapshot(name) { TickitTheme(theme, style) { content() } }
    }

    @Test fun darkMidnight() {
        val vm = sampleVm()
        shot("dark_midnight", dark = true, style = DarkStyle.MIDNIGHT) { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) }
    }

    @Test fun darkBlack() {
        val vm = sampleVm()
        shot("dark_black", dark = true, style = DarkStyle.BLACK) { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) }
    }

    @Test fun darkCharcoalList() {
        val vm = sampleVm()
        vm.selectedView.value = TodoViewModel.ALL
        shot("dark_charcoal_list", dark = true) { ListScreen(vm, {}, {}, { _, _, _ -> }) }
    }

    @Test fun darkLagoonMidnight() {
        val vm = sampleVm()
        shot("dark_lagoon_midnight", dark = true, theme = AppTheme.LAGOON, style = DarkStyle.MIDNIGHT) { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) }
    }

    @Test fun home() {
        val vm = sampleVm()
        shot("home") { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) }
    }

    @Test fun pullToRefresh() {
        val vm = sampleVm()
        com.tickit.app.sync.PairStore.loadForPreview("me", com.tickit.app.sync.Partner("you", "Galaxy S23", "k"), System.currentTimeMillis() - 60_000L)
        shot("pull_to_refresh") { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}, previewRefreshing = true) }
    }

    @Test fun homeDark() {
        val vm = sampleVm()
        shot("home_dark", dark = true) { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) }
    }

    @Test fun houseList() {
        val vm = sampleVm()
        vm.selectedView.value = "house"
        shot("list_house") { ListScreen(vm, {}, {}, { _, _, _ -> }) }
    }

    @Test fun allList() {
        val vm = sampleVm()
        vm.selectedView.value = TodoViewModel.ALL
        shot("list_all") { ListScreen(vm, {}, {}, { _, _, _ -> }) }
    }

    @Test fun weekly() {
        val vm = sampleVm()
        vm.selectedView.value = TodoViewModel.WEEKLY
        shot("list_weekly") { ListScreen(vm, {}, {}, { _, _, _ -> }) }
    }

    @Test fun editor() {
        val vm = sampleVm()
        val data = vm.repo.data.value
        val task = data.tasks.first { it.title == "Book MOT for the car" }
        shot("editor") {
            TaskEditorScreen(task, "", Repeat.NONE, data.visibleLists.filter { it.id != TodoData.MAIN_LIST_ID }, TodoData.MAIN_LIST_ID, data.currentTasks, {}, {}, {})
        }
    }

    @Test fun themeLagoon() {
        val vm = sampleVm()
        shot("theme_lagoon", theme = AppTheme.LAGOON) { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) }
    }

    @Test fun themeBerry() {
        val vm = sampleVm()
        shot("theme_berry", theme = AppTheme.BERRY) { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) }
    }

    @Test fun themeMeadow() {
        val vm = sampleVm()
        shot("theme_meadow", theme = AppTheme.MEADOW) { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) }
    }

    @Test fun themeSky() {
        val vm = sampleVm()
        shot("theme_sky", theme = AppTheme.SKY) { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) }
    }

    @Test fun editorSteps() {
        val vm = sampleVm()
        val data = vm.repo.data.value
        val task = data.tasks.first { it.title == "Fix the leaky tap" }
        shot("editor_steps") {
            TaskEditorScreen(task, "", Repeat.NONE, data.visibleLists.filter { it.id != TodoData.MAIN_LIST_ID }, TodoData.MAIN_LIST_ID, data.currentTasks, {}, {}, {})
        }
    }

    @Test fun colourWheel() {
        FavouriteColors.preview(listOf(0xFF8BC34AL, 0xFF00897BL, 0xFFFF7043L, 0xFF5E35B1L, 0xFFF9A825L, 0xFFEC407AL))
        shot("colour_wheel") {
            var hsl by remember { mutableStateOf(Hsl(88f, 0.5f, 0.68f)) }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(24.dp)) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Edit list", style = MaterialTheme.typography.headlineSmall)
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(hsl.toColor()).padding(horizontal = 14.dp, vertical = 10.dp),
                        ) { Text("Garden", color = contentOn(hsl.toColor()), style = MaterialTheme.typography.titleMedium) }
                        ColorWheel(hsl, { hsl = it }, Modifier.fillMaxWidth())
                        FavouriteColorsRow(hsl.toColor()) { hsl = Hsl.of(it) }
                    }
                }
            }
        }
    }

    @Test fun progressPage() {
        val vm = sampleVm()
        shot("progress") { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}, startPage = 1) }
    }

    private fun boxes(dark: Boolean) {
        if (dark) paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6.copy(softButtons = false, nightMode = NightMode.NIGHT))
        val vm = sampleVm()
        val cur = vm.repo.data.value.currentTasks
        val lists = vm.repo.data.value.visibleLists.filter { it.id != TodoData.MAIN_LIST_ID } +
            TaskList(id = "pale", name = "Baby things", icon = "gift", customColor = 0xFFF3F6FFL) +
            TaskList(id = "ink", name = "Work", icon = "work", customColor = 0xFF101114L)
        val data = buildList {
            add(com.tickit.app.ui.BoxData(TodoViewModel.ALL, "All tasks", androidx.compose.material.icons.Icons.Rounded.Star, Color(0xFFC2410C), cur, null, null))
            lists.forEach { l ->
                add(com.tickit.app.ui.BoxData(l.id, l.name, com.tickit.app.ui.Symbols.of(l.icon).icon, com.tickit.app.ui.theme.listColor(l),
                    com.tickit.app.ui.tasksFor(l.id, cur).ifEmpty { listOf(Task(listId = l.id, title = "x"), Task(listId = l.id, title = "y", done = true)) }, null, l))
            }
        }
        paparazzi.snapshot(if (dark) "boxes_dark" else "boxes") {
            TickitTheme(AppTheme.TANGERINE, DarkStyle.CHARCOAL) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("YOUR LISTS", style = com.tickit.app.ui.theme.SectionLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        (data + listOf(null)).chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { b ->
                                    if (b == null) com.tickit.app.ui.NewListBox(Modifier.weight(1f)) {}
                                    else com.tickit.app.ui.ListBox(b, Modifier.weight(1f), onClick = {}, onLongClick = null)
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun listBoxes() = boxes(false)
    @Test fun listBoxesDark() = boxes(true)

    @Test fun intro1() = shot("intro_1") { com.tickit.app.ui.IntroScreen(0.3f) }
    @Test fun intro2() = shot("intro_2") { com.tickit.app.ui.IntroScreen(0.52f) }
    @Test fun intro3() = shot("intro_3") { com.tickit.app.ui.IntroScreen(0.74f) }

    @Test fun appIcon() {
        shot("app_icon") {
            Box(Modifier.fillMaxSize().background(Color(0xFFEDE7E3)), contentAlignment = Alignment.Center) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(androidx.compose.foundation.shape.CircleShape, androidx.compose.foundation.shape.RoundedCornerShape(30)).forEach { shape ->
                        Box(Modifier.size(150.dp).clip(shape)) {
                            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_background), null, Modifier.fillMaxSize())
                            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }

    @Test fun pairedPhone() {
        val vm = sampleVm()
        com.tickit.app.sync.PairStore.loadForPreview("me", com.tickit.app.sync.Partner("you", "Galaxy S23", "k"), System.currentTimeMillis() - 120_000L)
        shot("sync_paired") {
            com.tickit.app.ui.Backdrop {
                Column(Modifier.padding(16.dp).padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Sync with another phone", style = MaterialTheme.typography.titleLarge)
                    com.tickit.app.ui.AutoSyncCard(vm, com.tickit.app.sync.PairStore.partner.value!!, {},
                        previewState = com.tickit.app.sync.AutoState.Connected("Galaxy S23"),
                        previewNote = com.tickit.app.sync.SyncNote("Galaxy S23", 2, 1, "2 new, 1 changed"))
                    com.tickit.app.ui.AutoSyncCard(vm, com.tickit.app.sync.PairStore.partner.value!!, {},
                        previewState = com.tickit.app.sync.AutoState.Looking)
                }
            }
        }
    }

    @org.junit.After fun clearPairing() = com.tickit.app.sync.PairStore.loadForPreview("me", null)

    // ---- 2.2: setup, settings and calendar ----

    private val registry = object : androidx.activity.result.ActivityResultRegistryOwner {
        override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) = Unit
        }
    }

    private fun page(name: String, dark: Boolean = false, settings: com.tickit.app.data.Settings = com.tickit.app.data.Settings(), content: @Composable () -> Unit) {
        com.tickit.app.data.AppSettings.preview(settings)
        shot(name, dark) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides registry, content = content)
        }
        com.tickit.app.data.AppSettings.preview(com.tickit.app.data.Settings())
    }

    private val connected = com.tickit.app.data.Settings(pushy = com.tickit.app.data.Pushy.FIRM, calendarId = 1, calendarName = "My calendar", setupDone = true)

    private fun events(): List<com.tickit.app.calendar.CalEvent> {
        val soon = System.currentTimeMillis() + 3 * 3_600_000L
        return listOf(
            com.tickit.app.calendar.CalEvent("Sam's school trip", soon, soon + 1, true, 0x2E9E5B, 1),
            com.tickit.app.calendar.CalEvent("Haircut", soon, soon + 3_600_000L, false, 0x1D4ED8, 2),
        )
    }

    @Test fun setupPushy() { val vm = sampleVm(); page("setup1") { com.tickit.app.ui.SetupScreen(vm, {}) } }
    @Test fun setupReminders() { val vm = sampleVm(); page("setup2") { com.tickit.app.ui.SetupScreen(vm, {}, previewStep = 1) } }
    @Test fun setupCalendar() { val vm = sampleVm(); page("setup3") { com.tickit.app.ui.SetupScreen(vm, {}, previewStep = 2) } }
    @Test fun setupDone() { val vm = sampleVm(); page("setup4", settings = connected) { com.tickit.app.ui.SetupScreen(vm, {}, previewStep = 3) } }
    @Test fun settingsPage() { val vm = sampleVm(); page("settings", settings = connected) { com.tickit.app.ui.SettingsScreen(vm, {}, {}, {}) } }
    @Test fun settingsDark() { val vm = sampleVm(); page("settings_dark", dark = true, settings = connected) { com.tickit.app.ui.SettingsScreen(vm, {}, {}, {}) } }
    @Test fun homeCalendar() { val vm = sampleVm(); page("home_calendar", settings = connected) { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}, previewEvents = events()) } }
    @Test fun editorCalendar() {
        val data = sampleVm().repo.data.value
        val task = data.tasks.first { it.title == "Pick up prescription" }.copy(notes = "")
        page("editor_calendar", settings = connected) {
            TaskEditorScreen(task, "", Repeat.NONE, emptyList(), TodoData.MAIN_LIST_ID, data.currentTasks, {}, {}, {}, previewEvents = events().drop(1))
        }
    }

    private fun tall(dark: Boolean = false, width: Int = 1080) = paparazzi.unsafeUpdateConfig(
        DeviceConfig.PIXEL_6.copy(softButtons = false, screenWidth = width, screenHeight = 3700, nightMode = if (dark) NightMode.NIGHT else NightMode.NOTNIGHT))

    @Test fun frontPage() { tall(); val vm = sampleVm(); shot("front") { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) } }
    @Test fun frontPageNarrow() { tall(width = 945); val vm = sampleVm(); shot("front_narrow") { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) } }
    @Test fun routinesDark() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6.copy(softButtons = false, nightMode = NightMode.NIGHT))
        val now = System.currentTimeMillis()
        val tasks = sampleVm().repo.data.value.currentTasks
        shot("routines") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                com.tickit.app.ui.RoutinesCard(tasks, now, {}, {}, {}, {}, startWith = Repeat.WEEKLY)
                com.tickit.app.ui.RoutinesCard(tasks.map { if (it.repeat == Repeat.DAILY) it.copy(done = true) else it }, now, {}, {}, {}, {}, startWith = Repeat.DAILY)
                com.tickit.app.ui.RoutinesCard(emptyList(), now, {}, {}, {}, {})
            }
        }
    }
    @Test fun editorWhy() {
        val data = sampleVm().repo.data.value
        tall()
        shot("editor_why") {
            TaskEditorScreen(data.tasks.first { it.title == "Fix the gutter" }, "", Repeat.NONE, emptyList(), TodoData.MAIN_LIST_ID, data.currentTasks, {}, {}, {})
        }
    }
}
