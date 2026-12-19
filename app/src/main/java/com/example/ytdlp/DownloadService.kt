package com.example.ytdlp

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat

/**
 * Lightweight dataSync ForegroundService that keeps active yt-dlp background downloads alive
 * while the user returns to TikTok, Facebook, or other apps.
 */
class DownloadService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val source = intent?.getStringExtra(EXTRA_SOURCE) ?: "Video"
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Video"
        val progress = intent?.getFloatExtra(EXTRA_PROGRESS, 0f) ?: 0f
        val count = intent?.getIntExtra(EXTRA_COUNT, 1) ?: 1
        val detail = intent?.getStringExtra(EXTRA_DETAIL).orEmpty()

        val notification = DownloadNotificationHelper.buildProgressNotification(
            context = this,
            source = source,
            title = title,
            progressPercent = progress,
            activeCount = count,
            detailText = detail
        )

        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    DownloadNotificationHelper.PROGRESS_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(DownloadNotificationHelper.PROGRESS_NOTIFICATION_ID, notification)
            }
        }.isSuccess

        if (!started) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        DownloadNotificationHelper.cancelProgress(this)
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "com.example.action.DOWNLOAD_START"
        private const val ACTION_STOP = "com.example.action.DOWNLOAD_STOP"
        private const val EXTRA_SOURCE = "extra_source"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_COUNT = "extra_count"
        private const val EXTRA_DETAIL = "extra_detail"

        fun startOrUpdate(
            context: Context,
            source: String,
            title: String,
            progressPercent: Float,
            activeCount: Int,
            detailText: String
        ) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SOURCE, source)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_PROGRESS, progressPercent)
                putExtra(EXTRA_COUNT, activeCount)
                putExtra(EXTRA_DETAIL, detailText)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
            DownloadNotificationHelper.cancelProgress(context)
        }
    }
}
