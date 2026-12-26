package com.tickit.app.logic

import com.tickit.app.data.Priority
import com.tickit.app.data.Pushy
import com.tickit.app.data.Settings
import com.tickit.app.data.Task
import java.time.Instant
import java.time.ZoneId

/**
 * Decides when to nag again about things that haven't been done.
 * All overdue tasks share one alarm and one notification, so ten late tasks
 * cost no more battery (and make no more noise) than one.
 */
object Nag {
    private const val MIN = 60_000L
    private const val HOUR = 60 * MIN

    /** How long to wait before nagging again, given how late the task already is. */
    fun interval(level: Pushy, lateBy: Long): Long = when (level) {
        Pushy.GENTLE -> Long.MAX_VALUE
        Pushy.FIRM -> if (lateBy < 3 * HOUR) HOUR else 3 * HOUR
        Pushy.RELENTLESS -> if (lateBy < HOUR) 10 * MIN else 30 * MIN
    }

    /** When the task started needing a nag, or null if it never does. */
    fun lateSince(t: Task, level: Pushy): Long? {
        if (level == Pushy.GENTLE || !t.isActive || t.remindBeforeMinutes == null) return null
        // "Do now" tasks without a date count as late once they've been ignored for a while.
        val start = t.dueAt ?: if (t.priority == Priority.URGENT) {
            t.lastCheckedAt + if (level == Pushy.RELENTLESS) 4 * HOUR else 24 * HOUR
        } else return null
        return maxOf(start, t.snoozedUntil ?: start)
    }

    /** Everything the nag at [now] should mention, longest overdue "Do now" first. */
    fun lateTasks(tasks: List<Task>, level: Pushy, now: Long): List<Task> =
        tasks.mapNotNull { t -> lateSince(t, level)?.takeIf { it <= now }?.let { t to it } }
            .sortedWith(compareBy({ it.first.priority.ordinal }, { it.second }))
            .map { it.first }

    /** When the next nag should go off, or null if nothing needs one. */
    fun next(tasks: List<Task>, s: Settings, lastNag: Long, now: Long): Long? {
        val at = tasks.mapNotNull { t ->
            val since = lateSince(t, s.pushy) ?: return@mapNotNull null
            // A dated or snoozed task has already had its own reminder at [since].
            val first = if (t.dueAt != null || t.snoozedUntil != null) since + interval(s.pushy, 0) else since
            if (lastNag >= since) maxOf(lastNag + interval(s.pushy, lastNag - since), first)
            else maxOf(first, lastNag + interval(s.pushy, 0) / 2)
        }.minOrNull() ?: return null
        // Already late (e.g. the phone was off): give it a few minutes rather than going off at once.
        return afterQuiet(if (at <= now) now + 5 * MIN else at, s)
    }

    fun isQuiet(at: Long, s: Settings, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (!s.quietOn || s.quietFrom == s.quietTo) return false
        val t = Instant.ofEpochMilli(at).atZone(zone).toLocalTime()
        val m = t.hour * 60 + t.minute
        return if (s.quietFrom < s.quietTo) m in s.quietFrom until s.quietTo else m >= s.quietFrom || m < s.quietTo
    }

    /** [at], or the end of quiet hours if it falls inside them. */
    fun afterQuiet(at: Long, s: Settings, zone: ZoneId = ZoneId.systemDefault()): Long {
        if (!isQuiet(at, s, zone)) return at
        val z = Instant.ofEpochMilli(at).atZone(zone)
        var end = z.toLocalDate().atTime(s.quietTo / 60, s.quietTo % 60).atZone(zone)
        if (!end.isAfter(z)) end = end.plusDays(1)
        return end.toInstant().toEpochMilli()
    }
}
