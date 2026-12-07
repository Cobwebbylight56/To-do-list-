package com.tickit.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tickit.app.TodoApp

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = (context.applicationContext as TodoApp).repo
        val id = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val task = repo.task(id) ?: return
        when (intent.action) {
            ACTION_SHOW -> if (task.isActive) {
                Notifications.showTask(context, task, intent.getBooleanExtra(EXTRA_IS_DUE, false))
            }
            ACTION_DONE -> {
                repo.setDone(id, true)
                Notifications.cancelTask(context, task)
            }
            ACTION_SNOOZE -> {
                repo.snooze(id, 60)
                Notifications.cancelTask(context, task)
            }
        }
    }

    companion object {
        const val ACTION_SHOW = "com.tickit.app.SHOW"
        const val ACTION_DONE = "com.tickit.app.DONE"
        const val ACTION_SNOOZE = "com.tickit.app.SNOOZE"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_IS_DUE = "is_due"
    }
}

/** Alarms are wiped when the phone restarts, so set them again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as TodoApp
        ReminderScheduler(context).syncAll(app.repo.data.value.tasks)
    }
}
