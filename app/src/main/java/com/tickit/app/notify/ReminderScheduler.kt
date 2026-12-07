package com.tickit.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tickit.app.data.Task

/** Sets an alarm for each task's reminder and for its due time. */
class ReminderScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun syncAll(tasks: List<Task>) {
        val now = System.currentTimeMillis()
        for (t in tasks) {
            val remindAt = t.remindAt
            val dueAt = t.dueAt
            if (t.isActive && remindAt != null && remindAt > now && remindAt != dueAt) {
                set(t, remindAt, isDue = false)
            } else cancel(t, isDue = false)

            if (t.isActive && dueAt != null && dueAt > now && t.remindBeforeMinutes != null) {
                set(t, dueAt, isDue = true)
            } else cancel(t, isDue = true)

            if (!t.isActive) Notifications.cancelTask(context, t)
        }
    }

    private fun pending(t: Task, isDue: Boolean, flags: Int): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_SHOW)
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, t.id)
            .putExtra(ReminderReceiver.EXTRA_IS_DUE, isDue)
        return PendingIntent.getBroadcast(
            context, t.id.hashCode() * 10 + if (isDue) 4 else 3, intent,
            flags or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun set(t: Task, at: Long, isDue: Boolean) {
        val pi = pending(t, isDue, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        val exactAllowed = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        try {
            if (exactAllowed) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancel(t: Task, isDue: Boolean) {
        pending(t, isDue, PendingIntent.FLAG_NO_CREATE)?.let { alarms.cancel(it); it.cancel() }
    }
}
