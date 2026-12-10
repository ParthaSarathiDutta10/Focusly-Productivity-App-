package com.focusly.app.core.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.focusly.app.MainActivity
import com.focusly.app.core.datastore.SettingsStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@AndroidEntryPoint
class AudioPlaybackService : Service() {
  @Inject lateinit var audio: AudioEngine
  @Inject lateinit var repository: com.focusly.app.domain.repository.AppRepository
  @Inject lateinit var settings: SettingsStore
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private lateinit var session: MediaSession
  private var hasPlayed = false

  override fun onCreate() {
    super.onCreate()
    getSystemService(NotificationManager::class.java)
      .createNotificationChannel(
        NotificationChannel(CHANNEL, "Sound Playback", NotificationManager.IMPORTANCE_LOW).apply {
          description = "Background focus and sleep audio controls"
          setSound(null, null)
        }
      )
    session =
      MediaSession(this, "FocuslyAudio").apply {
        setCallback(
          object : MediaSession.Callback() {
            override fun onPlay() {
              playFromExternalControl()
            }

            override fun onPause() {
              audio.pausePlayback()
            }

            override fun onStop() {
              audio.stopPlayback()
              stopSelf()
            }
          }
        )
        isActive = true
      }
    ServiceCompat.startForeground(
      this,
      NOTIFICATION,
      notification(audio.state.value),
      ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
    )
    scope.launch {
      audio.state
        .map { Triple(it.playing, it.tracks.keys, it.focusSoundId) }
        .distinctUntilChanged()
        .collect {
          val current = audio.state.value
          if (current.playing) hasPlayed = true
          session.setPlaybackState(
            PlaybackState.Builder()
              .setActions(
                PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP
              )
              .setState(
                if (current.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                if (current.playing) 1f else 0f,
              )
              .build()
          )
          if (!current.playing && hasPlayed) {
            ServiceCompat.stopForeground(
              this@AudioPlaybackService,
              ServiceCompat.STOP_FOREGROUND_REMOVE,
            )
            stopSelf()
          } else
            getSystemService(NotificationManager::class.java)
              .notify(NOTIFICATION, notification(current))
        }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      PAUSE -> scope.launch {
        audio.awaitReady(); audio.pausePlayback()
        ServiceCompat.stopForeground(this@AudioPlaybackService, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf()
      }
      PLAY -> playFromExternalControl()
      STOP -> {
        audio.stopPlayback()
        stopSelf()
      }
    }
    return START_NOT_STICKY
  }

  private fun playFromExternalControl() { scope.launch {
    audio.awaitReady()
    // Saved widget/media intents cannot resume a protected app. In-app controls use AudioEngine
    // after its security gate; existing foreground playback can continue while the app is locked.
    if (settings.snapshot()[booleanPreferencesKey("security_app")] != true) {
      if (audio.state.value.tracks.isEmpty() && audio.state.value.focusSoundId == null) {
        val mix = repository.mixes.first().firstOrNull()
        if (mix != null) {
          val tracks = repository.mixTracks.first().filter { it.mixId == mix.id }.associate { it.soundId to it.volume }
          audio.loadMix(tracks)
        }
      } else audio.resumePlayback()
    }
    if (!audio.state.value.playing) {
      ServiceCompat.stopForeground(this@AudioPlaybackService, ServiceCompat.STOP_FOREGROUND_REMOVE)
      stopSelf()
    }
  } }

  private fun notification(state: AudioState): Notification {
    val names =
      state.tracks.keys.mapNotNull { SoundCatalog.find(it)?.name } +
        listOfNotNull(state.focusSoundId?.let { SoundCatalog.find(it)?.name })
    val toggle = if (state.playing) PAUSE else PLAY
    return Notification.Builder(this, CHANNEL)
      .setSmallIcon(android.R.drawable.ic_media_play)
      .setContentTitle(if (state.playing) "Focusly • Ambient audio" else "Focusly • Audio paused")
      .setContentText(names.joinToString(" · ").ifBlank { "Preparing your sounds" })
      .setContentIntent(
        PendingIntent.getActivity(
          this,
          900,
          Intent(this, MainActivity::class.java).putExtra("route", "sounds").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      )
      .setOnlyAlertOnce(true)
      .setOngoing(state.playing)
      .setCategory(Notification.CATEGORY_TRANSPORT)
      .addAction(
        if (state.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
        if (state.playing) "Pause" else "Play",
        action(toggle, 901),
      )
      .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", action(STOP, 902))
      .setStyle(
        Notification.MediaStyle()
          .setMediaSession(session.sessionToken)
          .setShowActionsInCompactView(0, 1)
      )
      .build()
  }

  private fun action(action: String, request: Int): PendingIntent =
    PendingIntent.getService(
      this,
      request,
      Intent(this, AudioPlaybackService::class.java).setAction(action),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  override fun onDestroy() {
    if (audio.state.value.playing) audio.pausePlayback()
    scope.cancel()
    session.release()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    const val CHANNEL = "sound_playback"
    const val NOTIFICATION = 3100
    const val PLAY = "com.focusly.app.audio.PLAY"
    const val PAUSE = "com.focusly.app.audio.PAUSE"
    const val STOP = "com.focusly.app.audio.STOP"
  }
}
