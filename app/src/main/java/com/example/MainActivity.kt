package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import android.view.WindowManager
import com.example.ui.screens.UnlockScreen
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

class MainActivity : FragmentActivity() {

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
        protectWindow(appInstance.appLock.enabled)

        setContent {
            CrimsonReelTheme {
                val guard = appInstance.appLock
                val enabled = guard.enabled
                val locked = guard.locked
                androidx.compose.runtime.SideEffect {
                    protectWindow(enabled)
                    lockScreenRendered = locked
                    if (locked == guard.locked) window.decorView.alpha = 1f
                }
                if (locked) {
                    UnlockScreen(guard)
                } else {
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
    }

    private fun protectWindow(enabled: Boolean) {
        if (enabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStart() {
        appInstance.appLock.enter()
        if (appInstance.appLock.locked) window.decorView.alpha = 0f
        super.onStart()
    }

    override fun onResume() {
        super.onResume()
        if (!appInstance.appLock.locked) window.decorView.alpha = 1f
        else window.decorView.post { if (lockScreenRendered) window.decorView.alpha = 1f }
    }

    private var lockScreenRendered = false

    override fun onStop() {
        val guard = appInstance.appLock
        if (guard.enabled) window.decorView.alpha = 0f
        guard.leave(isChangingConfigurations)
        super.onStop()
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
                if (appInstance.appLock.enabled) {
                    startActivity(Intent(this, SharePanelActivity::class.java).apply {
                        action = Intent.ACTION_SEND
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    })
                    intent.removeExtra(Intent.EXTRA_TEXT)
                } else sharedLinkState.value = text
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
