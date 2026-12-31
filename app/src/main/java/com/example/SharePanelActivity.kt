package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.data.db.VideoItem
import com.example.data.db.VideoSourceType
import com.example.ui.components.FloatingSharePanel
import com.example.ui.theme.CrimsonReelTheme
import com.example.ytdlp.DownloadNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Translucent floating overlay Activity launched directly on top of TikTok, Facebook, or any
 * app when the user shares a video link to CrimsonReel.
 */
class SharePanelActivity : ComponentActivity() {

    private val appInstance by lazy { application as CrimsonReelApp }
    private val sharedTextState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        handleIntent(intent)

        setContent {
            CrimsonReelTheme {
                // A share is a write-only entry point. It never unlocks the main activity
                // or extends its timeout. Avoid querying private collections while protected.
                val privateShare = appInstance.appLock.enabled
                val playlists = if (privateShare) emptyList() else appInstance.repository.playlistSummaries
                    .collectAsStateWithLifecycle(initialValue = emptyList()).value
                val sharedText = sharedTextState.value

                if (!sharedText.isNullOrBlank()) {
                    FloatingSharePanel(
                        sharedText = sharedText,
                        ytDlpManager = appInstance.ytDlpManager,
                        playlists = playlists,
                        showPlaylists = !privateShare,
                        onStartBackgroundDownload = { info, customTitle, format, playlistId ->
                            val label = customTitle.trim().ifEmpty { info.title }
                            appInstance.downloadManager.enqueueDownload(
                                info = info,
                                customTitle = label,
                                format = format,
                                targetPlaylistId = playlistId
                            )
                            Toast.makeText(
                                this@SharePanelActivity,
                                "Downloading \"$label\" in background…",
                                Toast.LENGTH_SHORT
                            ).show()
                            finish()
                        },
                        onStreamNow = { info, customTitle, format, playlistId ->
                            val finalTitle = customTitle.trim().ifEmpty { info.title }
                            val chosenUrl = format?.directUrl ?: info.bestStreamUrl
                            if (chosenUrl.isNullOrBlank()) {
                                Toast.makeText(
                                    this@SharePanelActivity,
                                    "No direct stream available. Tap Download instead.",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@FloatingSharePanel
                            }
                            lifecycleScope.launch(Dispatchers.IO) {
                                val existing = appInstance.repository.getVideoByUri(chosenUrl)
                                val videoId = existing?.id ?: appInstance.repository.insertVideo(
                                    VideoItem(
                                        title = finalTitle,
                                        uriString = chosenUrl,
                                        originalUrl = info.sourceUrl,
                                        sourceType = VideoSourceType.REMOTE_STREAM.name,
                                        sourcePlatform = info.platform,
                                        durationMs = info.durationMs,
                                        width = format?.width ?: info.width,
                                        height = format?.height ?: info.height,
                                        thumbnailPath = info.thumbnailUrl
                                    )
                                )
                                if (playlistId != null && videoId > 0L) {
                                    appInstance.repository.addVideosToPlaylist(playlistId, listOf(videoId))
                                }
                                withContext(Dispatchers.Main) {
                                    val launchIntent = Intent(this@SharePanelActivity, MainActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        putExtra(DownloadNotificationHelper.EXTRA_OPEN_VIDEO_ID, videoId)
                                    }
                                    startActivity(launchIntent)
                                    finish()
                                }
                            }
                        },
                        onCreatePlaylist = { name ->
                            withContext(Dispatchers.IO) {
                                appInstance.repository.createPlaylist(name)
                            }
                        },
                        onDismiss = { finish() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) {
                sharedTextState.value = text
                return
            }
        }
        if (sharedTextState.value.isNullOrBlank()) {
            finish()
        }
    }
}
