package com.tickit.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File

/** Stores everything as one small JSON file on the phone. Works fully offline. */
class TodoRepository(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "tickit.json"))

    private val _data = MutableStateFlow(load())
    val data: StateFlow<TodoData> = _data.asStateFlow()

    /** Called after every change, e.g. to reschedule reminders. */
    var onChanged: ((TodoData) -> Unit)? = null

    private fun load(): TodoData = try {
        if (file.exists()) json.decodeFromString(TodoData.serializer(), file.readText()) else TodoData()
    } catch (e: Exception) {
        TodoData()
    }

    @Synchronized
    fun update(transform: (TodoData) -> TodoData) {
        val next = transform(_data.value)
        _data.value = next
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(TodoData.serializer(), next))
        tmp.renameTo(file)
        onChanged?.invoke(next)
    }

    fun task(id: String): Task? = _data.value.tasks.firstOrNull { it.id == id }

    fun upsertTask(task: Task) = update { d ->
        val stamped = task.copy(updatedAt = now())
        d.copy(tasks = d.tasks.filterNot { it.id == task.id } + stamped)
    }

    fun editTask(id: String, change: (Task) -> Task) {
        val t = task(id) ?: return
        upsertTask(change(t))
    }

    fun setDone(id: String, done: Boolean) = editTask(id) {
        it.copy(done = done, doneAt = if (done) now() else null, lastCheckedAt = now(), archived = if (done) it.archived else false)
    }

    /** "Found more to do": adds steps and re-opens the job. */
    fun addSteps(id: String, texts: List<String>) {
        val clean = texts.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        editTask(id) { t ->
            t.copy(
                steps = t.steps + clean.map { Step(text = it, addedLater = true) },
                started = true, done = false, doneAt = null, archived = false, lastCheckedAt = now(),
            )
        }
    }

    fun setStarted(id: String) = editTask(id) { it.copy(started = true, lastCheckedAt = now()) }

    /** Ticks or unticks a step. Unticking a step of a finished job re-opens the job. */
    fun toggleStep(id: String, stepId: String) = editTask(id) { t ->
        val steps = t.steps.map { if (it.id == stepId) it.copy(done = !it.done) else it }
        val reopened = steps.any { it.id == stepId && !it.done } && t.done
        t.copy(steps = steps, started = true, lastCheckedAt = now(),
            done = if (reopened) false else t.done, doneAt = if (reopened) null else t.doneAt,
            archived = if (reopened) false else t.archived)
    }

    /** Ticks the job off along with every step. */
    fun finishAll(id: String) = editTask(id) { t ->
        t.copy(steps = t.steps.map { it.copy(done = true) }, done = true, doneAt = now(), lastCheckedAt = now())
    }

    fun markChecked(id: String) = editTask(id) { it.copy(lastCheckedAt = now(), snoozedUntil = null) }

    fun snooze(id: String, minutes: Int) = editTask(id) {
        val until = now() + minutes * 60_000L
        // Push the due time on as well, so the reminder fires again later.
        it.copy(
            snoozedUntil = until,
            lastCheckedAt = now(),
            dueAt = it.dueAt?.let { d -> maxOf(d, until + (it.remindBeforeMinutes ?: 0) * 60_000L) },
        )
    }

    fun deleteTask(id: String) = editTask(id) { it.copy(deleted = true) }

    fun restoreTask(id: String) = editTask(id) { it.copy(deleted = false) }

    /** Untick weekly/monthly tasks when a new week/month starts. Only writes if something changed. */
    fun refreshRepeating(at: Long = System.currentTimeMillis()) {
        if (_data.value.tasks.none { com.tickit.app.logic.Repeats.refresh(it, at) != null }) return
        update { d ->
            d.copy(tasks = d.tasks.map { t ->
                com.tickit.app.logic.Repeats.refresh(t, at)?.copy(updatedAt = at) ?: t
            })
        }
    }

    /** Clear ticked tasks away once a whole list is done. Repeating tasks are never cleared. */
    fun archive(ids: Collection<String>) = setArchived(ids, true)

    fun unarchive(ids: Collection<String>) = setArchived(ids, false)

    private fun setArchived(ids: Collection<String>, value: Boolean) = update { d ->
        val t = now()
        d.copy(tasks = d.tasks.map {
            if (it.id in ids && (!value || it.repeat == com.tickit.app.data.Repeat.NONE)) it.copy(archived = value, updatedAt = t) else it
        })
    }

    /** Bring a cleared task back as not done. */
    fun restore(id: String) = editTask(id) { it.copy(archived = false, done = false, doneAt = null, lastCheckedAt = now()) }

    fun upsertList(list: TaskList) = update { d ->
        d.copy(lists = d.lists.filterNot { it.id == list.id } + list.copy(updatedAt = now()))
    }

    fun deleteList(id: String) {
        if (id == TodoData.MAIN_LIST_ID) return
        update { d ->
            val t = now()
            d.copy(
                lists = d.lists.map { if (it.id == id) it.copy(deleted = true, updatedAt = t) else it },
                tasks = d.tasks.map { if (it.listId == id) it.copy(deleted = true, updatedAt = t) else it },
            )
        }
    }

    fun mergeIn(other: TodoData): MergeSummary {
        val before = _data.value
        update { Merge.merge(it, other) }
        val after = _data.value
        val beforeIds = before.liveTasks.map { it.id }.toSet()
        val added = after.liveTasks.count { it.id !in beforeIds }
        val changed = after.tasks.count { t ->
            val old = before.tasks.firstOrNull { it.id == t.id }
            old != null && old != t
        }
        return MergeSummary(added, changed)
    }

    fun exportJson(): String = json.encodeToString(TodoData.serializer(), _data.value)

    fun parse(text: String): TodoData = json.decodeFromString(TodoData.serializer(), text)

    private fun now() = System.currentTimeMillis()

    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}

data class MergeSummary(val added: Int, val changed: Int)
