package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.ui.Modifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

internal suspend fun awaitPauseTimeout(minutes: Int, tick: (Int) -> Unit, onTimeout: () -> Unit) {
    if (minutes <= 0) return
    delay(minutes * 60_000L)
    for (seconds in 30 downTo 1) {
        tick(seconds)
        delay(1000L)
    }
    onTimeout()
}

@Composable
internal fun PauseTimeout(minutes: Int, lockEnabled: Boolean, onResume: () -> Unit, onClose: () -> Unit, onTimeout: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val expire by rememberUpdatedState(onTimeout)
    var seconds by remember { mutableIntStateOf(0) }
    var reset by remember { mutableIntStateOf(0) }
    LaunchedEffect(owner, minutes, reset) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                awaitPauseTimeout(minutes, { seconds = it }, expire)
            } finally {
                seconds = 0
            }
        }
    }
    if (seconds > 0) {
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Still watching?") },
            text = {
                val action = if (lockEnabled) "close the video and lock CrimsonReel" else "close the video"
                Text("We’ll save your place and $action in $seconds s.")
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth()) {
                    Button(onClick = { seconds = 0; reset++; onResume() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Resume playback")
                    }
                    TextButton(onClick = { seconds = 0; reset++ }, modifier = Modifier.fillMaxWidth()) {
                        Text("Keep paused")
                    }
                }
            },
            dismissButton = { TextButton(onClick = onClose) { Text("Close video") } }
        )
    }
}
