@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens

import com.example.ui.theme.pageBackground

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.TapAnimStyle
import com.example.ui.components.TapAnimatedIcon
import com.example.util.FormatUtils
import com.example.viewmodel.SettingsUiState
import com.example.ytdlp.YtEngineStatus

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onRefreshStats: () -> Unit,
    onAutoPlayChanged: (Boolean) -> Unit,
    onHwDecodingChanged: (Boolean) -> Unit,
    onHold2xChanged: (Boolean) -> Unit,
    onBvGesturesChanged: (Boolean) -> Unit,
    onSwipeSeekChanged: (Boolean) -> Unit,
    onVSeekDefaultChanged: (Boolean) -> Unit,
    onDefaultSpeedChanged: (Float) -> Unit,
    onDoubleTapSeekChanged: (Int) -> Unit,
    onCacheLimitChanged: (Int) -> Unit,
    onGestureSensitivityChanged: (Float) -> Unit,
    onMultiConnectionChanged: (Boolean) -> Unit = {},
    onDownloadConnectionsChanged: (Int) -> Unit = {},
    onVolumeBoostChanged: (Int) -> Unit = {},
    onAudioSyncChanged: (Int) -> Unit = {},
    onClearCache: () -> Unit,
    onResetPositions: () -> Unit,
    onInitEngine: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) { onRefreshStats() }

    var confirmReset by remember { mutableStateOf(false) }
    var clearTapCount by remember { mutableIntStateOf(0) }
    var resetTapCount by remember { mutableIntStateOf(0) }
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    var page by remember { mutableStateOf("") }
    val app = com.example.reelApp()
    val options = app.options
    BackHandler(page.isNotEmpty()) { page = "" }
    AnimatedContent(targetState = page, modifier = modifier.fillMaxSize(), transitionSpec = {
        if (options.reduced == 1) fadeIn(tween(85)) togetherWith fadeOut(tween(85))
        else {
            val sign = if (targetState.isEmpty()) -1 else 1
            (slideInHorizontally(tween(230)) { sign * it / 9 } + fadeIn(tween(190))) togetherWith fadeOut(tween(100))
        }
    }, label = "Settings page") { section ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp + navBarBottom),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().pageBackground()
        ) {
            item { SettingsHeading(section) { page = "" } }
            if (section.isEmpty()) item { SettingsHome { page = it } }
            if (section == "Appearance") item {
                SettingsGroupCard("Theme and library") {
                    Choices("Color theme", options.theme, listOf("Midnight", "AMOLED black", "Ocean", "Iris", "Aurora")) { options.theme = it }
                    Choices("Library layout", options.columns, listOf("Auto", "List", "2 columns", "3 columns", "4 columns")) { options.columns = it }
                    SettingsToggleRow("Reduce motion", "Use fades in place of slides and bouncing icons.",
                        options.reduced == 1, { options.reduced = if (it) 1 else 0 }, "reduce_motion")
                }
            }
            if (section == "Security") item { SecuritySettings() }
            if (section == "Updates") item { UpdatePanel() }
            if (section == "Downloads" || section == "Storage") item { FolderChooser() }
            if (section == "Downloads") item {
                SettingsGroupCard("Network and quality") {
                    SettingsToggleRow("Wi-Fi only", "Pause transfers when Wi-Fi disconnects and resume on return.",
                        options.wifi == 1, { options.wifi = if (it) 1 else 0; app.downloadManager.reconcile() }, "wifi_only")
                    val heights = listOf(0, 360, 480, 720, 1080, 1440, 2160)
                    Choices("Preferred quality", heights.indexOf(options.quality), heights.map { if (it == 0) "Best" else it.toString()+"p" }) {
                        options.quality = heights[it]
                    }
                    Text("Uses the closest available quality at or below your choice, or the lowest available. You can override it per video.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
                }
            }
            if (section == "Gestures") item { PracticeButton() }

            // Playback Section
            if (section == "Playback") item {
                SettingsGroupCard(title = stringResource(R.string.settings_section_playback)) {
                    val minutes = listOf(1, 2, 5, 10, 15, 30, 60, 0)
                    Choices("Still watching? Ask after a pause", minutes.indexOf(options.pauseMinutes),
                        minutes.map { if (it == 0) "Never" else "$it min" }) {
                        options.pauseMinutes = minutes[it]
                    }
                    Text("The screen stays on while the player is open. If you don’t answer within 30 seconds, " +
                        "the video closes and your progress is saved. " +
                        if (app.appLock.enabled) "CrimsonReel locks immediately." else "Android’s screen timeout takes over.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_autoplay),
                        subtitle = stringResource(R.string.settings_autoplay_desc),
                        checked = uiState.prefs.autoPlayNext,
                        onCheckedChange = onAutoPlayChanged,
                        testTag = "settings_autoplay_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_hw_accel),
                        subtitle = stringResource(R.string.settings_hw_accel_desc),
                        checked = uiState.prefs.hardwareDecodingPriority,
                        onCheckedChange = onHwDecodingChanged,
                        testTag = "settings_hw_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = "Default playback speed",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)) { spd ->
                                val selected = uiState.prefs.defaultSpeed == spd
                                FilterChip(
                                    selected = selected,
                                    onClick = { onDefaultSpeedChanged(spd) },
                                    label = { Text(FormatUtils.formatSpeed(spd), style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = "Double-tap skip interval",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(5, 10, 15, 30)) { sec ->
                                val selected = uiState.prefs.doubleTapSeekSeconds == sec
                                FilterChip(
                                    selected = selected,
                                    onClick = { onDoubleTapSeekChanged(sec) },
                                    label = { Text("${sec}s", style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Default volume boost",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${uiState.prefs.volumeBoostPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.prefs.volumeBoostPercent > 100) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(100, 125, 150, 200)) { pct ->
                                val selected = uiState.prefs.volumeBoostPercent == pct
                                FilterChip(
                                    selected = selected,
                                    onClick = { onVolumeBoostChanged(pct) },
                                    label = { Text("$pct%", style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        val sign = if (uiState.prefs.audioSyncDelayMs > 0) "+" else ""
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Bluetooth audio sync",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${sign}${uiState.prefs.audioSyncDelayMs} ms",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.prefs.audioSyncDelayMs != 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Use negative (−) offset when Bluetooth audio lags behind video",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(-200, -100, 0, 100, 200)) { ms ->
                                val label = if (ms > 0) "+${ms}ms" else "${ms}ms"
                                val selected = uiState.prefs.audioSyncDelayMs == ms
                                FilterChip(
                                    selected = selected,
                                    onClick = { onAudioSyncChanged(ms) },
                                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Gestures & Long Video Section
            if (section == "Gestures") item {
                SettingsGroupCard(title = stringResource(R.string.settings_section_gestures)) {
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_hold_speed),
                        subtitle = stringResource(R.string.settings_hold_speed_desc),
                        checked = uiState.prefs.holdFor2xSpeed,
                        onCheckedChange = onHold2xChanged,
                        testTag = "settings_hold2x_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_bv_gestures),
                        subtitle = stringResource(R.string.settings_bv_gestures_desc),
                        checked = uiState.prefs.brightnessVolumeGestures,
                        onCheckedChange = onBvGesturesChanged,
                        testTag = "settings_bv_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_swipe_seek),
                        subtitle = stringResource(R.string.settings_swipe_seek_desc),
                        checked = uiState.prefs.swipeSeekEnabled,
                        onCheckedChange = onSwipeSeekChanged,
                        testTag = "settings_swipe_seek_switch"
                    )
                    if (uiState.prefs.swipeSeekEnabled) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            title = stringResource(R.string.settings_vseek_default),
                            subtitle = stringResource(R.string.settings_vseek_default_desc),
                            checked = uiState.prefs.verticalSwipeSeekDefault,
                            onCheckedChange = onVSeekDefaultChanged,
                            testTag = "settings_vseek_switch"
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Scrub & swipe sensitivity",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${(uiState.prefs.gestureSensitivity * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = uiState.prefs.gestureSensitivity,
                            onValueChange = onGestureSensitivityChanged,
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    }
                }
            }

            // Memory & Cache Section
            if (section == "Storage") item {
                SettingsGroupCard(title = stringResource(R.string.settings_section_storage)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Stream segment cache used",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatBytes(uiState.cacheBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Downloaded videos folder",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatBytes(uiState.downloadsBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "LRU stream cache ceiling",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(256, 512, 1024, 2048)) { mb ->
                                val selected = uiState.prefs.cacheLimitMb == mb
                                FilterChip(
                                    selected = selected,
                                    onClick = { onCacheLimitChanged(mb) },
                                    label = {
                                        Text(
                                            text = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    clearTapCount++
                                    onClearCache()
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("clear_cache_button")
                            ) {
                                TapAnimatedIcon(
                                    imageVector = Icons.Outlined.CleaningServices,
                                    contentDescription = null,
                                    animStyle = TapAnimStyle.TILT,
                                    triggerCount = clearTapCount,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    size = 18.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_clear_cache))
                            }
                            OutlinedButton(
                                onClick = {
                                    resetTapCount++
                                    confirmReset = true
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reset_history_button")
                            ) {
                                TapAnimatedIcon(
                                    imageVector = Icons.Outlined.RestartAlt,
                                    contentDescription = null,
                                    animStyle = TapAnimStyle.SPIN_ONCE,
                                    triggerCount = resetTapCount,
                                    tint = MaterialTheme.colorScheme.error,
                                    size = 18.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_reset_history),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Embedded Engine Status Section
            if (section == "Downloads") item {
                SettingsGroupCard(title = stringResource(R.string.settings_section_engine)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Memory,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "yt-dlp + FFmpeg (bundled)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = when (uiState.engineStatus) {
                                            YtEngineStatus.READY -> "Initialized & ready offline"
                                            YtEngineStatus.INITIALIZING -> "Unpacking native binaries…"
                                            YtEngineStatus.ERROR -> uiState.engineError ?: "Failed to initialize"
                                            YtEngineStatus.UNINITIALIZED -> "Initializes automatically on first link"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (uiState.engineStatus != YtEngineStatus.READY) {
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = onInitEngine,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text("Verify / Initialize Engine")
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsToggleRow(
                        title = "Multi-connection downloads",
                        subtitle = "Fetch parallel fragments and 10 MB chunks with auto-retry for faster saves",
                        checked = uiState.prefs.multiConnectionDownloads,
                        onCheckedChange = onMultiConnectionChanged,
                        testTag = "settings_multi_conn_switch"
                    )
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.prefs.multiConnectionDownloads,
                        enter = androidx.compose.animation.expandVertically(tween(205)) + androidx.compose.animation.fadeIn(tween(155)),
                        exit = androidx.compose.animation.shrinkVertically(tween(165)) + androidx.compose.animation.fadeOut(tween(95))
                    ) {
                        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            Text(
                                text = "Parallel connections",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf(4, 8, 12, 16)) { count ->
                                    val selected = uiState.prefs.downloadConnections == count
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onDownloadConnectionsChanged(count) },
                                        label = { Text("${count}×", style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (section == "Storage") item { StorageFiles(onRefreshStats) }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Reset all resume positions?") },
            text = {
                Text("This clears saved timestamps for every video in your library. Your video files and playlists stay untouched.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onResetPositions()
                    confirmReset = false
                }) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
internal fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            modifier = Modifier
        )
    }
}
