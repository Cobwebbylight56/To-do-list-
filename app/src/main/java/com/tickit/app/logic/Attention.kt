package com.tickit.app.logic

import com.tickit.app.data.Priority
import com.tickit.app.data.Task

enum class AttentionReason(val label: String) {
    OVERDUE("Overdue - tick it off?"),
    DUE_SOON("Due soon"),
    NOT_CHECKED("Not checked on lately"),
}

data class AttentionItem(val task: Task, val reason: AttentionReason)

/** Works out what needs a nudge: overdue items, items due soon, and ones gone quiet. */
object Attention {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    const val DUE_SOON_WINDOW = 2 * HOUR

    /** How long a task can go without being looked at before we nudge. */
    fun staleAfter(p: Priority): Long = when (p) {
        Priority.URGENT -> 1 * DAY
        Priority.SOON -> 3 * DAY
        Priority.CAN_WAIT -> 7 * DAY
        Priority.SOMEDAY -> 14 * DAY
    }

    fun reasonFor(t: Task, now: Long): AttentionReason? {
        if (!t.isActive) return null
        if (t.snoozedUntil != null && t.snoozedUntil > now) return null
        val due = t.dueAt
        if (due != null && due <= now) return AttentionReason.OVERDUE
        if (due != null && due - now <= DUE_SOON_WINDOW) return AttentionReason.DUE_SOON
        if (now - t.lastCheckedAt >= staleAfter(t.priority)) return AttentionReason.NOT_CHECKED
        return null
    }

    /** Midnight at the end of tomorrow. Anything due before then is "coming up". */
    fun comingUpCutoff(now: Long): Long {
        val zone = java.time.ZoneId.systemDefault()
        return java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(2)
            .atStartOfDay(zone).toInstant().toEpochMilli()
    }

    /** Overdue, due today or due tomorrow: these get pushed to the top. */
    fun isComingUp(t: Task, now: Long): Boolean =
        t.dueAt != null && t.dueAt < comingUpCutoff(now) && (t.snoozedUntil == null || t.snoozedUntil <= now)

    fun items(tasks: List<Task>, now: Long = System.currentTimeMillis()): List<AttentionItem> =
        tasks.mapNotNull { t -> reasonFor(t, now)?.let { AttentionItem(t, it) } }
            .sortedWith(compareBy({ it.reason.ordinal }, { it.task.priority.ordinal }, { it.task.dueAt ?: Long.MAX_VALUE }))
}
