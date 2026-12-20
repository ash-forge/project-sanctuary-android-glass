package xyz.sanctuary.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android 8–16 compliant Foreground Service (dataSync) that keeps active Sanctuary chat
 * transmissions, SSE token streams, and async diffusion renders alive when the user switches
 * apps or locks the screen, then releases resources automatically the instant all jobs finish.
 */
class SanctuaryBackgroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
        acquireSafetyWakeLock()

        // Observe live task status and auto-stop once all background jobs finish
        serviceScope.launch {
            SanctuarySessionStore.activeTasks.collect { tasks ->
                if (tasks.isEmpty()) {
                    releaseSafetyWakeLock()
                    ServiceCompat.stopForeground(this@SanctuaryBackgroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    val top = tasks.values.lastOrNull()
                    val title = top?.title ?: "Sanctuary Sync Active"
                    val detail = top?.detail ?: "Keeping private transmission alive…"
                    val notification = buildOngoingNotification(title, detail, top?.cardId, top?.conversationId)
                    startAsForeground(notification)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        val title = intent?.getStringExtra(EXTRA_TITLE)
            ?: SanctuarySessionStore.activeTasks.value.values.lastOrNull()?.title
            ?: "Sanctuary Sync Active"
        val detail = intent?.getStringExtra(EXTRA_DETAIL)
            ?: SanctuarySessionStore.activeTasks.value.values.lastOrNull()?.detail
            ?: "Keeping private transmission alive…"
        val cardId = intent?.getStringExtra(EXTRA_CARD_ID)
        val convId = intent?.getStringExtra(EXTRA_CONV_ID)

        startAsForeground(buildOngoingNotification(title, detail, cardId, convId))

        // If tasks already finished before service started, exit cleanly
        if (SanctuarySessionStore.activeTasks.value.isEmpty()) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    // Android 15/16 dataSync foreground service timeout compliance
    override fun onTimeout(startId: Int, fgsType: Int) {
        releaseSafetyWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseSafetyWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startAsForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    ONGOING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(ONGOING_NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            // Do not crash if OS restricts FGS promotion; process coroutine & server completion still run
        }
    }

    private fun acquireSafetyWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SanctuaryGlass::ActiveTransferLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                // Hard safety cap of 6 minutes so battery is never drained
                wakeLock?.acquire(6 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseSafetyWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
    }

    private fun buildOngoingNotification(
        title: String,
        detail: String,
        cardId: String?,
        convId: String?
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!cardId.isNullOrBlank()) putExtra(EXTRA_CARD_ID, cardId)
            if (!convId.isNullOrBlank()) putExtra(EXTRA_CONV_ID, convId)
            putExtra(EXTRA_OPEN_CHAT, true)
        }
        val pending = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ACTIVE_SYNC)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(0, 0, true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(pending)
            .build()
    }

    companion object {
        const val CHANNEL_ACTIVE_SYNC = "sanctuary_active_sync"
        const val CHANNEL_REPLIES = "sanctuary_replies"
        const val ONGOING_NOTIFICATION_ID = 5201
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_DETAIL = "extra_detail"
        const val EXTRA_CARD_ID = "extra_card_id"
        const val EXTRA_CONV_ID = "extra_conv_id"
        const val EXTRA_OPEN_CHAT = "extra_open_chat"

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val syncChannel = NotificationChannel(
                CHANNEL_ACTIVE_SYNC,
                "Active Sanctuary Transfers",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps private companion replies and scene renders running smoothly in the background."
                setShowBadge(false)
            }
            val replyChannel = NotificationChannel(
                CHANNEL_REPLIES,
                "Companion Replies & Scenes",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifies you when a companion reply or rendered moment completes while you are in another app."
            }
            nm.createNotificationChannel(syncChannel)
            nm.createNotificationChannel(replyChannel)
        }

        fun startForTask(
            context: Context,
            title: String,
            detail: String,
            cardId: String? = null,
            convId: String? = null
        ) {
            ensureChannels(context)
            val intent = Intent(context, SanctuaryBackgroundService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                if (!cardId.isNullOrBlank()) putExtra(EXTRA_CARD_ID, cardId)
                if (!convId.isNullOrBlank()) putExtra(EXTRA_CONV_ID, convId)
            }
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (_: Exception) {
                // On Android 12+ if called while already backgrounded, server-side persistence still guarantees completion
            }
        }

        fun postBackgroundCompletionNotification(
            context: Context,
            title: String,
            preview: String,
            cardId: String,
            convId: String
        ) {
            if (SanctuarySessionStore.isAppInForeground) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            ensureChannels(context)
            val cleanPreview = preview
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(160)
                .ifBlank { "Tap to return to Sanctuary" }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_CARD_ID, cardId)
                putExtra(EXTRA_CONV_ID, convId)
                putExtra(EXTRA_OPEN_CHAT, true)
            }
            val notifId = 5300 + (cardId.hashCode() and 0x3FF)
            val pending = PendingIntent.getActivity(
                context,
                notifId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_REPLIES)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(cleanPreview)
                .setStyle(NotificationCompat.BigTextStyle().bigText(cleanPreview))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setContentIntent(pending)
                .build()

            try {
                NotificationManagerCompat.from(context.applicationContext).notify(notifId, notification)
            } catch (_: SecurityException) {
            }
        }
    }
}
