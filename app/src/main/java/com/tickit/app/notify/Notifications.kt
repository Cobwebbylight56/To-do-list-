package com.tickit.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tickit.app.R
import com.tickit.app.data.Priority
import com.tickit.app.data.Task
import com.tickit.app.logic.Format
import com.tickit.app.ui.MainActivity

object Notifications {
    const val CH_REMINDERS = "reminders"
    const val CH_URGENT = "urgent"
    const val CH_NUDGES = "nudges"
    const val CH_SYNC = "sync"
    private const val NUDGE_ID = 42

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_URGENT, "Urgent reminders", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Reminders for things that need doing as soon as possible" },
                NotificationChannel(CH_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Reminders when a task is coming up or due" },
                NotificationChannel(CH_NUDGES, "Check-in nudges", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "A daily round-up of things you haven't checked on" },
                NotificationChannel(CH_SYNC, "Phone sync", NotificationManager.IMPORTANCE_MIN)
                    .apply { description = "Shown while Tickit keeps your list in sync with your other phone"; setShowBadge(false) },
            )
        )
    }

    private fun canPost(context: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(context: Context, taskId: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_TASK_ID, taskId)
        return PendingIntent.getActivity(
            context, (taskId ?: "app").hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun action(context: Context, task: Task, action: String, code: Int): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, task.id)
        return PendingIntent.getBroadcast(
            context, task.id.hashCode() * 10 + code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun notificationId(task: Task) = task.id.hashCode()

    /** [isDue] = true when the due time has arrived ("time to tick it off"). */
    fun showTask(context: Context, task: Task, isDue: Boolean) {
        if (!canPost(context)) return
        val title = if (isDue) "Time to tick off: ${task.title}" else "Coming up: ${task.title}"
        val text = buildString {
            task.dueAt?.let { append(if (isDue) "Due ${Format.time(it)}" else "Due ${Format.whenLabel(it)}") }
            append(" · ${task.priority.label}")
            if (task.notes.isNotBlank()) append("\n${task.notes}")
        }
        val channel = if (task.priority == Priority.URGENT) CH_URGENT else CH_REMINDERS
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context, task.id))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (task.priority == Priority.URGENT) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .addAction(R.drawable.ic_check, "Done", action(context, task, ReminderReceiver.ACTION_DONE, 1))
            .addAction(R.drawable.ic_snooze, "Snooze 1 h", action(context, task, ReminderReceiver.ACTION_SNOOZE, 2))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId(task), n)
        } catch (_: SecurityException) {
        }
    }

    fun cancelTask(context: Context, task: Task) {
        NotificationManagerCompat.from(context).cancel(notificationId(task))
    }

    fun showNudge(context: Context, titles: List<String>) {
        if (!canPost(context) || titles.isEmpty()) return
        val style = NotificationCompat.InboxStyle()
        titles.take(6).forEach { style.addLine(it) }
        if (titles.size > 6) style.setSummaryText("+${titles.size - 6} more")
        val n = NotificationCompat.Builder(context, CH_NUDGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${titles.size} thing${if (titles.size == 1) "" else "s"} need checking on")
            .setContentText(titles.joinToString(", "))
            .setStyle(style)
            .setContentIntent(openApp(context, null))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NUDGE_ID, n)
        } catch (_: SecurityException) {
        }
    }
}
