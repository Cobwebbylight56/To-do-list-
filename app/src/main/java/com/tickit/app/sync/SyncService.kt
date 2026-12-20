package com.tickit.app.sync

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tickit.app.R
import com.tickit.app.TodoApp
import com.tickit.app.notify.Notifications
import com.tickit.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps automatic syncing going while Tickit is closed, so the phones update each other
 * whenever they're near. Shows a quiet, silent notification (Android requires one).
 */
class SyncService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification("Looking for your other phone"),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
            )
        } catch (e: Exception) {
            stopSelf(); return
        }
        val auto = (application as TodoApp).autoSync
        auto.refresh()
        scope.launch {
            combine(auto.state, PairStore.partner) { s, p -> s to p }.collect { (s, p) ->
                val text = when (s) {
                    is AutoState.Connected -> "Connected to ${s.name} · changes go across by themselves"
                    is AutoState.Blocked -> s.why
                    else -> "Will update when ${p?.name ?: "your other phone"} is nearby"
                }
                getSystemService(android.app.NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification(text))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 7, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, Notifications.CH_SYNC)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Keeping your list in sync")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 77

        private fun hasPermissions(context: Context) = NearbySync.requiredPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

        /** Starts or stops the background sync to match the user's settings. Safe to call any time. */
        fun startIfWanted(context: Context) {
            val want = PairStore.partner.value != null && PairStore.autoSync.value && PairStore.background.value && hasPermissions(context)
            val intent = Intent(context, SyncService::class.java)
            try {
                if (want) ContextCompat.startForegroundService(context, intent) else context.stopService(intent)
            } catch (e: Exception) {
                // Android doesn't allow starting it from the background; it starts next time the app opens.
            }
        }
    }
}
