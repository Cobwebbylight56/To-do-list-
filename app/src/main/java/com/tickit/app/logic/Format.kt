package com.tickit.app.logic

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Format {
    private fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }

    private fun sameDay(a: Long, b: Long): Boolean {
        val x = cal(a); val y = cal(b)
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }

    fun time(t: Long): String = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(t))

    /** "Today 3:00 PM", "Tomorrow 9:00 AM", "Fri 12 Dec 9:00 AM" */
    fun whenLabel(t: Long, now: Long = System.currentTimeMillis()): String {
        val tomorrow = now + 86_400_000L
        val yesterday = now - 86_400_000L
        val day = when {
            sameDay(t, now) -> "Today"
            sameDay(t, tomorrow) -> "Tomorrow"
            sameDay(t, yesterday) -> "Yesterday"
            else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(t))
        }
        return "$day ${time(t)}"
    }

    fun date(t: Long): String = SimpleDateFormat("EEE d MMM yyyy", Locale.getDefault()).format(Date(t))

    /** "just now", "5 min ago", "2 hours ago", "3 days ago". */
    fun ago(t: Long, now: Long = System.currentTimeMillis()): String {
        val mins = ((now - t).coerceAtLeast(0)) / 60_000L
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "$mins min ago"
            mins < 120 -> "1 hour ago"
            mins < 60 * 24 -> "${mins / 60} hours ago"
            mins < 60 * 48 -> "yesterday"
            else -> "${mins / (60 * 24)} days ago"
        }
    }

    fun relative(t: Long, now: Long = System.currentTimeMillis()): String {
        val diff = t - now
        val mins = kotlin.math.abs(diff) / 60_000L
        val text = when {
            mins < 1 -> return "now"
            mins < 60 -> "${mins}m"
            mins < 60 * 24 -> "${mins / 60}h"
            else -> "${mins / (60 * 24)}d"
        }
        return if (diff > 0) "in $text" else "$text ago"
    }

    fun greeting(now: Long = System.currentTimeMillis()): String = when (cal(now).get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }

    fun greetingEmoji(now: Long = System.currentTimeMillis()): String = when (cal(now).get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "🌅"
        in 12..17 -> "☀️"
        else -> "🌙"
    }

    fun reminderLabel(minutes: Int?): String = when (minutes) {
        null -> "No reminder"
        0 -> "At due time"
        in 1..59 -> "$minutes min before"
        60 -> "1 hour before"
        in 61..1439 -> "${minutes / 60} hours before"
        1440 -> "1 day before"
        else -> "${minutes / 1440} days before"
    }

    fun durationLabel(minutes: Int): String = when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}
