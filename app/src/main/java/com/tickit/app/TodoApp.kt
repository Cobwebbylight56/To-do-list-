package com.tickit.app

import android.app.Application
import com.tickit.app.data.TodoRepository
import com.tickit.app.notify.NudgeWorker
import com.tickit.app.notify.Notifications
import com.tickit.app.notify.ReminderScheduler

class TodoApp : Application() {
    lateinit var repo: TodoRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        repo = TodoRepository(this)
        repo.refreshRepeating()
        Notifications.createChannels(this)
        com.tickit.app.ui.theme.ThemeStore.load(this)
        com.tickit.app.ui.theme.FavouriteColors.load(this)
        val scheduler = ReminderScheduler(this)
        repo.onChanged = { scheduler.syncAll(it.tasks) }
        scheduler.syncAll(repo.data.value.tasks)
        NudgeWorker.schedule(this)
    }

    companion object {
        lateinit var instance: TodoApp
            private set
    }
}
