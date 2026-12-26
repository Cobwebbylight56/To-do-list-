package com.tickit.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tickit.app.data.Repeat
import com.tickit.app.data.TodoData
import com.tickit.app.ui.theme.TickitTheme

class MainActivity : ComponentActivity() {
    private val vm: TodoViewModel by viewModels()
    private val openTaskId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val firstStart = savedInstanceState == null
        enableEdgeToEdge()
        if (firstStart) openTaskId.value = intent?.getStringExtra(EXTRA_TASK_ID)
        setContent {
            val theme by com.tickit.app.ui.theme.ThemeStore.theme.collectAsStateWithLifecycle()
            val darkStyle by com.tickit.app.ui.theme.ThemeStore.darkStyle.collectAsStateWithLifecycle()
            TickitTheme(theme, darkStyle) {
                val data by vm.repo.data.collectAsStateWithLifecycle()

                // Which page is showing: "home", "list", "sync" or "edit".
                var screen by rememberSaveable { mutableStateOf("home") }
                var editId by rememberSaveable { mutableStateOf<String?>(null) }
                var newTitle by rememberSaveable { mutableStateOf("") }
                var newListId by rememberSaveable { mutableStateOf(TodoData.MAIN_LIST_ID) }
                var newRepeat by rememberSaveable { mutableStateOf(Repeat.NONE) }
                // Where the edit page goes back to: "home" or "list".
                var editFrom by rememberSaveable { mutableStateOf("home") }

                // Tapping a notification opens that task.
                val pending = openTaskId.value
                // If something is being edited, that page is asked to close first (see leaveNow below).
                LaunchedEffect(pending, screen) {
                    if (pending != null && screen == "edit") {
                        if (editId == pending) openTaskId.value = null
                        return@LaunchedEffect
                    }
                    if (pending != null && vm.repo.task(pending) != null) {
                        vm.repo.markChecked(pending)
                        editId = pending; editFrom = screen.takeIf { it == "list" } ?: "home"; screen = "edit"
                    }
                    openTaskId.value = null
                }

                BackHandler(enabled = screen == "settings" || screen == "list") { screen = "home" }
                BackHandler(enabled = screen == "sync") { screen = "settings" }
                val settings by com.tickit.app.data.AppSettings.state.collectAsStateWithLifecycle()
                var setupAgain by rememberSaveable { mutableStateOf(false) }
                // The welcome animation plays once on a fresh start, never with animations turned off.
                val reduceMotion = com.tickit.app.ui.theme.LocalReduceMotion.current
                var showIntro by rememberSaveable { mutableStateOf(firstStart && !reduceMotion) }
                Box(Modifier.fillMaxSize()) {
                if (!settings.setupDone || setupAgain) SetupScreen(vm, onDone = { setupAgain = false }) else AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        val origin = vm.openOrigin.value
                        if (initialState == "home" && targetState == "list") {
                            // The list zooms out of the box you tapped.
                            (scaleIn(tween(340, easing = FastOutSlowInEasing), initialScale = 0.55f, transformOrigin = origin) + fadeIn(tween(180))) togetherWith
                                (fadeOut(tween(150)) + scaleOut(targetScale = 0.95f))
                        } else if (initialState == "list" && targetState == "home") {
                            // ...and shrinks back into it.
                            ((fadeIn(tween(220)) + scaleIn(initialScale = 0.95f)) togetherWith
                                (scaleOut(tween(280), targetScale = 0.55f, transformOrigin = origin) + fadeOut(tween(220))))
                                .apply { targetContentZIndex = -1f }
                        } else if (targetState == "home" || (targetState == "list" && initialState == "edit")) {
                            (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
                        } else {
                            (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                        }
                    },
                    label = "screen",
                ) { s ->
                    when (s) {
                        "sync" -> SyncScreen(vm, onBack = { screen = "settings" })
                        "settings" -> SettingsScreen(
                            vm, onBack = { screen = "home" }, onOpenSync = { screen = "sync" },
                            onRunSetup = { screen = "home"; setupAgain = true },
                        )
                        "edit" -> {
                            val existing = editId?.let { id -> data.tasks.firstOrNull { it.id == id } }
                            TaskEditorScreen(
                                existing = existing,
                                initialTitle = newTitle,
                                initialRepeat = newRepeat,
                                lists = data.visibleLists.filter { it.id != TodoData.MAIN_LIST_ID },
                                defaultListId = newListId,
                                allTasks = data.currentTasks,
                                onClose = { screen = editFrom },
                                onSave = { vm.repo.upsertTask(it); screen = editFrom },
                                onDelete = { vm.repo.deleteTask(it.id); screen = editFrom },
                                calendar = vm.calendar,
                                leaveNow = pending != null && pending != editId,
                                onStay = { openTaskId.value = null },
                            )
                        }
                        "list" -> ListScreen(
                            vm = vm,
                            onBack = { screen = "home" },
                            onEdit = { t -> editId = t.id; newTitle = ""; editFrom = "list"; screen = "edit" },
                            onNew = { title, listId, repeat ->
                                editId = null; newTitle = title; newListId = listId; newRepeat = repeat; editFrom = "list"; screen = "edit"
                            },
                        )
                        else -> HomeScreen(
                            vm = vm,
                            onOpenView = { key -> vm.selectedView.value = key; screen = "list" },
                            onEdit = { t -> editId = t.id; newTitle = ""; editFrom = "home"; screen = "edit" },
                            onNew = { title, listId, repeat ->
                                editId = null; newTitle = title; newListId = listId; newRepeat = repeat; editFrom = "home"; screen = "edit"
                            },
                            onOpenSettings = { screen = "settings" },
                        )
                    }
                }
                if (showIntro) IntroOverlay(onDone = { showIntro = false })
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Syncing only runs while Tickit is on screen; it all switches off in onStop.
        val app = application as com.tickit.app.TodoApp
        app.autoSync.setForeground(true)
        // Pick up anything moved in the calendar, and set alarms again if permission changed.
        app.calendar.refresh()
        app.reschedule()
    }

    override fun onStop() {
        (application as com.tickit.app.TodoApp).autoSync.setForeground(false)
        super.onStop()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge() // light or dark status bar icons after switching dark mode
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openTaskId.value = intent.getStringExtra(EXTRA_TASK_ID)
    }

    companion object {
        const val EXTRA_TASK_ID = "open_task_id"
    }
}
