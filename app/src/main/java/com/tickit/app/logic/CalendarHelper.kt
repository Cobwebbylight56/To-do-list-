package com.tickit.app.logic

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import com.tickit.app.data.Task

/** Opens the phone's calendar (Samsung Calendar, Google Calendar...) with the event filled in. */
object CalendarHelper {
    fun openEvent(context: Context, e: com.tickit.app.calendar.CalEvent) {
        val intent = Intent(Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.eventId))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
    }

    fun addToCalendar(context: Context, task: Task) {
        val start = task.dueAt ?: System.currentTimeMillis()
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, task.title)
            .putExtra(CalendarContract.Events.DESCRIPTION, buildString {
                append("${task.priority.label} - from Tickit")
                if (task.notes.isNotBlank()) append("\n\n${task.notes}")
            })
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + task.durationMinutes * 60_000L)
            .putExtra(CalendarContract.Events.HAS_ALARM, task.remindBeforeMinutes != null)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No calendar app found", Toast.LENGTH_SHORT).show()
        }
    }
}
