package com.tickit.app.logic

import com.tickit.app.data.Task

data class Clash(val first: Task, val second: Task)

/**
 * Two tasks clash when their time slots overlap
 * (from due time for the task's duration), or their reminders go off within
 * [reminderGapMinutes] of each other.
 */
object Clashes {
    const val reminderGapMinutes = 10

    fun overlaps(a: Task, b: Task): Boolean {
        if (a.id == b.id || !a.isActive || !b.isActive) return false
        val aStart = a.dueAt ?: return false
        val bStart = b.dueAt ?: return false
        val aEnd = a.endAt!!
        val bEnd = b.endAt!!
        if (aStart < bEnd && bStart < aEnd) return true
        val ra = a.remindAt
        val rb = b.remindAt
        return ra != null && rb != null && kotlin.math.abs(ra - rb) < reminderGapMinutes * 60_000L
    }

    /** Every clashing pair among upcoming tasks. */
    fun findAll(tasks: List<Task>, now: Long = System.currentTimeMillis()): List<Clash> {
        val upcoming = tasks.filter { it.isActive && it.endAt != null && it.endAt!! > now }
            .sortedBy { it.dueAt }
        val out = mutableListOf<Clash>()
        for (i in upcoming.indices) {
            for (j in i + 1 until upcoming.size) {
                if (overlaps(upcoming[i], upcoming[j])) out += Clash(upcoming[i], upcoming[j])
            }
        }
        return out
    }

    /** Tasks that would clash with [candidate] (used while editing). */
    fun clashesWith(candidate: Task, tasks: List<Task>): List<Task> =
        tasks.filter { overlaps(candidate.copy(done = false, deleted = false), it) }
}
