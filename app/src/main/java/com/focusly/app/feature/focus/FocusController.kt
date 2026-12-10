package com.focusly.app.feature.focus

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.focusly.app.MainActivity
import com.focusly.app.core.audio.AudioEngine
import com.focusly.app.core.database.FocusSessionEntity
import com.focusly.app.domain.repository.AppRepository
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class FocusController
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val store: FocusStore,
  private val repository: AppRepository,
  private val audio: AudioEngine,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val mutex = Mutex()
  private val ready = CompletableDeferred<Unit>()
  private val alarm = context.getSystemService(AlarmManager::class.java)
  private val notifications = context.getSystemService(NotificationManager::class.java)
  private val _snapshot = MutableStateFlow(FocusSnapshot())
  private val _settings = MutableStateFlow(FocusSettings())
  private val _now = MutableStateFlow(System.currentTimeMillis())
  private val _preciseAlerts = MutableStateFlow(true)
  private val _error = MutableStateFlow<String?>(null)
  val snapshot = _snapshot.asStateFlow()
  val settings = _settings.asStateFlow()
  val now = _now.asStateFlow()
  val preciseAlerts = _preciseAlerts.asStateFlow()
  val error = _error.asStateFlow()

  init {
    createChannels()
    scope.launch {
      _settings.value = store.settings.first()
      _snapshot.value = store.snapshot.first()
      mutex.withLock { restoreSchedulingLocked(false) }
      // Release the ticker and commands only after silent recovery has committed its state.
      ready.complete(Unit)
      store.settings.distinctUntilChanged().collect { _settings.value = it }
    }
    scope.launch {
      ready.await()
      while (true) {
        // Idle timers suspend on state, avoiding background wakeups and idle recompositions.
        _snapshot.first { it.status == FocusStatus.RUNNING }
        while (_snapshot.value.status == FocusStatus.RUNNING) {
          _now.value = System.currentTimeMillis()
          val current = _snapshot.value
          if (FocusMath.remaining(current, _now.value) == 0L) complete(current.token)
          if (_snapshot.value.status == FocusStatus.RUNNING) delay(500)
        }
      }
    }
  }

  suspend fun restoreScheduling(restoreAudio: Boolean = true) {
    ready.await()
    mutex.withLock { restoreSchedulingLocked(restoreAudio) }
  }

  private suspend fun restoreSchedulingLocked(restoreAudio: Boolean) {
    val value = _snapshot.value
    if (
      value.status == FocusStatus.RUNNING &&
        FocusMath.remaining(value, System.currentTimeMillis()) == 0L
    ) {
      completeLocked(value.token, restoreAudio)
    } else {
      scheduleCurrent()
      if (restoreAudio) syncAudio()
      updateNotification()
    }
  }

  suspend fun toggle() {
    ready.await()
    mutex.withLock {
      val current = _snapshot.value
      val now = System.currentTimeMillis()
      persist(
        if (current.status == FocusStatus.RUNNING) FocusMath.pause(current, now)
        else FocusMath.start(current, now)
      )
    }
  }

  suspend fun pause() {
    ready.await()
    mutex.withLock { persist(FocusMath.pause(_snapshot.value, System.currentTimeMillis())) }
  }

  suspend fun resume() {
    ready.await()
    mutex.withLock {
      if (_snapshot.value.status != FocusStatus.RUNNING)
        persist(FocusMath.start(_snapshot.value, System.currentTimeMillis()))
    }
  }

  suspend fun reset() {
    ready.await()
    mutex.withLock {
      record(_snapshot.value, false)
      val current = _snapshot.value
      persist(
        FocusSnapshot(
          phase = current.phase,
          sessionNumber = current.sessionNumber,
          completedWorkSessions = current.completedWorkSessions,
          pausedRemaining = _settings.value.duration(current.phase),
          plannedDurationMillis = _settings.value.duration(current.phase),
        )
      )
    }
  }

  /** Restore never records or restarts a live session from a backup. */
  suspend fun resetAfterRestore() {
    ready.await()
    mutex.withLock {
      _settings.value = store.settings.first()
      persist(FocusSnapshot(
        pausedRemaining = _settings.value.duration(FocusPhase.WORK),
        plannedDurationMillis = _settings.value.duration(FocusPhase.WORK),
      ), restoreAudio = false)
    }
  }

  suspend fun skip() {
    ready.await()
    mutex.withLock {
      val current = _snapshot.value
      record(current, false)
      persist(FocusMath.advance(current, _settings.value, false))
    }
  }

  suspend fun choosePhase(phase: FocusPhase) {
    ready.await()
    mutex.withLock {
      if (phase != _snapshot.value.phase) {
        record(_snapshot.value, false)
        persist(
          FocusSnapshot(
            phase = phase,
            sessionNumber = _snapshot.value.sessionNumber,
            completedWorkSessions = _snapshot.value.completedWorkSessions,
            pausedRemaining = _settings.value.duration(phase),
            plannedDurationMillis = _settings.value.duration(phase),
          )
        )
      }
    }
  }

  suspend fun addFiveMinutes() {
    ready.await()
    mutex.withLock {
      val current = _snapshot.value
      persist(
        current.copy(
          plannedDurationMillis = current.plannedDurationMillis + 300_000,
          pausedRemaining = current.pausedRemaining + 300_000,
          targetEndTime =
            if (current.status == FocusStatus.RUNNING) current.targetEndTime + 300_000 else 0,
        )
      )
    }
  }

  suspend fun saveSettings(value: FocusSettings) {
    ready.await()
    mutex.withLock {
      val validated = value.validated()
      val current = _snapshot.value
      val previousDuration = _settings.value.duration(current.phase)
      _settings.value = validated
      store.saveSettings(validated)
      if (current.startedAt == 0L && validated.duration(current.phase) != previousDuration)
        persist(
          current.copy(
            pausedRemaining = validated.duration(current.phase),
            plannedDurationMillis = validated.duration(current.phase),
          )
        )
      else syncAudio()
    }
  }

  suspend fun complete(token: Long, restoreAudio: Boolean = true) {
    ready.await()
    mutex.withLock { completeLocked(token, restoreAudio) }
  }

  private suspend fun completeLocked(token: Long, restoreAudio: Boolean) {
    val current = _snapshot.value
    if (current.status != FocusStatus.RUNNING || current.token != token) return
    // A stale or early alarm cannot finish a newly started or extended session.
    if (FocusMath.remaining(current, System.currentTimeMillis()) > 0) {
      scheduleCurrent()
      return
    }
    record(current, true)
    var next = FocusMath.advance(current, _settings.value, true)
    val autoStart =
      if (next.phase == FocusPhase.WORK) _settings.value.autoStartFocus
      else _settings.value.autoStartBreak
    if (autoStart) next = FocusMath.start(next, System.currentTimeMillis())
    persist(next, restoreAudio)
    notifyComplete(current, restoreAudio)
  }

  fun launchAction(action: String, token: Long = 0) {
    scope.launch {
      runCatching {
          when (action) {
            ACTION_COMPLETE -> complete(token)
            ACTION_PAUSE -> pause()
            ACTION_RESUME -> resume()
            ACTION_STOP -> reset()
          }
        }
        .onFailure { _error.value = it.message ?: "Timer action could not be saved" }
    }
  }

  private suspend fun persist(value: FocusSnapshot, restoreAudio: Boolean = true) {
    store.saveSnapshot(value)
    _snapshot.value = value
    _now.value = System.currentTimeMillis()
    scheduleCurrent()
    if (restoreAudio) syncAudio() else audio.stopFocus()
    updateNotification()
  }

  private suspend fun record(value: FocusSnapshot, completed: Boolean) {
    if (value.startedAt == 0L) return
    val ended = if (completed) value.targetEndTime else System.currentTimeMillis()
    val actual = FocusMath.activeDuration(value, ended).coerceAtMost(value.plannedDurationMillis)
    if (actual == 0L) return
    repository.saveFocusSession(
      FocusSessionEntity(
        id = value.token,
        type = value.phase.name,
        plannedDurationMillis = value.plannedDurationMillis,
        actualDurationMillis = actual,
        startedAt = value.startedAt,
        completedAt = ended,
        status = if (completed) "COMPLETED" else "INTERRUPTED",
      )
    )
  }

  private fun syncAudio() {
    val selected = findFocusSound(_settings.value.soundId)
    if (_snapshot.value.status == FocusStatus.RUNNING && selected.id != "none")
      audio.playFocus(selected.audioId, _settings.value.ambientVolume)
    else if (_snapshot.value.status == FocusStatus.PAUSED) audio.pauseFocus() else audio.stopFocus()
  }

  private fun scheduleCurrent() {
    val intent = completionIntent(_snapshot.value.token)
    alarm.cancel(intent)
    if (_snapshot.value.status != FocusStatus.RUNNING) return
    val endAt = _snapshot.value.targetEndTime
    val exact = Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()
    _preciseAlerts.value = exact
    try {
      if (exact) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, intent)
      else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, intent)
    } catch (_: SecurityException) {
      _preciseAlerts.value = false
      alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, intent)
    }
  }

  private fun completionIntent(token: Long): PendingIntent =
    PendingIntent.getBroadcast(
      context,
      4801,
      Intent(context, FocusCompletionReceiver::class.java)
        .setAction(ACTION_COMPLETE)
        .putExtra("session_token", token),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private fun actionIntent(action: String): PendingIntent =
    PendingIntent.getBroadcast(
      context,
      action.hashCode(),
      Intent(context, FocusCompletionReceiver::class.java).setAction(action),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private fun appIntent(): PendingIntent =
    PendingIntent.getActivity(
      context,
      4800,
      Intent(context, MainActivity::class.java).putExtra("destination", "focus"),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private fun mayNotify() =
    Build.VERSION.SDK_INT < 33 ||
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

  private fun updateNotification() {
    val current = _snapshot.value
    if (current.status !in listOf(FocusStatus.RUNNING, FocusStatus.PAUSED)) {
      notifications.cancel(4801)
      return
    }
    if (!mayNotify()) return
    val running = current.status == FocusStatus.RUNNING
    val builder =
      NotificationCompat.Builder(context, "focus_timer")
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle("${current.phase.title} · Session ${current.sessionNumber}")
        .setContentText(
          if (running) "Your timer continues in the background"
          else "Paused · ${FocusMath.timeLabel(current.pausedRemaining)} remaining"
        )
        .setContentIntent(appIntent())
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setWhen(if (running) current.targetEndTime else System.currentTimeMillis())
        .setUsesChronometer(running)
        .setChronometerCountDown(running)
        .addAction(
          0,
          if (running) "Pause" else "Resume",
          actionIntent(if (running) ACTION_PAUSE else ACTION_RESUME),
        )
        .addAction(0, "Stop", actionIntent(ACTION_STOP))
    notifications.notify(4801, builder.build())
  }

  private fun notifyComplete(current: FocusSnapshot, playEffects: Boolean = true) {
    if (mayNotify())
      notifications.notify(
        4802,
        NotificationCompat.Builder(context, "focus_complete")
          .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
          .setContentTitle("${current.phase.title} complete")
          .setContentText(
            "${_snapshot.value.phase.title} is ${if (_snapshot.value.status == FocusStatus.RUNNING) "running" else "ready"}"
          )
          .setContentIntent(appIntent())
          .setAutoCancel(true)
          .setSilent(true)
          .build(),
      )
    if (playEffects && _settings.value.effectVolume > 0)
      audio.playEffect("session_chime", _settings.value.effectVolume)
    if (playEffects && _settings.value.vibrateOnComplete) {
      @Suppress("DEPRECATION")
      val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
      vibrator.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
    }
  }

  private fun createChannels() {
    notifications.createNotificationChannel(
      NotificationChannel("focus_timer", "Focus timer", NotificationManager.IMPORTANCE_LOW)
    )
    notifications.createNotificationChannel(
      NotificationChannel("focus_complete", "Focus completion", NotificationManager.IMPORTANCE_HIGH)
        .apply {
          setSound(null, null)
          enableVibration(false)
        }
    )
  }

  companion object {
    const val ACTION_COMPLETE = "com.focusly.app.FOCUS_COMPLETE"
    const val ACTION_PAUSE = "com.focusly.app.FOCUS_PAUSE"
    const val ACTION_RESUME = "com.focusly.app.FOCUS_RESUME"
    const val ACTION_STOP = "com.focusly.app.FOCUS_STOP"
  }
}

@AndroidEntryPoint
class FocusCompletionReceiver : BroadcastReceiver() {
  @Inject lateinit var controller: FocusController

  override fun onReceive(context: Context, intent: Intent) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
      try {
        when (intent.action) {
          FocusController.ACTION_COMPLETE ->
            controller.complete(intent.getLongExtra("session_token", 0))
          FocusController.ACTION_PAUSE -> controller.pause()
          FocusController.ACTION_RESUME -> controller.resume()
          FocusController.ACTION_STOP -> controller.reset()
        }
      } finally {
        pending.finish()
      }
    }
  }
}
