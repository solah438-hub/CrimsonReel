package com.example.media

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.view.KeyEvent
import androidx.media3.common.Player

/** One local session per visible player. Android routes volume directly to the media stream. */
internal class HeadsetControls(
    context: Context,
    private val player: Player,
    cancelCountdown: () -> Unit
) : Player.Listener, AutoCloseable {
    private val session = MediaSession(context, "CrimsonReel")
    private val buttons = HeadsetButtons(
        playing = { player.playWhenReady && player.playbackState != Player.STATE_ENDED },
        play = {
            if (player.playbackState == Player.STATE_ENDED) {
                cancelCountdown()
                player.seekTo(0L)
            }
            player.play()
        },
        pause = {
            cancelCountdown()
            player.pause()
        }
    )

    init {
        session.setPlaybackToLocal(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
        session.setCallback(buttons)
        player.addListener(this)
        publishState()
        session.isActive = true
    }

    override fun onEvents(player: Player, events: Player.Events) = publishState()

    private fun publishState() {
        val state = when {
            player.playbackState == Player.STATE_ENDED -> PlaybackState.STATE_STOPPED
            !player.playWhenReady -> PlaybackState.STATE_PAUSED
            player.isPlaying -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_BUFFERING
        }
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE)
            .setState(state, player.currentPosition, if (player.isPlaying) player.playbackParameters.speed else 0f)
            .build())
    }

    override fun close() {
        buttons.enabled = false
        player.removeListener(this)
        session.setCallback(null)
        session.release()
    }
}

internal class HeadsetButtons(
    private val playing: () -> Boolean,
    private val play: () -> Unit,
    private val pause: () -> Unit
) : MediaSession.Callback() {
    var enabled = true

    override fun onPlay() { if (enabled) play() }
    override fun onPause() { if (enabled) pause() }

    @Suppress("DEPRECATION")
    override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
        if (!enabled || mediaButtonIntent.action != Intent.ACTION_MEDIA_BUTTON) return false
        val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
        val command = when (event.keyCode) {
            KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ->
                if (playing()) pause else play
            KeyEvent.KEYCODE_MEDIA_PLAY -> play
            KeyEvent.KEYCODE_MEDIA_PAUSE -> pause
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) command()
        return true
    }
}
