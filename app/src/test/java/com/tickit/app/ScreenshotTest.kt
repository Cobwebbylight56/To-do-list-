package com.tickit.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.tickit.app.data.Priority
import com.tickit.app.data.Task
import com.tickit.app.data.TaskList
import com.tickit.app.data.TodoData
import com.tickit.app.ui.HomeScreen
import com.tickit.app.ui.SyncScreen
import com.tickit.app.ui.TaskEditorScreen
import com.tickit.app.ui.TodoViewModel
import com.tickit.app.ui.theme.TickitTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the main screens to PNGs in app/build/screenshots so the design can be checked. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var vm: TodoViewModel

    @Before fun seed() {
        val app = ApplicationProvider.getApplicationContext<TodoApp>()
        val now = System.currentTimeMillis()
        val h = 3_600_000L
        val home = TaskList(id = "home", name = "Home", colorIndex = 2)
        val work = TaskList(id = "work", name = "Work", colorIndex = 1)
        fun t(title: String, p: Priority, due: Long?, list: String = TodoData.MAIN_LIST_ID, notes: String = "", checked: Long = now, done: Boolean = false, dur: Int = 30) =
            Task(listId = list, title = title, priority = p, dueAt = due, notes = notes, lastCheckedAt = checked, done = done, doneAt = if (done) now else null, durationMinutes = dur)
        app.repo.update {
            TodoData(
                lists = listOf(TaskList(id = TodoData.MAIN_LIST_ID, name = "My tasks", updatedAt = 0), home, work),
                tasks = listOf(
                    t("Pay the electric bill", Priority.URGENT, now - 2 * h, notes = "Account no. on the fridge"),
                    t("Pick up prescription", Priority.URGENT, now + h, dur = 60),
                    t("Call the dentist", Priority.URGENT, now + h + 15 * 60_000L),
                    t("Book MOT for the car", Priority.SOON, now + 26 * h),
                    t("Birthday present for Sam", Priority.SOON, null, checked = now - 4 * 24 * h),
                    t("Clear out the garage", Priority.CAN_WAIT, now + 5 * 24 * h, list = "home"),
                    t("Sort old photos", Priority.SOMEDAY, null),
                    t("Water the plants", Priority.SOON, null, done = true),
                    t("Reply to Jo's email", Priority.URGENT, null, list = "work"),
                ),
            )
        }
        vm = TodoViewModel(app)
    }

    @Test fun home() {
        compose.setContent { TickitTheme { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) } }
        compose.onRoot().captureRoboImage("build/screenshots/1_home.png")
    }

    @Config(qualifiers = "+night")
    @Test fun homeDark() {
        compose.setContent { TickitTheme { HomeScreen(vm, {}, {}, { _, _, _ -> }, {}) } }
        compose.onRoot().captureRoboImage("build/screenshots/2_home_dark.png")
    }

    @Test fun editor() {
        val data = vm.repo.data.value
        val task = data.tasks.first { it.title == "Call the dentist" }
        compose.setContent {
            TickitTheme {
                TaskEditorScreen(task, "", com.tickit.app.data.Repeat.NONE, data.visibleLists, TodoData.MAIN_LIST_ID, data.currentTasks, {}, {}, {})
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/3_editor.png")
    }

    @Test fun tapTaskOpensEditor() {
        var opened: String? = null
        compose.setContent { TickitTheme { HomeScreen(vm, {}, { opened = it.title }, { _, _, _ -> }, {}) } }
        compose.onNodeWithText("Book MOT for the car").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertEquals("Book MOT for the car", opened)
    }

    @Test fun sync() {
        compose.setContent { TickitTheme { SyncScreen(vm, {}) } }
        compose.onRoot().captureRoboImage("build/screenshots/4_sync.png")
    }
}
