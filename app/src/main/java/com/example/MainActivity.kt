package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import com.example.ui.navigation.CrimsonReelRoot
import com.example.ui.theme.CrimsonReelTheme
import com.example.viewmodel.CrimsonReelViewModelFactory
import com.example.viewmodel.ImportViewModel
import com.example.viewmodel.LibraryViewModel
import com.example.viewmodel.PlaylistViewModel
import com.example.viewmodel.SettingsViewModel
import com.example.ytdlp.DownloadNotificationHelper

class MainActivity : ComponentActivity() {

    private val appInstance by lazy { application as CrimsonReelApp }
    private val vmFactory by lazy { CrimsonReelViewModelFactory(appInstance) }

    private val libraryVm: LibraryViewModel by viewModels { vmFactory }
    private val playlistVm: PlaylistViewModel by viewModels { vmFactory }
    private val importVm: ImportViewModel by viewModels { vmFactory }
    private val settingsVm: SettingsViewModel by viewModels { vmFactory }

    private val sharedLinkState = mutableStateOf<String?>(null)
    private val openVideoIdState = mutableStateOf<Long?>(null)
    private val openRouteState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        handleIncomingIntent(intent)

        setContent {
            CrimsonReelTheme {
                com.example.ui.screens.FolderChooser(firstRun = true)
                if (appInstance.options.folderChosen == 1) com.example.ui.screens.UpdateNotice()
                CrimsonReelRoot(
                    libraryVm = libraryVm,
                    playlistVm = playlistVm,
                    importVm = importVm,
                    settingsVm = settingsVm,
                    playerController = appInstance.playerController,
                    ytDlpManager = appInstance.ytDlpManager,
                    downloadManager = appInstance.downloadManager,
                    repository = appInstance.repository,
                    sharedLinkEvent = sharedLinkState.value,
                    onSharedLinkConsumed = { sharedLinkState.value = null },
                    openVideoIdEvent = openVideoIdState.value,
                    onOpenVideoIdConsumed = { openVideoIdState.value = null },
                    openRouteEvent = openRouteState.value,
                    onOpenRouteConsumed = { openRouteState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        if (isFinishing) {
            appInstance.playerController.stopAndRelease()
        }
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) {
                sharedLinkState.value = text
            }
        }
        val videoId = intent.getLongExtra(DownloadNotificationHelper.EXTRA_OPEN_VIDEO_ID, -1L)
        if (videoId > 0L) {
            openVideoIdState.value = videoId
            intent.removeExtra(DownloadNotificationHelper.EXTRA_OPEN_VIDEO_ID)
        }
        val route = intent.getStringExtra(DownloadNotificationHelper.EXTRA_OPEN_ROUTE)
        if (!route.isNullOrBlank()) {
            openRouteState.value = route
            intent.removeExtra(DownloadNotificationHelper.EXTRA_OPEN_ROUTE)
        }
    }
}
