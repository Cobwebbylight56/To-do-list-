package com.tickit.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tickit.app.TodoApp
import com.tickit.app.sync.NearbySync
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

class TodoViewModel(app: Application) : AndroidViewModel(app) {
    val repo = (app as TodoApp).repo
    val sync = NearbySync(app, repo)

    /** Which box was opened: [ALL], [WEEKLY], [MONTHLY] or a list id. */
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
        const val WEEKLY = "*weekly*"
        const val MONTHLY = "*monthly*"
    }

    override fun onCleared() {
        sync.reset()
    }
}
