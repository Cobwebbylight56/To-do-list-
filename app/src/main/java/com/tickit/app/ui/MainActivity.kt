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
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
                var showSync by rememberSaveable { mutableStateOf(false) }
                BackHandler(enabled = showSync) { showSync = false }
                AnimatedContent(
                    targetState = showSync,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screen",
                ) { sync ->
                    if (sync) {
                        SyncScreen(vm, onBack = { showSync = false })
                    } else {
                        HomeScreen(
                            vm = vm,
                            openTaskId = openTaskId.value,
                            onOpenedTask = { openTaskId.value = null },
                            onOpenSync = { showSync = true },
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
