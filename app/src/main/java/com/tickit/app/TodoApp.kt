package com.tickit.app

import android.app.Application
import com.tickit.app.calendar.CalendarSync
import com.tickit.app.data.AppSettings
import com.tickit.app.data.TodoRepository
import com.tickit.app.notify.NudgeWorker
import com.tickit.app.notify.Notifications
import com.tickit.app.notify.ReminderScheduler
import java.util.concurrent.Executors

class TodoApp : Application() {
    lateinit var repo: TodoRepository
        private set

    /** Saving and setting alarms happen here, one after another, off the main thread. */
    private val io = Executors.newSingleThreadExecutor()
    lateinit var scheduler: ReminderScheduler
        private set
    val calendar by lazy { CalendarSync(this, repo) }

    @Volatile private var autoSyncMade = false
    /** Keeps the paired phone up to date by itself. */
    val autoSync by lazy { com.tickit.app.sync.AutoSync(this, repo).also { autoSyncMade = true } }

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppSettings.load(this)
        repo = TodoRepository(this, io)
        scheduler = ReminderScheduler(this)
        repo.onChanged = {
            scheduler.syncAll(it.tasks)
            calendar.tasksChanged()
            if (autoSyncMade) autoSync.localChanged()
        }
        AppSettings.onChanged = ::reschedule
        com.tickit.app.ui.theme.ThemeStore.load(this)
        com.tickit.app.ui.theme.FavouriteColors.load(this)
        com.tickit.app.sync.PairStore.load(this)
        repo.refreshRepeating()
        // The rest isn't needed to draw the first screen, so it doesn't hold it up.
        io.execute {
            Notifications.createChannels(this)
            NudgeWorker.schedule(this)
        }
        reschedule()
    }

    fun reschedule() = io.execute { scheduler.syncAll(repo.data.value.tasks) }

    /** Runs [then] once everything queued so far has been saved. */
    fun afterSaved(then: () -> Unit) = io.execute(then)

    companion object {
        lateinit var instance: TodoApp
            private set
    }
}
