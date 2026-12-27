package com.tickit.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tickit.app.TodoApp
import com.tickit.app.data.TodoRepository
import com.tickit.app.sync.NearbySync
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

class TodoViewModel(app: Application, val repo: TodoRepository) : AndroidViewModel(app) {
    constructor(app: Application) : this(app, (app as TodoApp).repo)

    /** The home page entrance animation plays once per app launch. */
    var homeIntroPlayed = false

    /** Where on screen the tapped list box was, so the list page can zoom out of it. */
    var openOrigin = androidx.compose.runtime.mutableStateOf(androidx.compose.ui.graphics.TransformOrigin.Center)

    /** Automatic syncing with the paired phone (not available in previews). */
    val autoSync: com.tickit.app.sync.AutoSync? by lazy { (app as? TodoApp)?.autoSync }
    /** The phone's calendar (not available in previews). */
    val calendar: com.tickit.app.calendar.CalendarSync? by lazy { (app as? TodoApp)?.calendar }
    private var syncStarted = false
    val sync by lazy { syncStarted = true; NearbySync(app, repo, (app as? com.tickit.app.TodoApp)?.autoSync) }

    /** Which box was opened: [ALL], [DAILY], [WEEKLY], [MONTHLY] or a list id. */
    val selectedView = MutableStateFlow(ALL)

    /** Ticks every 30 s so "due in 5m" / overdue labels stay fresh. */
    val now = flow {
        while (true) {
            val t = System.currentTimeMillis()
            repo.refreshRepeating(t) // new week/month? clear those ticks
            emit(t)
            delay(30_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    companion object {
        const val ALL = "*all*"
        const val DAILY = "*daily*"
        const val WEEKLY = "*weekly*"
        const val MONTHLY = "*monthly*"
    }

    override fun onCleared() {
        if (syncStarted) sync.reset()
    }
}
