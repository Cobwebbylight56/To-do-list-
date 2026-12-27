package com.tickit.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executor

/** Stores everything as one small JSON file on the phone. Works fully offline. */
class TodoRepository(private val file: File, private val io: Executor = Executor { it.run() }) {
    /** On the phone, saving happens on a background thread so ticking never waits for the disk. */
    constructor(context: Context, io: Executor) : this(File(context.filesDir, "tickit.json"), io)

    private val backup = File(file.parentFile, file.name + ".bak")

    private val _data = MutableStateFlow(load())
    val data: StateFlow<TodoData> = _data.asStateFlow()

    /** Called after every change, e.g. to reschedule reminders. */
    var onChanged: ((TodoData) -> Unit)? = null

    private fun load(): TodoData {
        read(file)?.let { runCatching { file.copyTo(backup, overwrite = true) }; return tidy(it) }
        // The file is damaged: put it aside rather than overwriting it, and use the last good copy.
        if (file.exists()) runCatching { file.copyTo(File(file.parentFile, file.name + ".damaged"), overwrite = true) }
        return read(backup)?.let(::tidy) ?: TodoData()
    }

    private fun read(f: File): TodoData? =
        if (!f.exists()) null else runCatching { json.decodeFromString(TodoData.serializer(), f.readText()) }.getOrNull()

    /** Deleted things are only kept so the other phone hears about it; after 90 days they can go. */
    private fun tidy(d: TodoData): TodoData {
        val old = now() - 90L * 24 * 3_600_000L
        return d.copy(
            tasks = d.tasks.filterNot { it.deleted && it.updatedAt < old },
            lists = d.lists.filterNot { it.deleted && it.updatedAt < old },
        )
    }

    @Synchronized
    fun update(transform: (TodoData) -> TodoData) {
        val next = transform(_data.value)
        if (next == _data.value) return
        _data.value = next
        io.execute {
            // Several quick changes only need saving once, with the newest list.
            if (_data.value === next) {
                save(next)
                onChanged?.invoke(next)
            }
        }
    }

    private fun save(d: TodoData) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().use {
            it.write(json.encodeToString(TodoData.serializer(), d).toByteArray())
            it.fd.sync()
        }
        if (!tmp.renameTo(file)) tmp.copyTo(file, overwrite = true)
    }

    fun task(id: String): Task? = _data.value.tasks.firstOrNull { it.id == id }

    fun upsertTask(task: Task) = update { d ->
        val stamped = task.copy(updatedAt = now())
        d.copy(tasks = if (d.tasks.any { it.id == task.id }) d.tasks.map { if (it.id == task.id) stamped else it } else d.tasks + stamped)
    }

    fun editTask(id: String, change: (Task) -> Task) {
        // Read and changed in one go: the calendar and the other phone can edit at the same time.
        update { d -> d.copy(tasks = d.tasks.map { if (it.id == id) change(it).copy(updatedAt = now()) else it }) }
    }

    fun setDone(id: String, done: Boolean) = editTask(id) {
        it.copy(done = done, doneAt = if (done) now() else null, lastCheckedAt = now(), snoozedUntil = null, archived = if (done) it.archived else false)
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

    /** Opening a task counts as checking on it. At most once an hour, so just looking doesn't cause a save and a sync. */
    fun markChecked(id: String) {
        val t = task(id) ?: return
        if (now() - t.lastCheckedAt > 3_600_000L) editTask(id) { it.copy(lastCheckedAt = now()) }
    }

    /** Remind again later. The due time itself is left alone. */
    fun snooze(ids: Collection<String>, minutes: Int) = update { d ->
        val t = now()
        d.copy(tasks = d.tasks.map {
            if (it.id in ids && it.isActive) it.copy(snoozedUntil = t + minutes * 60_000L, lastCheckedAt = t, updatedAt = t) else it
        })
    }

    fun deleteTask(id: String) = editTask(id) { it.copy(deleted = true) }

    fun restoreTask(id: String) = editTask(id) { it.copy(deleted = false) }

    /** Untick weekly/monthly tasks when a new week/month starts. Only writes if something changed. */
    fun refreshRepeating(at: Long = System.currentTimeMillis()) {
        if (_data.value.tasks.none { com.tickit.app.logic.Repeats.refresh(it, at) != null }) return
        update { d ->
            d.copy(tasks = d.tasks.map { t ->
                // Stamped with the start of the day/week, not the time now. Otherwise a phone opened at
                // lunchtime would undo what the other person has already ticked this morning.
                com.tickit.app.logic.Repeats.refresh(t, at)
                    ?.copy(updatedAt = maxOf(com.tickit.app.logic.Repeats.periodStart(t.repeat, at), t.updatedAt + 1)) ?: t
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
        val old = before.tasks.associateBy { it.id }
        val added = after.liveTasks.count { old[it.id]?.deleted != false }
        val changed = after.tasks.count { t -> old[t.id].let { it != null && !it.deleted && it != t } }
        return MergeSummary(added, changed)
    }

    fun exportJson(): String = json.encodeToString(TodoData.serializer(), _data.value)

    fun parse(text: String): TodoData = json.decodeFromString(TodoData.serializer(), text)

    private fun now() = System.currentTimeMillis()

    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    }
}

data class MergeSummary(val added: Int, val changed: Int)
