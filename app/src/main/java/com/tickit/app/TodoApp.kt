package com.tickit.app

import android.app.Application
import com.tickit.app.data.TodoRepository
import com.tickit.app.notify.NudgeWorker
import com.tickit.app.notify.Notifications
import com.tickit.app.notify.ReminderScheduler

class TodoApp : Application() {
    lateinit var repo: TodoRepository
        private set

    private var autoSyncMade = false
    /** Keeps the paired phone up to date by itself. */
    val autoSync by lazy { autoSyncMade = true; com.tickit.app.sync.AutoSync(this, repo) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        repo = TodoRepository(this)
        repo.refreshRepeating()
        Notifications.createChannels(this)
        com.tickit.app.ui.theme.ThemeStore.load(this)
        com.tickit.app.ui.theme.FavouriteColors.load(this)
        com.tickit.app.sync.PairStore.load(this)
        val scheduler = ReminderScheduler(this)
        repo.onChanged = { scheduler.syncAll(it.tasks); if (autoSyncMade) autoSync.localChanged() }
        scheduler.syncAll(repo.data.value.tasks)
        NudgeWorker.schedule(this)
        com.tickit.app.sync.SyncService.startIfWanted(this)
    }

    companion object {
        lateinit var instance: TodoApp
            private set
    }
}
