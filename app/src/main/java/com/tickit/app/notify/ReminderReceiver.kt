package com.tickit.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tickit.app.TodoApp
import com.tickit.app.data.AppSettings
import com.tickit.app.logic.Nag

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as TodoApp
        val repo = app.repo
        val now = System.currentTimeMillis()
        when (intent.action) {
            ACTION_NAG -> {
                val late = Nag.lateTasks(repo.data.value.tasks, AppSettings.state.value.pushy, now)
                if (late.isNotEmpty()) {
                    Notifications.showNag(context, late, AppSettings.state.value.pushy, quietly = false)
                    app.scheduler.nagged(now)
                }
                app.reschedule()
            }
            ACTION_RESET -> { repo.refreshRepeating(now); app.reschedule() }
            ACTION_SNOOZE_ALL -> {
                repo.snooze(intent.getStringArrayExtra(EXTRA_TASK_IDS).orEmpty().toList(), 60)
                Notifications.cancelNag(context)
            }
            else -> intent.getStringExtra(EXTRA_TASK_ID)?.let { id -> forTask(context, app, id, intent, now) }
        }
        // Keep the app awake just until the change is saved and the alarms are set.
        val result = goAsync()
        app.afterSaved { result.finish() }
    }

    private fun forTask(context: Context, app: TodoApp, id: String, intent: Intent, now: Long) {
        val task = app.repo.task(id) ?: return
        when (intent.action) {
            ACTION_SHOW -> {
                val isDue = intent.getBooleanExtra(EXTRA_IS_DUE, false)
                if (task.isActive) Notifications.showTask(context, task, isDue && (task.dueAt == null || task.dueAt <= now + 60_000L))
            }
            ACTION_DONE -> {
                app.repo.finishAll(id)
                Notifications.cancelTask(context, id)
                if (intent.getBooleanExtra(EXTRA_FROM_NAG, false)) {
                    val level = AppSettings.state.value.pushy
                    val rest = Nag.lateTasks(app.repo.data.value.tasks, level, now)
                    if (rest.isEmpty()) Notifications.cancelNag(context) else Notifications.showNag(context, rest, level, quietly = true)
                }
            }
            ACTION_SNOOZE -> {
                app.repo.snooze(listOf(id), 60)
                Notifications.cancelTask(context, id)
            }
        }
    }

    companion object {
        const val ACTION_SHOW = "com.tickit.app.SHOW"
        const val ACTION_DONE = "com.tickit.app.DONE"
        const val ACTION_SNOOZE = "com.tickit.app.SNOOZE"
        const val ACTION_SNOOZE_ALL = "com.tickit.app.SNOOZE_ALL"
        const val ACTION_NAG = "com.tickit.app.NAG"
        const val ACTION_RESET = "com.tickit.app.RESET"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_TASK_IDS = "task_ids"
        const val EXTRA_IS_DUE = "is_due"
        const val EXTRA_FROM_NAG = "from_nag"
    }
}

/** Alarms are wiped when the phone restarts. Starting the app sets them again (see TodoApp). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as TodoApp
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // Anything that came due while the phone was off would otherwise never be mentioned.
            val now = System.currentTimeMillis()
            app.repo.data.value.tasks
                .filter { it.isActive && it.remindBeforeMinutes != null && it.dueAt != null && it.dueAt in (now - 12 * 3_600_000L)..now }
                .filter { (it.snoozedUntil ?: 0L) <= now }
                .take(5).forEach { Notifications.showTask(context, it, isDue = true) }
        }
        val result = goAsync()
        app.reschedule()
        app.afterSaved { result.finish() }
    }
}
