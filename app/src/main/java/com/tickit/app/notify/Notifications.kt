package com.tickit.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tickit.app.R
import com.tickit.app.data.AppSettings
import com.tickit.app.data.Priority
import com.tickit.app.data.Pushy
import com.tickit.app.data.Task
import com.tickit.app.logic.Format
import com.tickit.app.ui.MainActivity

object Notifications {
    const val CH_REMINDERS = "reminders"
    const val CH_URGENT = "urgent"
    const val CH_NUDGES = "nudges"
    const val CH_FIRM = "nag_firm"
    const val CH_RELENTLESS = "nag_relentless"
    private const val NUDGE_ID = 42
    private const val NAG_ID = 43
    private const val TEST_ID = 44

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
                NotificationChannel(CH_FIRM, "Still not done (Firm)", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Repeats while something is overdue"; enableVibration(true) },
                NotificationChannel(CH_RELENTLESS, "Still not done (Relentless)", NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        description = "Alarm sound that repeats until it's done, even on silent"
                        setSound(
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                        )
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 900)
                    },
            )
        )
        // Older versions had a "Phone sync" notification for background syncing; that's gone now.
        nm.deleteNotificationChannel("sync")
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

    private fun notificationId(taskId: String) = taskId.hashCode()

    /** [isDue] = true when the due time has arrived ("time to tick it off"). */
    fun showTask(context: Context, task: Task, isDue: Boolean) {
        if (!canPost(context)) return
        val title = if (isDue) "Time to tick off: ${task.title}" else "Coming up: ${task.title}"
        val text = buildString {
            task.dueAt?.let { append(if (isDue) "Due ${Format.time(it)}" else "Due ${Format.whenLabel(it)}") }
            if (isNotEmpty()) append(" · ")
            append(task.priority.label)
            if (task.notes.isNotBlank()) append("\n${task.notes}")
        }
        val relentless = isDue && AppSettings.state.value.pushy == Pushy.RELENTLESS
        val channel = when {
            relentless -> CH_RELENTLESS
            task.priority == Priority.URGENT -> CH_URGENT
            else -> CH_REMINDERS
        }
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context, task.id))
            .setAutoCancel(true)
            .setCategory(if (relentless) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (relentless || task.priority == Priority.URGENT) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .addAction(R.drawable.ic_check, "Done", action(context, task, ReminderReceiver.ACTION_DONE, 1))
            .addAction(R.drawable.ic_snooze, "Snooze 1 h", action(context, task, ReminderReceiver.ACTION_SNOOZE, 2))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId(task.id), n)
        } catch (_: SecurityException) {
        }
    }

    fun cancelTask(context: Context, taskId: String) = NotificationManagerCompat.from(context).cancel(notificationId(taskId))

    fun cancelNag(context: Context) = NotificationManagerCompat.from(context).cancel(NAG_ID)

    /**
     * One notification for everything that's late. Swiping it away only lasts until the next one;
     * ticking off or snoozing is what stops it. [quietly] updates it without a sound.
     */
    fun showNag(context: Context, late: List<Task>, level: Pushy, quietly: Boolean) {
        if (!canPost(context) || late.isEmpty()) return
        val top = late.first()
        val now = System.currentTimeMillis()
        val lines = late.map { t -> t.title + (t.dueAt?.let { " · due ${Format.relative(it, now)}" } ?: " · Do now") }
        val style = NotificationCompat.InboxStyle()
        lines.take(6).forEach { style.addLine(it) }
        if (late.size > 6) style.setSummaryText("+${late.size - 6} more")
        val done = Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_DONE)
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, top.id).putExtra(ReminderReceiver.EXTRA_FROM_NAG, true)
        val snooze = Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_SNOOZE_ALL)
            .putExtra(ReminderReceiver.EXTRA_TASK_IDS, late.map { it.id }.toTypedArray())
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val shortTitle = if (top.title.length > 18) top.title.take(17).trimEnd() + "…" else top.title
        val n = NotificationCompat.Builder(context, if (level == Pushy.RELENTLESS) CH_RELENTLESS else CH_FIRM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (late.size == 1) "Still not done: ${top.title}" else "${late.size} things still not done")
            .setContentText(if (late.size == 1) top.dueAt?.let { "Due ${Format.whenLabel(it)}" } ?: "You marked this Do now" else late.joinToString(", ") { it.title })
            .apply { if (late.size > 1) setStyle(style) }
            .setContentIntent(openApp(context, top.id.takeIf { late.size == 1 }))
            .setCategory(if (level == Pushy.RELENTLESS) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(level == Pushy.RELENTLESS)
            .setSilent(quietly)
            .addAction(R.drawable.ic_check, if (late.size == 1) "Done" else "Done: $shortTitle", PendingIntent.getBroadcast(context, 9, done, flags))
            .addAction(R.drawable.ic_snooze, if (late.size == 1) "Snooze 1 h" else "Snooze all 1 h", PendingIntent.getBroadcast(context, 10, snooze, flags))
            .build()
        // The nag covers these, so don't leave a separate notification for each as well.
        late.forEach { cancelTask(context, it.id) }
        try {
            NotificationManagerCompat.from(context).notify(NAG_ID, n)
        } catch (_: SecurityException) {
        }
    }

    /** "Try it" in Settings: a pretend overdue task, so the sound is no surprise later. */
    fun showTest(context: Context, level: Pushy) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, when (level) { Pushy.GENTLE -> CH_REMINDERS; Pushy.FIRM -> CH_FIRM; Pushy.RELENTLESS -> CH_RELENTLESS })
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Still not done: Try out Tickit")
            .setContentText("This is just a test. ${level.label} reminders look and sound like this.")
            .setContentIntent(openApp(context, null)).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).build()
        try { NotificationManagerCompat.from(context).notify(TEST_ID, n) } catch (_: SecurityException) { }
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
