package com.example.ytdlp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.util.FormatUtils

object DownloadNotificationHelper {

    private fun hideDetails(context: Context) =
        (context.applicationContext as com.example.CrimsonReelApp).appLock.enabled

    const val CHANNEL_PROGRESS = "crimsonreel_download_progress"
    const val CHANNEL_COMPLETE = "crimsonreel_download_complete"
    const val CHANNEL_CONTINUE = "crimsonreel_continue_watching"

    const val PROGRESS_NOTIFICATION_ID = 4100
    const val CONTINUE_NOTIFICATION_ID = 4900

    const val EXTRA_OPEN_VIDEO_ID = "extra_open_video_id"
    const val EXTRA_OPEN_ROUTE = "extra_open_route"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS,
            "Active Downloads",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows source, title, and progress while videos download in the background"
            setShowBadge(false)
        }

        val completeChannel = NotificationChannel(
            CHANNEL_COMPLETE,
            "Download Complete",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifies you when a background video download finishes"
        }

        val continueChannel = NotificationChannel(
            CHANNEL_CONTINUE,
            "Continue Watching",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Quick resume bar when you pause a video and leave the app"
            setShowBadge(false)
        }

        manager.createNotificationChannel(progressChannel)
        manager.createNotificationChannel(completeChannel)
        manager.createNotificationChannel(continueChannel)
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun buildProgressNotification(
        context: Context,
        source: String,
        title: String,
        progressPercent: Float,
        activeCount: Int,
        detailText: String
    ): Notification {
        ensureChannels(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, "import_hub")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayTitle = if (hideDetails(context)) "CrimsonReel" else title
        val cleanSource = source.trim().ifBlank { "Video" }
        val sourceBadge = cleanSource.uppercase()
        val pct = progressPercent.toInt().coerceIn(0, 100)
        val isIndeterminate = progressPercent <= 0f
        val queueLabel = if (activeCount > 1) {
            "$activeCount active downloads"
        } else {
            "Downloading in background"
        }
        val statusLine = detailText.ifBlank {
            if (isIndeterminate) "Starting download…" else "$pct% complete"
        }

        val compactViews = RemoteViews(context.packageName, R.layout.notification_download_compact).apply {
            setTextViewText(R.id.notif_source_badge, sourceBadge)
            setTextViewText(R.id.notif_title, displayTitle)
            setTextViewText(R.id.notif_percent, if (isIndeterminate) "…" else "$pct%")
            setProgressBar(R.id.notif_progress, 100, pct, isIndeterminate)
        }

        val expandedViews = RemoteViews(context.packageName, R.layout.notification_download_expanded).apply {
            setTextViewText(R.id.notif_source_badge, sourceBadge)
            setTextViewText(R.id.notif_queue_label, queueLabel)
            setTextViewText(R.id.notif_percent, if (isIndeterminate) "…" else "$pct%")
            setTextViewText(R.id.notif_title, displayTitle)
            setProgressBar(R.id.notif_progress, 100, pct, isIndeterminate)
            setTextViewText(R.id.notif_detail, statusLine)
        }

        val accent = ContextCompat.getColor(context, R.color.soft_crimson)
        val fallbackTitle = if (activeCount > 1) {
            "[$cleanSource] Downloading $activeCount videos"
        } else {
            "[$cleanSource] $displayTitle"
        }

        // Omit builder.setProgress(...) so SystemUI does NOT draw a second white bar outside our themed pill
        return NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(accent)
            .setContentTitle(fallbackTitle)
            .setContentText(statusLine)
            .setCustomContentView(compactViews)
            .setCustomBigContentView(expandedViews)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun postProgress(
        context: Context,
        source: String,
        title: String,
        progressPercent: Float,
        activeCount: Int,
        detailText: String
    ) {
        if (!canPostNotifications(context)) return
        val notification = buildProgressNotification(
            context = context,
            source = source,
            title = title,
            progressPercent = progressPercent,
            activeCount = activeCount,
            detailText = detailText
        )
        runCatching {
            NotificationManagerCompat.from(context).notify(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    fun postCompleted(
        context: Context,
        jobId: Long,
        videoId: Long,
        title: String,
        platform: String
    ) {
        ensureChannels(context)
        if (!canPostNotifications(context)) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_VIDEO_ID, videoId)
            putExtra(EXTRA_OPEN_ROUTE, "library")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (jobId % Int.MAX_VALUE).toInt().coerceAtLeast(1),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cleanPlatform = platform.trim().ifBlank { "Video" }
        val views = RemoteViews(context.packageName, R.layout.notification_download_complete).apply {
            setTextViewText(R.id.notif_complete_source, cleanPlatform.uppercase())
            setTextViewText(R.id.notif_complete_status, "Download complete")
            setTextViewText(R.id.notif_complete_title, if (hideDetails(context)) "CrimsonReel" else title)
        }

        val accent = ContextCompat.getColor(context, R.color.soft_crimson)
        val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(accent)
            .setContentTitle("Download complete")
            .setContentText(if (hideDetails(context)) "Open CrimsonReel" else "$title ($cleanPlatform) — Tap to watch")
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(4200 + (jobId % 500).toInt(), notification)
        }
    }

    fun postFailed(
        context: Context,
        jobId: Long,
        title: String,
        error: String
    ) {
        ensureChannels(context)
        if (!canPostNotifications(context)) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, "import_hub")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (5000 + (jobId % 500)).toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val views = RemoteViews(context.packageName, R.layout.notification_download_failed).apply {
            setTextViewText(R.id.notif_failed_title, if (hideDetails(context)) "CrimsonReel" else title)
            setTextViewText(R.id.notif_failed_reason, if (hideDetails(context)) "Open CrimsonReel to retry" else error.ifBlank { "Tap to retry from Import" })
        }

        val accent = ContextCompat.getColor(context, R.color.soft_crimson)
        val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(accent)
            .setContentTitle(if (hideDetails(context)) "Download failed" else "Download failed: $title")
            .setContentText(if (hideDetails(context)) "Open CrimsonReel to retry" else error)
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(4700 + (jobId % 500).toInt(), notification)
        }
    }

    fun postContinueWatching(
        context: Context,
        videoId: Long,
        title: String,
        positionMs: Long,
        durationMs: Long
    ) {
        ensureChannels(context)
        if (!canPostNotifications(context)) return
        if (videoId <= 0L || hideDetails(context)) return

        val resumeIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_VIDEO_ID, videoId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            CONTINUE_NOTIFICATION_ID,
            resumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pct = if (durationMs > 0L) {
            ((positionMs.toFloat() / durationMs.toFloat()) * 100f).toInt().coerceIn(0, 100)
        } else 0
        val timeLabel = if (durationMs > 0L) {
            "${FormatUtils.formatDuration(positionMs)} / ${FormatUtils.formatDuration(durationMs)}"
        } else {
            FormatUtils.formatDuration(positionMs)
        }

        val views = RemoteViews(context.packageName, R.layout.notification_continue_watching).apply {
            setTextViewText(R.id.notif_continue_time, timeLabel)
            setTextViewText(R.id.notif_continue_title, title)
            setProgressBar(R.id.notif_continue_progress, 100, pct, false)
        }

        val accent = ContextCompat.getColor(context, R.color.soft_crimson)
        val notification = NotificationCompat.Builder(context, CHANNEL_CONTINUE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(accent)
            .setContentTitle("Continue watching")
            .setContentText("$title • $timeLabel")
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(CONTINUE_NOTIFICATION_ID, notification)
        }
    }

    fun cancelContinueWatching(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(CONTINUE_NOTIFICATION_ID)
        }
    }

    fun cancelProgress(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(PROGRESS_NOTIFICATION_ID)
        }
    }
}
