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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tickit.app.ui.ColorWheel
import com.tickit.app.ui.FavouriteColorsRow
import com.tickit.app.ui.Hsv
import com.tickit.app.ui.theme.FavouriteColors
import com.tickit.app.ui.theme.contentOn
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
            var hsv by remember { mutableStateOf(Hsv.of(Color(0xFF8BC34A))) }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(24.dp)) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Edit list", style = MaterialTheme.typography.headlineSmall)
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(hsv.toColor()).padding(horizontal = 14.dp, vertical = 10.dp),
                        ) { Text("Garden", color = contentOn(hsv.toColor()), style = MaterialTheme.typography.titleMedium) }
                        ColorWheel(hsv, { hsv = it }, Modifier.fillMaxWidth())
                        FavouriteColorsRow(hsv.toColor()) { hsv = Hsv.of(it) }
                    }
                }
            }
        }
    }

    @Test fun progressPage() {
        val vm = sampleVm()
        shot("progress") { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}, startPage = 1) }
    }
}
