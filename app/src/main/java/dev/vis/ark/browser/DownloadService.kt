package dev.vis.ark.browser

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.vis.ark.MainActivity

/**
 * Keeps downloads alive when Ark goes to the background or Android is short of memory. The per-download
 * notifications carry Cancel; this service's notification is a summary with "Cancel all" and a total progress.
 */
class DownloadService : Service() {
    companion object {
        private const val NOTIFICATION_ID = 90_001
        private var instance: DownloadService? = null
        val isRunning: Boolean get() = instance != null

        /** Start the service when the first download begins. Safe to call from the foreground only. */
        fun ensure(ctx: Context) {
            if (!Downloads.hasActive()) return
            instance?.let { it.update(); return }
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java)) }
        }

        /** Rebuild the summary after a task starts, progresses, finishes or is cancelled. */
        fun refresh(ctx: Context) {
            if (!Downloads.hasActive()) {
                instance?.stopForeground(Service.STOP_FOREGROUND_REMOVE)
                instance?.stopSelf()
                ctx.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
                return
            }
            val s = instance
            if (s != null) s.update()
            else ensure(ctx)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        Notifier.ensureChannels(this)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = notification()
        if (n == null) { stopSelf(); return START_NOT_STICKY }
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(NOTIFICATION_ID, n)
        }
        if (!Downloads.hasActive()) stopSelf()
        return START_NOT_STICKY
    }

    private fun update() {
        val n = notification()
        if (n == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, n)
    }

    private fun notification(): Notification? {
        val tasks = Downloads.active.values.toList()
        if (tasks.isEmpty()) return null
        val total = tasks.sumOf { if (it.total > 0) it.total else 0L }
        val written = tasks.sumOf { it.written }
        val known = tasks.all { it.total > 0 } && total > 0
        val percent = if (known) ((written * 100) / total).toInt().coerceIn(0, 100) else null
        val pausedCount = tasks.count { it.state == Downloads.State.PAUSED }
        val allPaused = pausedCount == tasks.size
        val one = tasks.size == 1
        val title = when {
            allPaused && one -> tasks[0].name
            allPaused -> "Downloads paused"
            one -> tasks[0].name
            else -> "Downloading ${tasks.size} files"
        }
        val text = when {
            allPaused && one -> "Paused · " + Downloads.progressText(this, tasks[0])
            allPaused -> "${tasks.size} downloads paused"
            one -> {
                val t = tasks[0]
                Downloads.progressText(this, t) + Downloads.speedText(this, t).let { if (it.isBlank()) "" else " · $it" }
            }
            pausedCount > 0 -> "$pausedCount paused · " +
                (if (percent != null) "$percent% · ${Downloads.formatBytes(this, written)} of ${Downloads.formatBytes(this, total)}"
                 else "${Downloads.formatBytes(this, written)} downloaded")
            percent != null -> "$percent% · ${Downloads.formatBytes(this, written)} of ${Downloads.formatBytes(this, total)}"
            else -> "${Downloads.formatBytes(this, written)} downloaded"
        }
        val open = PendingIntent.getActivity(
            this, NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_DOWNLOADS)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val pauseAction = if (allPaused) DownloadActionReceiver.resumeAllPending(this)
        else DownloadActionReceiver.pauseAllPending(this)
        val pauseLabel = when {
            allPaused && one -> "Resume"
            allPaused -> "Resume all"
            one -> "Pause"
            else -> "Pause all"
        }
        return NotificationCompat.Builder(this, "downloads")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true).setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, percent ?: 0, percent == null)
            .setContentIntent(open)
            .addAction(0, pauseLabel, pauseAction)
            .addAction(0, if (one) "Cancel" else "Cancel all", DownloadActionReceiver.cancelAllPending(this))
            .build()
    }
}
