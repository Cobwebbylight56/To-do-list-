package com.tickit.app.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import androidx.core.content.ContextCompat
import com.tickit.app.data.AppSettings
import com.tickit.app.data.Task
import com.tickit.app.data.TodoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.util.TimeZone
import java.util.concurrent.Executors

/** A calendar on the phone that Tickit can write to. */
data class PhoneCalendar(val id: Long, val name: String, val account: String, val primary: Boolean)

/** Something already in the phone's calendar that didn't come from Tickit. */
data class CalEvent(val title: String, val begin: Long, val end: Long, val allDay: Boolean, val color: Int, val eventId: Long)

/** Which calendar event belongs to a task, and what was last written there. */
@Serializable
data class EventLink(val eventId: Long, val start: Long, val minutes: Int, val stamp: Int)

/** What to do about one task's calendar event. Kept free of Android so it can be tested. */
object CalendarRules {
    enum class Step { NOTHING, WRITE, REMOVE }

    fun stamp(t: Task): Int = listOf(t.title, t.notes, t.dueAt, t.durationMinutes, t.done, t.priority).hashCode()

    fun decide(t: Task, link: EventLink?): Step = when {
        t.deleted || t.dueAt == null -> if (link != null) Step.REMOVE else Step.NOTHING
        link == null -> if (t.isActive) Step.WRITE else Step.NOTHING
        // Deleted in the calendar: respect that, unless the task is given a new time.
        link.eventId < 0 -> if (t.isActive && t.dueAt != link.start) Step.WRITE else Step.NOTHING
        link.stamp != stamp(t) -> Step.WRITE
        else -> Step.NOTHING
    }

    /** The task after its event was moved or resized in the calendar, or null if there's nothing to bring back. */
    fun moved(t: Task, link: EventLink, begin: Long, end: Long): Task? {
        val minutes = ((end - begin) / 60_000L).toInt()
        val newMinutes = if (minutes in 1..24 * 60) minutes else link.minutes
        if (begin == link.start && newMinutes == link.minutes) return null
        // Changed here as well since: the change made in Tickit wins.
        if (t.dueAt != link.start || t.durationMinutes != link.minutes || !t.isActive) return null
        return t.copy(dueAt = begin, durationMinutes = newMinutes, snoozedUntil = null)
    }

    /** Hidden at the end of the event's notes, so two phones sharing a calendar don't add it twice. */
    fun marker(taskId: String) = "tickit:$taskId"
}

/**
 * Keeps the phone's calendar (Samsung or Google) and Tickit in step: tasks with a date appear as
 * events, and events moved in the calendar move the task. Works through the phone's own calendar
 * storage, only when something changes or the app is opened, so it costs nothing in between.
 */
class CalendarSync(context: Context, private val repo: TodoRepository) {
    private val app = context.applicationContext
    private val cr = app.contentResolver
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs = app.getSharedPreferences("tickit_calendar", Context.MODE_PRIVATE)
    private val linkFormat = MapSerializer(String.serializer(), EventLink.serializer())
    private val links: MutableMap<String, EventLink> by lazy {
        runCatching { TodoRepository.json.decodeFromString(linkFormat, prefs.getString("links", "{}")!!) }.getOrDefault(emptyMap()).toMutableMap()
    }

    private val _today = MutableStateFlow<List<CalEvent>>(emptyList())
    /** What's left in the calendar today, apart from Tickit's own tasks. */
    val today: StateFlow<List<CalEvent>> = _today.asStateFlow()

    fun allowed() = allowed(app)

    private fun connectedId(): Long? = AppSettings.state.value.calendarId?.takeIf { allowed() }

    /** A task changed: update its event. */
    fun tasksChanged() {
        if (connectedId() == null) return
        run { push() }
    }

    /** The app was opened: pick up anything moved in the calendar, then catch the calendar up. */
    fun refresh() {
        // Permission was taken away in the phone's settings: show it as not connected.
        if (AppSettings.state.value.calendarId != null && !allowed()) AppSettings.update(app) { it.copy(calendarId = null, calendarName = "") }
        if (connectedId() == null) { _today.value = emptyList(); return }
        run { pull(); push(); loadToday() }
    }

