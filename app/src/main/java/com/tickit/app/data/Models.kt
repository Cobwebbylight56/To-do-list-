package com.tickit.app.data

import kotlinx.serialization.Serializable
import java.util.UUID

/** How soon something needs doing. Order matters: most urgent first. */
@Serializable
enum class Priority(val label: String, val blurb: String) {
    URGENT("Do now", "As soon as possible"),
    SOON("Soon", "Needs doing this week"),
    CAN_WAIT("Can wait", "Needs doing, no rush"),
    SOMEDAY("Someday", "When there's time"),
}

/** Repeating tasks: their tick clears by itself at the start of each week / month. */
@Serializable
enum class Repeat(val label: String, val resetsText: String) {
    NONE("Never", ""),
    DAILY("Every day", "Ticks reset every night at midnight"),
    WEEKLY("Every week", "Ticks reset every Monday"),
    MONTHLY("Every month", "Ticks reset on the 1st of each month"),
}

/** What happens if it isn't done. Helps put jobs in order, and tells the other person why. */
@Serializable
enum class Impact(val label: String) {
    SAFETY("Keeps us safe"),
    DAMAGE("Gets worse if left"),
    HEALTH("Good for our health"),
    MONEY("Costs money if late"),
    NONE("Nothing special"),
}

@Serializable
data class TaskList(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorIndex: Int = 0,
    /** A colour picked on the colour wheel (ARGB). Overrides [colorIndex] when set. */
    val customColor: Long? = null,
    /** Symbol key, see [com.tickit.app.logic.IconGuess]. */
    val icon: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
)

/** One step of a bigger job. [addedLater] = found while doing the job ("found more to do"). */
@Serializable
data class Step(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val done: Boolean = false,
    val addedLater: Boolean = false,
)

/** Worked out from the task, never stored, so it can't drift from the steps. */
enum class JobStatus(val label: String) { TO_DO("To do"), STARTED("Started"), MORE_TO_DO("More to do"), DONE("Done") }

@Serializable
data class Task(
    val id: String = UUID.randomUUID().toString(),
    val listId: String,
    val title: String,
    val notes: String = "",
    val priority: Priority = Priority.SOON,
    /** When it should be done by (epoch millis), or null for "whenever". */
    val dueAt: Long? = null,
    /** How long it takes; used for spotting clashes. */
    val durationMinutes: Int = 30,
    /** Minutes before [dueAt] to remind. null = no reminder. */
    val remindBeforeMinutes: Int? = 0,
    val done: Boolean = false,
    val doneAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Last time the user looked at / confirmed this task is still live. */
    val lastCheckedAt: Long = System.currentTimeMillis(),
    val snoozedUntil: Long? = null,
    /** Symbol key (car, shop, house...). null = pick one from the title. */
    val icon: String? = null,
    /** Ticked tasks are cleared away (archived) once everything in the list is ticked. */
    val archived: Boolean = false,
    val repeat: Repeat = Repeat.NONE,
    /** Why it matters. null = work it out from the title, see [com.tickit.app.logic.Importance]. */
    val impact: Impact? = null,
    /** The reason in someone's own words, shown to the other person too. */
    val why: String = "",
    /** When a repeating task was ticked in earlier days/weeks (last 31), for the Progress page. */
    val pastDone: List<Long> = emptyList(),
    /** Steps of a bigger job, e.g. "Buy a new pipe", "Call a plumber". */
    val steps: List<Step> = emptyList(),
    /** "I've started this" - begun looking at it. */
    val started: Boolean = false,
    /** Tombstone, kept so deletions sync to the other phone. */
    val deleted: Boolean = false,
) {
    val remindAt: Long?
        get() = if (dueAt != null && remindBeforeMinutes != null) dueAt - remindBeforeMinutes * 60_000L else null

    val isActive: Boolean get() = !done && !deleted && !archived

    val endAt: Long? get() = dueAt?.let { it + durationMinutes * 60_000L }

    val stepsDone: Int get() = steps.count { it.done }
    val openSteps: Int get() = steps.count { !it.done }

    val status: JobStatus
        get() = when {
            done -> JobStatus.DONE
            steps.any { !it.done && it.addedLater } -> JobStatus.MORE_TO_DO
            started || steps.any { it.done } -> JobStatus.STARTED
            else -> JobStatus.TO_DO
        }
}

@Serializable
data class TodoData(
    val lists: List<TaskList> = listOf(TaskList(id = MAIN_LIST_ID, name = "My tasks", updatedAt = 0)),
    val tasks: List<Task> = emptyList(),
    val version: Int = 1,
) {
    val visibleLists: List<TaskList> get() = lists.filterNot { it.deleted }
    val liveTasks: List<Task> get() = tasks.filterNot { it.deleted }
    val currentTasks: List<Task> get() = tasks.filterNot { it.deleted || it.archived }

    companion object {
        /** Fixed id so the default list lines up on both phones when syncing. */
        const val MAIN_LIST_ID = "main"
    }
}
