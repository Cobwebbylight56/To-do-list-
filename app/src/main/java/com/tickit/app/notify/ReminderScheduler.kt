package com.tickit.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tickit.app.data.AppSettings
import com.tickit.app.data.Repeat
import com.tickit.app.data.Task
import com.tickit.app.logic.Nag
import com.tickit.app.logic.Repeats

/**
 * Sets the phone's alarms: each task's reminder, its due time and the end of a snooze, plus one
 * shared alarm for nagging and one for the next weekly/monthly reset. Only alarms that actually
 * changed are touched, so ticking one task doesn't redo all the others.
 */
class ReminderScheduler(context: Context) {
    private val context = context.applicationContext
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("tickit_alarms", Context.MODE_PRIVATE)

    /** Alarm key -> time, as last given to the phone. */
    private var set: Map<String, Long> = emptyMap()
    private var active: Set<String> = emptySet()
    private var exact: Boolean? = null

    @Synchronized
    fun syncAll(tasks: List<Task>) {
        val now = System.currentTimeMillis()
        val want = wanted(tasks, now)
        val exactNow = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        // After a restart of the app, or if permission changed, set everything again.
        val fresh = exact != exactNow
        val old = if (fresh) prefs.getStringSet("keys", emptySet()).orEmpty() else set.keys
        exact = exactNow

        for (key in old - want.keys) pending(key, PendingIntent.FLAG_NO_CREATE)?.let { alarms.cancel(it); it.cancel() }
        for ((key, at) in want) if (fresh || set[key] != at) setAlarm(key, at, exactNow)
        if (old != want.keys) prefs.edit().putStringSet("keys", want.keys.toSet()).apply()
        set = want

        val nowActive = tasks.filter { it.isActive }.map { it.id }.toSet()
        for (id in active - nowActive) Notifications.cancelTask(context, id)
        active = nowActive
        if (Nag.lateTasks(tasks, AppSettings.state.value.pushy, now).isEmpty()) Notifications.cancelNag(context)
    }

    private fun wanted(tasks: List<Task>, now: Long): Map<String, Long> = buildMap {
        for (t in tasks) {
            if (!t.isActive) continue
            t.snoozedUntil?.let { if (it > now) put("$SNOOZE|${t.id}", it) }
            val due = t.dueAt ?: continue
            val remind = t.remindAt ?: continue
            if (remind > now && remind != due) put("$REMIND|${t.id}", remind)
            if (due > now) put("$DUE|${t.id}", due)
        }
        Nag.next(tasks, AppSettings.state.value, prefs.getLong("last_nag", 0L), now)?.let { put(NAG, it) }
        // Clears weekly/monthly ticks on time even if the app isn't opened, so their reminders get set.
        Repeat.entries.filter { r -> r != Repeat.NONE && tasks.any { it.repeat == r && !it.deleted } }
            .minOfOrNull { Repeats.nextReset(it, now) }?.let { put(RESET, it + 60_000L) }
    }

    fun nagged(at: Long) = prefs.edit().putLong("last_nag", at).apply()

    private fun pending(key: String, flags: Int): PendingIntent? {
        val kind = key.substringBefore('|')
        val id = key.substringAfter('|', "")
        val intent = Intent(context, ReminderReceiver::class.java)
        val code = when (kind) {
            NAG -> { intent.action = ReminderReceiver.ACTION_NAG; 7 }
            RESET -> { intent.action = ReminderReceiver.ACTION_RESET; 8 }
            else -> {
                intent.setAction(ReminderReceiver.ACTION_SHOW)
                    .putExtra(ReminderReceiver.EXTRA_TASK_ID, id)
                    .putExtra(ReminderReceiver.EXTRA_IS_DUE, kind != REMIND)
                id.hashCode() * 10 + when (kind) { REMIND -> 3; DUE -> 4; else -> 5 }
            }
        }
        return PendingIntent.getBroadcast(context, code, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun setAlarm(key: String, at: Long, exactAllowed: Boolean) {
        val pi = pending(key, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        try {
            // The reset doesn't need to be to the minute, so let the phone pick a good moment.
            if (exactAllowed && key != RESET) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private companion object {
        const val REMIND = "remind"
        const val DUE = "due"
        const val SNOOZE = "snooze"
        const val NAG = "nag"
        const val RESET = "reset"
    }
}