    fun calendars(): List<PhoneCalendar> {
        if (!allowed()) return emptyList()
        val cols = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.IS_PRIMARY)
        return runCatching {
            cr.query(Calendars.CONTENT_URI, cols, "${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR} AND ${Calendars.VISIBLE} = 1", null, null)?.use { c ->
                buildList {
                    while (c.moveToNext()) add(PhoneCalendar(c.getLong(0), c.getString(1) ?: "Calendar", c.getString(2) ?: "", c.getInt(3) == 1))
                }
            }
        }.getOrNull().orEmpty().sortedByDescending { it.primary }
    }

    /** Connects to [calendar], moving events over if another one was used before. */
    fun connect(calendar: PhoneCalendar) {
        val before = AppSettings.state.value.calendarId
        AppSettings.update(app) { it.copy(calendarId = calendar.id, calendarName = calendar.name) }
        run {
            if (before != null && before != calendar.id) {
                links.values.filter { it.eventId >= 0 }.forEach { l -> cr.delete(ContentUris.withAppendedId(Events.CONTENT_URI, l.eventId), null, null) }
                links.clear(); saveLinks()
            }
            pull(); push(); loadToday()
        }
    }

    /** Stops updating the calendar. Events already there are left alone. */
    fun disconnect() {
        AppSettings.update(app) { it.copy(calendarId = null, calendarName = "") }
        run { links.clear(); saveLinks(); _today.value = emptyList() }
    }

    /** Calendar events that overlap a time slot, for the clash warning while editing. */
    fun clashes(start: Long, minutes: Int): List<CalEvent> =
        if (connectedId() == null) emptyList()
        else runCatching { events(start, start + minutes * 60_000L).filter { !it.allDay && it.begin < start + minutes * 60_000L && it.end > start } }.getOrDefault(emptyList())

    // ---- Working with the phone's calendar storage -------------------------------------------

    /** The calendar app can be missing or misbehave; that must never take Tickit down. */
    private fun run(work: () -> Unit) = worker.execute { runCatching(work) }

    private fun saveLinks() = prefs.edit().putString("links", TodoRepository.json.encodeToString(linkFormat, links)).apply()

    private fun push() {
        val calendar = connectedId() ?: return
        val tasks = repo.data.value.tasks
        var changed = links.keys.retainAll(tasks.mapTo(HashSet()) { it.id })
        for (t in tasks) {
            val link = links[t.id]
            when (CalendarRules.decide(t, link)) {
                CalendarRules.Step.NOTHING -> continue
                CalendarRules.Step.REMOVE -> {
                    if (link!!.eventId >= 0) cr.delete(ContentUris.withAppendedId(Events.CONTENT_URI, link.eventId), null, null)
                    links.remove(t.id)
                }
                CalendarRules.Step.WRITE -> {
                    val id = write(t, calendar, link?.eventId?.takeIf { it >= 0 } ?: find(t.id, calendar)) ?: continue
                    links[t.id] = EventLink(id, t.dueAt!!, t.durationMinutes, CalendarRules.stamp(t))
                }
            }
            changed = true
        }
        if (changed) saveLinks()
    }

    private fun write(t: Task, calendar: Long, eventId: Long?): Long? {
        val v = ContentValues().apply {
            put(Events.TITLE, (if (t.done) "✓ " else "") + t.title)
            put(Events.DESCRIPTION, listOf(t.notes, "${t.priority.label} · from Tickit", CalendarRules.marker(t.id)).filter { it.isNotBlank() }.joinToString("\n\n"))
            put(Events.DTSTART, t.dueAt)
            put(Events.DTEND, t.endAt)
            put(Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        if (eventId != null && cr.update(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), v, null, null) > 0) return eventId
        v.put(Events.CALENDAR_ID, calendar)
        return cr.insert(Events.CONTENT_URI, v)?.lastPathSegment?.toLongOrNull()
    }

    /** Finds an event already made for this task, e.g. by the other phone in a shared calendar. */
    private fun find(taskId: String, calendar: Long): Long? = cr.query(
        Events.CONTENT_URI, arrayOf(Events._ID),
        "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0 AND ${Events.DESCRIPTION} LIKE ?",
        arrayOf(calendar.toString(), "%${CalendarRules.marker(taskId)}%"), null,
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun pull() {
        val live = links.filterValues { it.eventId >= 0 }
        if (live.isEmpty()) return
        val found = HashMap<Long, Pair<Long, Long>?>() // null = all-day now, so there's no time to copy
        for (ids in live.values.map { it.eventId }.chunked(200)) {
            val c = cr.query(
                Events.CONTENT_URI, arrayOf(Events._ID, Events.DTSTART, Events.DTEND, Events.ALL_DAY),
                "${Events._ID} IN (${ids.joinToString(",")}) AND ${Events.DELETED} = 0", null, null,
            ) ?: return // Couldn't ask: don't mistake that for "all deleted".
            c.use { while (it.moveToNext()) found[it.getLong(0)] = if (it.getInt(3) == 1) null else it.getLong(1) to it.getLong(2) }
        }
        var changed = false
        for ((taskId, link) in live) {
            if (link.eventId !in found) { links[taskId] = link.copy(eventId = -1); changed = true; continue }
            val (begin, end) = found[link.eventId] ?: continue
            val t = repo.task(taskId) ?: continue
            val moved = CalendarRules.moved(t, link, begin, end) ?: continue
            links[taskId] = EventLink(link.eventId, moved.dueAt!!, moved.durationMinutes, CalendarRules.stamp(moved))
            repo.editTask(taskId) { it.copy(dueAt = moved.dueAt, durationMinutes = moved.durationMinutes, snoozedUntil = null) }
            changed = true
        }
        if (changed) saveLinks()
    }

    private fun loadToday() {
        val now = System.currentTimeMillis()
        val zone = java.time.ZoneId.systemDefault()
        val end = java.time.LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        _today.value = events(now, end - 1)
    }

    private fun events(from: Long, to: Long): List<CalEvent> {
        val uri = Instances.CONTENT_URI.buildUpon().let { ContentUris.appendId(it, from); ContentUris.appendId(it, to); it.build() }
        val cols = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.DISPLAY_COLOR, Instances.EVENT_ID, Instances.DESCRIPTION)
        // 2 = invitations you said no to.
        val where = "${Instances.VISIBLE} = 1 AND (${Instances.SELF_ATTENDEE_STATUS} IS NULL OR ${Instances.SELF_ATTENDEE_STATUS} != 2)"
        return cr.query(uri, cols, where, null, "${Instances.BEGIN} ASC")?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    if (c.getString(6)?.contains("tickit:") == true) continue
                    add(CalEvent(c.getString(0)?.ifBlank { null } ?: "Busy", c.getLong(1), c.getLong(2), c.getInt(3) == 1, c.getInt(4), c.getLong(5)))
                }
            }
        }.orEmpty()
    }

    companion object {
        val permissions = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        fun allowed(c: Context) = permissions.all { ContextCompat.checkSelfPermission(c, it) == PackageManager.PERMISSION_GRANTED }
    }
}
