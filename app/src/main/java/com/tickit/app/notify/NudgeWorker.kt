package com.tickit.app.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tickit.app.TodoApp
import com.tickit.app.logic.Attention
import com.tickit.app.logic.AttentionReason
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Once a day, round up anything overdue or not checked on and send one quiet notification. */
class NudgeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as TodoApp).repo
        repo.refreshRepeating()
        val items = Attention.items(repo.data.value.tasks)
            .filter { it.reason != AttentionReason.DUE_SOON }
        Notifications.showNudge(applicationContext, items.map { "${it.task.title} - ${it.reason.label}" })
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            // First run at about 9 am, then every 24 hours.
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
            }
            val request = PeriodicWorkRequestBuilder<NudgeWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("daily-nudge", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
