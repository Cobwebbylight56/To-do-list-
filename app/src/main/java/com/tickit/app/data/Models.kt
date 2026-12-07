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
    WEEKLY("Every week", "Ticks reset every Monday"),
    MONTHLY("Every month", "Ticks reset on the 1st of each month"),
}

@Serializable
data class TaskList(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorIndex: Int = 0,
    /** Symbol key, see [com.tickit.app.logic.IconGuess]. */
    val icon: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
)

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
    /** Tombstone, kept so deletions sync to the other phone. */
    val deleted: Boolean = false,
) {
    val remindAt: Long?
        get() = if (dueAt != null && remindBeforeMinutes != null) dueAt - remindBeforeMinutes * 60_000L else null

    val isActive: Boolean get() = !done && !deleted && !archived

    val endAt: Long? get() = dueAt?.let { it + durationMinutes * 60_000L }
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
