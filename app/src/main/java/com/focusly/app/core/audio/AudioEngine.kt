package com.focusly.app.core.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.app.AlarmManager
import android.app.PendingIntent
import android.net.Uri
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.focusly.app.core.datastore.SettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AudioState(
  val tracks: Map<String, Float> = emptyMap(),
  val sleepPlaying: Boolean = false,
  val focusSoundId: String? = null,
  val focusPlaying: Boolean = false,
  val masterVolume: Float = .7f,
  val timerEndAt: Long? = null,
  val timerRemainingMillis: Long = 0,
  val fadeEnabled: Boolean = true,
  val fading: Boolean = false,
  val error: String? = null,
  val sessionMinutes: Long = 45,
) {
  val playing: Boolean
    get() = (sleepPlaying && tracks.isNotEmpty()) || focusPlaying
}

@Singleton
class AudioEngine
@Inject
constructor(@ApplicationContext private val context: Context, private val settings: SettingsStore) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val mutableState = MutableStateFlow(AudioState())
  val state: StateFlow<AudioState> = mutableState.asStateFlow()
  private val players = mutableMapOf<String, ExoPlayer>()
  private var focusPlayer: ExoPlayer? = null
  private var previewPlayer: ExoPlayer? = null
  private var effectPlayer: ExoPlayer? = null
  private var focusVolume = .65f
  private var previewVolume = .65f
  private var effectVolume = .8f
  private var duckMultiplier = 1f
  private var fadeLevel = 1f
  private var fadeJob: Job? = null
  private var persistJob: Job? = null
  private var timerJob: Job? = null
  private val ready = CompletableDeferred<Unit>()
  private val alarms = context.getSystemService(AlarmManager::class.java)
  private val audioManager = context.getSystemService(AudioManager::class.java)
  private var focusHeld = false
  private var resumeSleepOnGain = false
  private var resumeFocusOnGain = false
  private val focusRequest =
    AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
      .setAudioAttributes(
        android.media.AudioAttributes.Builder()
          .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
          .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
      )
      .setOnAudioFocusChangeListener { change ->
        scope.launch {
          when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
              resumeSleepOnGain =
                change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT && state.value.sleepPlaying
              resumeFocusOnGain =
                change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT && state.value.focusPlaying
              focusHeld = false
              pausePlayback()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
              focusHeld = true
              duckMultiplier = 1f
              fadeLevel = 1f
              applyVolumes()
              if (resumeSleepOnGain) resumeAll()
              if (resumeFocusOnGain) resumeFocus()
              resumeSleepOnGain = false
              resumeFocusOnGain = false
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
              duckMultiplier = .2f
              applyVolumes()
            }
          }
        }
      }
      .build()

  init {
    val noisy =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
          pausePlayback()
        }
      }
    if (Build.VERSION.SDK_INT >= 33)
      context.registerReceiver(
        noisy,
        IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
        Context.RECEIVER_NOT_EXPORTED,
      )
    else context.registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    scope.launch {
      val preferences = settings.values.first()
      val tracks =
        SoundMath.decode(preferences[stringPreferencesKey("sounds_active_tracks")] ?: "")
          .filterKeys { SoundCatalog.find(it) != null }
      val end =
        preferences[longPreferencesKey("sounds_timer_end")]?.takeIf {
          it > System.currentTimeMillis()
        }
      mutableState.value =
        AudioState(
          tracks = tracks,
          masterVolume =
            SoundMath.volume(preferences[floatPreferencesKey("sounds_master_volume")] ?: .7f),
          timerEndAt = end,
          fadeEnabled = preferences[booleanPreferencesKey("sounds_fade")] ?: true,
          sessionMinutes = (preferences[longPreferencesKey("sounds_session_minutes")] ?: 45L).coerceIn(1, 1440),
        )
      armTimer(end)
      if (end == null && (preferences[longPreferencesKey("sounds_timer_end")] ?: 0L) != 0L)
        settings.putLong("sounds_timer_end", 0L)
      ready.complete(Unit)
    }
  }

  suspend fun awaitReady() { ready.await() }

  private fun timerIntent(end: Long): PendingIntent = PendingIntent.getBroadcast(context, 3210,
    Intent(context, SleepTimerReceiver::class.java).setAction("com.focusly.app.SLEEP_EXPIRE")
      .setData(Uri.parse("focusly://sleep-expiry")).putExtra("deadline", end),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

  private fun armTimer(end: Long?) {
    timerJob?.cancel()
    alarms.cancel(timerIntent(end ?: 0))
    if (end == null) return
    if (end > System.currentTimeMillis()) {
      runCatching {
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms())
          alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, timerIntent(end))
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, timerIntent(end))
      }
    }
    timerJob = scope.launch {
      while (state.value.timerEndAt == end) {
        val remaining = SoundMath.remainingMillis(end, System.currentTimeMillis())
        mutableState.value = state.value.copy(timerRemainingMillis = remaining)
        if (remaining == 0L) { expireSleepTimer(end); break }
        delay(minOf(remaining, 1_000L))
      }
    }
  }

  fun expireSleepTimer(expected: Long) {
    scope.launch {
      ready.await()
      val current = state.value
      if (current.timerEndAt != expected || expected > System.currentTimeMillis()) return@launch
      mutableState.value = current.copy(timerEndAt = null, timerRemainingMillis = 0)
      alarms.cancel(timerIntent(0))
      persist()
      if (current.fadeEnabled && current.sleepPlaying) fadeOut(30_000L)
      else {
        players.values.forEach { it.release() }; players.clear()
        mutableState.value = state.value.copy(sleepPlaying = false, fading = false)
        abandonIfIdle()
      }
    }
  }

  fun setSleepSessionDuration(minutes: Long) {
    scope.launch { ready.await(); mutableState.value = state.value.copy(sessionMinutes = minutes.coerceIn(1, 1440)); persist() }
  }

  fun endCurrentSleepSession(fade: Boolean = state.value.fadeEnabled) = setSleepTimer(state.value.sessionMinutes * 60_000L, fade)

  /** Quiesce live playback and delayed writes before importing settings. Selected tracks remain saved. */
  suspend fun prepareForRestore() = withContext(Dispatchers.Main.immediate) {
    ready.await()
    persistJob?.cancelAndJoin(); timerJob?.cancelAndJoin(); fadeJob?.cancelAndJoin()
    alarms.cancel(timerIntent(0))
    players.values.forEach { it.release() }; players.clear()
    focusPlayer?.release(); focusPlayer = null
    previewPlayer?.release(); previewPlayer = null
    effectPlayer?.release(); effectPlayer = null
    mutableState.value = state.value.copy(sleepPlaying=false, focusPlaying=false, focusSoundId=null,
      timerEndAt=null, timerRemainingMillis=0L, fading=false)
    saveAudioSettings(state.value)
    abandonIfIdle()
    context.stopService(Intent(context, AudioPlaybackService::class.java))
  }

  suspend fun restoreSettingsAfterBackup() = withContext(Dispatchers.Main.immediate) {
    ready.await(); persistJob?.cancel(); timerJob?.cancel(); fadeJob?.cancel()
    alarms.cancel(timerIntent(0))
    players.values.forEach { it.release() }; players.clear()
    focusPlayer?.release(); focusPlayer = null
    previewPlayer?.release(); previewPlayer = null
    val preferences = settings.snapshot()
    mutableState.value = AudioState(
      tracks = SoundMath.decode(preferences[stringPreferencesKey("sounds_active_tracks")] ?: "").filterKeys { SoundCatalog.find(it) != null },
      masterVolume = SoundMath.volume(preferences[floatPreferencesKey("sounds_master_volume")] ?: .7f),
      fadeEnabled = preferences[booleanPreferencesKey("sounds_fade")] ?: true,
      sessionMinutes = (preferences[longPreferencesKey("sounds_session_minutes")] ?: 45L).coerceIn(1, 1440))
    saveAudioSettings(state.value); abandonIfIdle()
    context.stopService(Intent(context, AudioPlaybackService::class.java))
  }

  private fun player(id: String, loop: Boolean = true): ExoPlayer? {
    val sound = SoundCatalog.find(id) ?: return null
    return ExoPlayer.Builder(context).build().apply {
      setWakeMode(androidx.media3.common.C.WAKE_MODE_LOCAL)
      setMediaItem(
        MediaItem.fromUri("android.resource://${context.packageName}/${sound.resourceId}")
      )
      repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
      addListener(
        object : Player.Listener {
          override fun onPlayerError(error: PlaybackException) {
            mutableState.value =
              state.value.copy(
                error = "Cannot play ${sound.name}. Try removing and adding this sound."
              )
          }
        }
      )
      prepare()
    }
  }

  private fun requestFocus(): Boolean {
    if (focusHeld) return true
    focusHeld =
      audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    if (focusHeld) {
      duckMultiplier = 1f
      applyVolumes()
    }
    if (!focusHeld)
      mutableState.value =
        state.value.copy(error = "Audio is in use by another app. Try playback again.")
    return focusHeld
  }

  private fun foreground() {
    if (state.value.playing)
      runCatching {
          ContextCompat.startForegroundService(
            context,
            Intent(context, AudioPlaybackService::class.java),
          )
        }
        .onFailure {
          players.values.forEach { it.pause() }
          focusPlayer?.pause()
          mutableState.value =
            state.value.copy(
              sleepPlaying = false,
              focusPlaying = false,
              error = "Background playback could not start. Open the app and try again.",
            )
          abandonIfIdle()
        }
  }

  fun playSound(id: String) {
    scope.launch {
      ready.await()
      if (SoundCatalog.find(id) == null) return@launch
      if (id !in state.value.tracks && state.value.tracks.size >= 10) {
        mutableState.value =
          state.value.copy(error = "Your mix already has 10 sounds. Remove one to add another.")
        return@launch
      }
      if (!requestFocus()) return@launch
      fadeJob?.cancel()
      fadeLevel = 1f
      val tracks = state.value.tracks + (id to (state.value.tracks[id] ?: .5f))
      mutableState.value =
        state.value.copy(tracks = tracks, sleepPlaying = true, fading = false, error = null)
      tracks.forEach { (sound, _) -> players.getOrPut(sound) { player(sound)!! }.play() }
      applyVolumes()
      foreground()
      persist()
    }
  }

  fun stopSound(id: String) {
    scope.launch {
      players.remove(id)?.release()
      val tracks = state.value.tracks - id
      mutableState.value =
        state.value.copy(
          tracks = tracks,
          sleepPlaying = state.value.sleepPlaying && tracks.isNotEmpty(),
        )
      persist()
      abandonIfIdle()
    }
  }

  fun setTrackVolume(id: String, value: Float) {
    scope.launch {
      if (id !in state.value.tracks) return@launch
      mutableState.value =
        state.value.copy(tracks = state.value.tracks + (id to SoundMath.volume(value)))
      applyVolumes()
      persist()
    }
  }

  fun setMasterVolume(value: Float) {
    scope.launch {
      mutableState.value = state.value.copy(masterVolume = SoundMath.volume(value))
      applyVolumes()
      persist()
    }
  }

  fun pauseAll() {
    scope.launch {
      fadeJob?.cancel()
      fadeLevel = 1f
      players.values.forEach { it.pause() }
      mutableState.value = state.value.copy(sleepPlaying = false, fading = false)
      applyVolumes()
      abandonIfIdle()
    }
  }

  fun resumeAll() {
    scope.launch {
      ready.await()
      if (state.value.tracks.isEmpty() || !requestFocus()) return@launch
      fadeJob?.cancel()
      fadeLevel = 1f
      state.value.tracks.forEach { (id, _) -> players.getOrPut(id) { player(id)!! }.play() }
      mutableState.value = state.value.copy(sleepPlaying = true, fading = false, error = null)
      applyVolumes()
      foreground()
    }
  }

  fun stopAll() {
    scope.launch {
      fadeJob?.cancel()
      fadeLevel = 1f
      players.values.forEach { it.release() }
      players.clear()
      mutableState.value =
        state.value.copy(
          tracks = emptyMap(),
          sleepPlaying = false,
          timerEndAt = null,
          timerRemainingMillis = 0,
          fading = false,
        )
      armTimer(null)
      persist()
      abandonIfIdle()
    }
  }

  fun loadMix(tracks: Map<String, Float>, play: Boolean = true) {
    scope.launch {
      ready.await()
      fadeJob?.cancel()
      fadeLevel = 1f
      players.values.forEach { it.release() }
      players.clear()
      val valid =
        tracks
          .filterKeys { SoundCatalog.find(it) != null }
          .entries
          .take(10)
          .associate { it.key to SoundMath.volume(it.value) }
      mutableState.value =
        state.value.copy(tracks = valid, sleepPlaying = false, fading = false, error = null)
      persist()
      if (play) resumeAll()
    }
  }

  fun setSleepTimer(durationMillis: Long?, fade: Boolean = state.value.fadeEnabled) {
    scope.launch {
      ready.await()
      fadeJob?.cancel()
      fadeLevel = 1f
      val end = durationMillis?.takeIf { it > 0 }?.let { System.currentTimeMillis() + it }
      mutableState.value =
        state.value.copy(
          timerEndAt = end,
          timerRemainingMillis = durationMillis ?: 0,
          fadeEnabled = fade,
          fading = false,
        )
      armTimer(end)
      applyVolumes()
      persist()
    }
  }

  fun fadeOut(duration: Long) {
    fadeJob?.cancel()
    fadeJob =
      scope.launch {
        mutableState.value = state.value.copy(fading = true)
        val start = System.currentTimeMillis()
        do {
          fadeLevel = SoundMath.fadeMultiplier(System.currentTimeMillis() - start, duration)
          applyVolumes()
          delay(100L)
        } while (fadeLevel > 0f)
        players.values.forEach { it.release() }; players.clear()
        fadeLevel = 1f
        mutableState.value = state.value.copy(sleepPlaying = false, fading = false)
        applyVolumes()
        abandonIfIdle()
      }
  }

  fun playFocus(id: String, volume: Float = .65f) {
    scope.launch {
      if (SoundCatalog.find(id) == null || !requestFocus()) return@launch
      if (state.value.focusSoundId == id && focusPlayer != null) {
        focusVolume = SoundMath.volume(volume)
        focusPlayer?.play()
        mutableState.value = state.value.copy(focusPlaying = true)
        applyVolumes()
        foreground()
        return@launch
      }
      focusPlayer?.release()
      focusPlayer = player(id)
      focusVolume = SoundMath.volume(volume)
      mutableState.value = state.value.copy(focusSoundId = id, focusPlaying = true, error = null)
      applyVolumes()
      focusPlayer?.play()
      foreground()
    }
  }

  fun pauseFocus() {
    scope.launch {
      focusPlayer?.pause()
      mutableState.value = state.value.copy(focusPlaying = false)
      abandonIfIdle()
    }
  }

  fun resumeFocus() {
    scope.launch {
      val id = state.value.focusSoundId ?: return@launch
      if (!requestFocus()) return@launch
      if (focusPlayer == null) focusPlayer = player(id)
      focusPlayer?.play()
      mutableState.value = state.value.copy(focusPlaying = true)
      applyVolumes()
      foreground()
    }
  }

  fun stopFocus() {
    scope.launch {
      focusPlayer?.release()
      focusPlayer = null
      mutableState.value = state.value.copy(focusSoundId = null, focusPlaying = false)
      abandonIfIdle()
    }
  }

  fun setFocusVolume(value: Float) {
    scope.launch {
      focusVolume = SoundMath.volume(value)
      applyVolumes()
    }
  }

  fun preview(id: String, volume: Float = .65f) {
    scope.launch {
      previewPlayer?.release()
      previewPlayer = player(id)
      previewVolume = SoundMath.volume(volume)
      previewPlayer?.volume = previewVolume * duckMultiplier
      previewPlayer?.play()
    }
  }

  fun stopPreview() {
    scope.launch {
      previewPlayer?.release()
      previewPlayer = null
    }
  }

  fun playEffect(id: String = "singing_bowl", volume: Float = .8f) {
    scope.launch {
      effectPlayer?.release()
      effectPlayer = player(id, loop = false)
      effectVolume = SoundMath.volume(volume)
      effectPlayer?.volume = effectVolume * duckMultiplier
      effectPlayer?.play()
      effectPlayer?.addListener(
        object : Player.Listener {
          override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
              effectPlayer?.release()
              effectPlayer = null
            }
          }
        }
      )
    }
  }

  fun pausePlayback() {
    pauseAll()
    pauseFocus()
    stopPreview()
  }

  fun resumePlayback() {
    if (state.value.tracks.isNotEmpty()) resumeAll()
    if (state.value.focusSoundId != null) resumeFocus()
  }

  fun stopPlayback() {
    stopAll()
    stopFocus()
    stopPreview()
  }

  fun clearError() {
    mutableState.value = state.value.copy(error = null)
  }

  private fun applyVolumes() {
    players.forEach { (id, player) ->
      player.volume =
        (state.value.tracks[id] ?: .5f) * state.value.masterVolume * fadeLevel * duckMultiplier
    }
    focusPlayer?.volume = focusVolume * state.value.masterVolume * duckMultiplier
    previewPlayer?.volume = previewVolume * duckMultiplier
    effectPlayer?.volume = effectVolume * duckMultiplier
  }

  private fun abandonIfIdle() {
    if (!state.value.playing && focusHeld) {
      audioManager.abandonAudioFocusRequest(focusRequest)
      focusHeld = false
    }
  }

  private fun persist() {
    persistJob?.cancel()
    persistJob =
      scope.launch {
        delay(200L)
        val current = state.value
        saveAudioSettings(current)
      }
  }

  private suspend fun saveAudioSettings(current: AudioState) = settings.atomicEdit {
    it[stringPreferencesKey("sounds_active_tracks")] = SoundMath.encode(current.tracks)
    it[floatPreferencesKey("sounds_master_volume")] = current.masterVolume
    it[longPreferencesKey("sounds_timer_end")] = current.timerEndAt ?: 0L
    it[booleanPreferencesKey("sounds_fade")] = current.fadeEnabled
    it[longPreferencesKey("sounds_session_minutes")] = current.sessionMinutes
  }
}
