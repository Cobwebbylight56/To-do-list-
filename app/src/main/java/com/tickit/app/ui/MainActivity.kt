package com.tickit.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openTaskId.value = intent?.getStringExtra(EXTRA_TASK_ID)
        setContent {
            TickitTheme {
                val askNotifications = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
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
                LaunchedEffect(pending) {
                    if (pending != null && vm.repo.task(pending) != null) {
                        vm.repo.markChecked(pending)
                        editId = pending; editFrom = screen.takeIf { it == "list" } ?: "home"; screen = "edit"
                    }
                    openTaskId.value = null
                }

                BackHandler(enabled = screen == "sync" || screen == "list") { screen = "home" }
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        if (targetState == "home" || (targetState == "list" && initialState == "edit")) {
                            (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
                        } else {
                            (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                        }
                    },
                    label = "screen",
                ) { s ->
                    when (s) {
                        "sync" -> SyncScreen(vm, onBack = { screen = "home" })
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
                            onOpenSync = { screen = "sync" },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openTaskId.value = intent.getStringExtra(EXTRA_TASK_ID)
    }

    companion object {
        const val EXTRA_TASK_ID = "open_task_id"
    }
}
