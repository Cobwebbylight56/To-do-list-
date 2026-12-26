package com.tickit.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How hard Tickit pushes when something hasn't been done. Chosen at first launch, per phone. */
enum class Pushy(val label: String, val blurb: String) {
    GENTLE("Gentle", "One reminder when it's due, then a quiet round-up each morning"),
    FIRM("Firm", "Reminds you every hour, then every 3 hours, until you tick it off"),
    RELENTLESS("Relentless", "An alarm every 10 minutes, then every half hour, until it's done. Rings even on silent"),
}

data class Settings(
    val pushy: Pushy = Pushy.GENTLE,
    val quietOn: Boolean = true,
    /** Minutes after midnight. */
    val quietFrom: Int = 22 * 60,
    val quietTo: Int = 7 * 60,
    /** The phone calendar tasks are written to, or null when not connected. */
    val calendarId: Long? = null,
    val calendarName: String = "",
    val setupDone: Boolean = false,
)

/** Settings for this phone only; they are never synced to the other one. */
object AppSettings {
    private val _state = MutableStateFlow(Settings())
    val state: StateFlow<Settings> = _state.asStateFlow()

    /** Called after a change, so alarms can be set again. */
    var onChanged: (() -> Unit)? = null

    private fun prefs(c: Context) = c.getSharedPreferences("tickit_settings", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        val d = Settings()
        _state.value = Settings(
            pushy = Pushy.entries.firstOrNull { it.name == p.getString("pushy", null) } ?: d.pushy,
            quietOn = p.getBoolean("quiet_on", d.quietOn),
            quietFrom = p.getInt("quiet_from", d.quietFrom),
            quietTo = p.getInt("quiet_to", d.quietTo),
            calendarId = p.getLong("calendar_id", -1L).takeIf { it >= 0 },
            calendarName = p.getString("calendar_name", "") ?: "",
            setupDone = p.getBoolean("setup_done", false),
        )
    }

    fun update(c: Context, change: (Settings) -> Settings) {
        val s = change(_state.value)
        if (s == _state.value) return
        _state.value = s
        prefs(c).edit()
            .putString("pushy", s.pushy.name)
            .putBoolean("quiet_on", s.quietOn).putInt("quiet_from", s.quietFrom).putInt("quiet_to", s.quietTo)
            .putLong("calendar_id", s.calendarId ?: -1L).putString("calendar_name", s.calendarName)
            .putBoolean("setup_done", s.setupDone)
            .apply()
        onChanged?.invoke()
    }

    /** For screenshots. */
    fun preview(s: Settings) { _state.value = s }
}
