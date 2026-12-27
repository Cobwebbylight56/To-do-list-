package com.tickit.app.logic

import com.tickit.app.data.Repeat
import com.tickit.app.data.Task
import java.util.Calendar

/** Clears the ticks on everyday tasks at midnight, on weekly tasks every Monday and on monthly tasks on the 1st. */
object Repeats {
    private fun cal(t: Long) = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY
        timeInMillis = t
    }

    /** Start (midnight) of the week or month that [now] is in. */
    fun periodStart(repeat: Repeat, now: Long): Long {
        val c = cal(now)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        when (repeat) {
            Repeat.DAILY -> Unit
            Repeat.WEEKLY -> {
                val back = (c.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
                c.add(Calendar.DAY_OF_YEAR, -back)
            }
            Repeat.MONTHLY -> c.set(Calendar.DAY_OF_MONTH, 1)
            Repeat.NONE -> return Long.MIN_VALUE
        }
        return c.timeInMillis
    }

    /** When the ticks will next clear. */
    fun nextReset(repeat: Repeat, now: Long): Long {
        val c = cal(periodStart(repeat, now))
        when (repeat) {
            Repeat.DAILY -> c.add(Calendar.DAY_OF_YEAR, 1)
            Repeat.WEEKLY -> c.add(Calendar.WEEK_OF_YEAR, 1)
            Repeat.MONTHLY -> c.add(Calendar.MONTH, 1)
            Repeat.NONE -> return Long.MAX_VALUE
        }
        return c.timeInMillis
    }

    /** "Resets Monday", "Resets tomorrow", "Resets on the 1st"... */
    fun resetLabel(repeat: Repeat, now: Long): String {
        if (repeat == Repeat.NONE) return ""
        // Count calendar days, not 24-hour blocks: Saturday to Monday is two days, whatever the time.
        val zone = java.time.ZoneId.systemDefault()
        fun day(t: Long) = java.time.Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        val days = java.time.temporal.ChronoUnit.DAYS.between(day(now), day(nextReset(repeat, now)))
        return when {
            days <= 1 -> "Starts again tomorrow"
            repeat == Repeat.WEEKLY -> "Starts again Monday"
            else -> "Starts again on the 1st"
        }
    }

    private fun step(repeat: Repeat, t: Long): Long {
        val c = cal(t)
        when (repeat) {
            Repeat.DAILY -> c.add(Calendar.DAY_OF_YEAR, 1)
            Repeat.WEEKLY -> c.add(Calendar.WEEK_OF_YEAR, 1)
            else -> c.add(Calendar.MONTH, 1)
        }
        return c.timeInMillis
    }

    /** The task as it should be now, or null if nothing needs changing. */
    fun refresh(task: Task, now: Long): Task? {
        if (task.repeat == Repeat.NONE || task.deleted) return null
        val start = periodStart(task.repeat, now)
        var t = task
        if (t.done && (t.doneAt ?: 0L) < start) {
            t = t.copy(
                done = false, doneAt = null, archived = false, lastCheckedAt = start,
                pastDone = (t.pastDone + listOfNotNull(t.doneAt)).takeLast(31), started = false, snoozedUntil = null,
                // Last week's surprises go; the usual steps are unticked.
                steps = t.steps.filterNot { it.addedLater }.map { it.copy(done = false) },
            )
        }
        // A due time from an earlier week/month moves on to this one.
        var due = t.dueAt
        if (due != null && due < start) {
            while (due!! < start) due = step(t.repeat, due)
            t = t.copy(dueAt = due)
        }
        return if (t == task) null else t
    }
}
