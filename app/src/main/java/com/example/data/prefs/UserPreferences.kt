package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.crimsonDataStore by preferencesDataStore(name = "crimson_reel_prefs")

// Before 1.1.2 the vertical switch was the only persisted seek preference.
internal fun savedSwipeSeek(enabled: Boolean?, legacyVertical: Boolean?): Boolean =
    enabled ?: legacyVertical ?: false

data class UserPreferences(
    val autoPlayNext: Boolean = true,
    val defaultSpeed: Float = 1.0f,
    val doubleTapSeekSeconds: Int = 10,
    val holdFor2xSpeed: Boolean = true,
    val brightnessVolumeGestures: Boolean = true,
    val swipeSeekEnabled: Boolean = false,
    val verticalSwipeSeekDefault: Boolean = false,
    val hardwareDecodingPriority: Boolean = true,
    val cacheLimitMb: Int = 512,
    val gestureSensitivity: Float = 1.0f,
    val multiConnectionDownloads: Boolean = true,
    val downloadConnections: Int = 8,
    val volumeBoostPercent: Int = 100,
    val audioSyncDelayMs: Int = 0
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val DOUBLE_TAP_SEEK = intPreferencesKey("double_tap_seek")
        val HOLD_FOR_2X = booleanPreferencesKey("hold_for_2x")
        val BV_GESTURES = booleanPreferencesKey("bv_gestures")
        val SWIPE_SEEK = booleanPreferencesKey("swipe_seek")
        val VSEEK_DEFAULT = booleanPreferencesKey("vseek_default")
        val HW_DECODING = booleanPreferencesKey("hw_decoding")
        val CACHE_LIMIT_MB = intPreferencesKey("cache_limit_mb")
        val GESTURE_SENSITIVITY = floatPreferencesKey("gesture_sensitivity")
        val MULTI_CONNECTION_DL = booleanPreferencesKey("multi_connection_dl")
        val DOWNLOAD_CONNECTIONS = intPreferencesKey("download_connections")
        val VOLUME_BOOST_PCT = intPreferencesKey("volume_boost_pct")
        val AUDIO_SYNC_DELAY_MS = intPreferencesKey("audio_sync_delay_ms")
    }

    val preferences: Flow<UserPreferences> = context.crimsonDataStore.data.map { prefs ->
        UserPreferences(
            autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            defaultSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            doubleTapSeekSeconds = prefs[Keys.DOUBLE_TAP_SEEK] ?: 10,
            holdFor2xSpeed = prefs[Keys.HOLD_FOR_2X] ?: true,
            brightnessVolumeGestures = prefs[Keys.BV_GESTURES] ?: true,
            swipeSeekEnabled = savedSwipeSeek(prefs[Keys.SWIPE_SEEK], prefs[Keys.VSEEK_DEFAULT]),
            verticalSwipeSeekDefault = prefs[Keys.VSEEK_DEFAULT] ?: false,
            hardwareDecodingPriority = prefs[Keys.HW_DECODING] ?: true,
            cacheLimitMb = prefs[Keys.CACHE_LIMIT_MB] ?: 512,
            gestureSensitivity = prefs[Keys.GESTURE_SENSITIVITY] ?: 1.0f,
            multiConnectionDownloads = prefs[Keys.MULTI_CONNECTION_DL] ?: true,
            downloadConnections = (prefs[Keys.DOWNLOAD_CONNECTIONS] ?: 8).coerceIn(1, 16),
            volumeBoostPercent = (prefs[Keys.VOLUME_BOOST_PCT] ?: 100).coerceIn(100, 200),
            audioSyncDelayMs = (prefs[Keys.AUDIO_SYNC_DELAY_MS] ?: 0).coerceIn(-500, 500)
        )
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.crimsonDataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        context.crimsonDataStore.edit { it[Keys.DEFAULT_SPEED] = speed }
    }

    suspend fun setDoubleTapSeekSeconds(seconds: Int) {
        context.crimsonDataStore.edit { it[Keys.DOUBLE_TAP_SEEK] = seconds }
    }

    suspend fun setHoldFor2xSpeed(enabled: Boolean) {
        context.crimsonDataStore.edit { it[Keys.HOLD_FOR_2X] = enabled }
    }

    suspend fun setBrightnessVolumeGestures(enabled: Boolean) {
        context.crimsonDataStore.edit { it[Keys.BV_GESTURES] = enabled }
    }

    suspend fun setSwipeSeekEnabled(enabled: Boolean) {
        context.crimsonDataStore.edit { it[Keys.SWIPE_SEEK] = enabled }
    }

    suspend fun setVerticalSwipeSeekDefault(enabled: Boolean) {
        context.crimsonDataStore.edit { it[Keys.VSEEK_DEFAULT] = enabled }
    }

    suspend fun setHardwareDecodingPriority(enabled: Boolean) {
        context.crimsonDataStore.edit { it[Keys.HW_DECODING] = enabled }
    }

    suspend fun setCacheLimitMb(limitMb: Int) {
        context.crimsonDataStore.edit { it[Keys.CACHE_LIMIT_MB] = limitMb }
    }

    suspend fun setGestureSensitivity(value: Float) {
        context.crimsonDataStore.edit { it[Keys.GESTURE_SENSITIVITY] = value }
    }

    suspend fun setMultiConnectionDownloads(enabled: Boolean) {
        context.crimsonDataStore.edit { it[Keys.MULTI_CONNECTION_DL] = enabled }
    }

    suspend fun setDownloadConnections(connections: Int) {
        context.crimsonDataStore.edit { it[Keys.DOWNLOAD_CONNECTIONS] = connections.coerceIn(1, 16) }
    }

    suspend fun setVolumeBoostPercent(percent: Int) {
        context.crimsonDataStore.edit { it[Keys.VOLUME_BOOST_PCT] = percent.coerceIn(100, 200) }
    }

    suspend fun setAudioSyncDelayMs(delayMs: Int) {
        context.crimsonDataStore.edit { it[Keys.AUDIO_SYNC_DELAY_MS] = delayMs.coerceIn(-500, 500) }
    }
}
