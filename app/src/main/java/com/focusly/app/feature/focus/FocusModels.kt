package com.focusly.app.feature.focus

import com.focusly.app.core.audio.SoundCatalog
import com.focusly.app.core.audio.SoundSpec
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class FocusPhase(val title: String) {
  WORK("Pomodoro"),
  SHORT_BREAK("Short break"),
  LONG_BREAK("Long break"),
}

enum class FocusStatus {
  IDLE,
  RUNNING,
  PAUSED,
  WORK_COMPLETE,
  COMPLETED,
}

data class FocusSettings(
  val workMinutes: Int = 25,
  val shortBreakMinutes: Int = 5,
  val longBreakMinutes: Int = 15,
  val longBreakEvery: Int = 4,
  val dailyGoalMinutes: Int = 120,
  val autoStartBreak: Boolean = true,
  val autoStartFocus: Boolean = false,
  val keepScreenOn: Boolean = true,
  val soundId: String = "none",
  val ambientVolume: Float = .65f,
  val effectVolume: Float = .8f,
  val themeId: String = "ceramic",
  val objectiveTaskId: Long = 0,
  val vibrateOnComplete: Boolean = true,
) {
  fun duration(phase: FocusPhase): Long =
    when (phase) {
      FocusPhase.WORK -> workMinutes
      FocusPhase.SHORT_BREAK -> shortBreakMinutes
      FocusPhase.LONG_BREAK -> longBreakMinutes
    } * 60_000L

  fun validated() =
    copy(
      workMinutes = workMinutes.coerceIn(1, 240),
      shortBreakMinutes = shortBreakMinutes.coerceIn(1, 120),
      longBreakMinutes = longBreakMinutes.coerceIn(1, 180),
      longBreakEvery = longBreakEvery.coerceIn(1, 12),
      dailyGoalMinutes = dailyGoalMinutes.coerceIn(15, 480),
      ambientVolume = ambientVolume.coerceIn(0f, 1f),
      effectVolume = effectVolume.coerceIn(0f, 1f),
    )
}

data class FocusSnapshot(
  val phase: FocusPhase = FocusPhase.WORK,
  val status: FocusStatus = FocusStatus.IDLE,
  val sessionNumber: Int = 1,
  val completedWorkSessions: Int = 0,
  val startedAt: Long = 0,
  val targetEndTime: Long = 0,
  val pausedRemaining: Long = 25 * 60_000L,
  val plannedDurationMillis: Long = 25 * 60_000L,
  val activeStartedAt: Long = 0,
  val accumulatedActiveMillis: Long = 0,
) {
  val token: Long
    get() = startedAt
}

/** Pure timestamp arithmetic; a UI tick never decrements the stored countdown. */
object FocusMath {
  fun remaining(snapshot: FocusSnapshot, now: Long): Long =
    when (snapshot.status) {
      FocusStatus.RUNNING -> (snapshot.targetEndTime - now).coerceAtLeast(0)
      else -> snapshot.pausedRemaining.coerceAtLeast(0)
    }

  fun activeDuration(snapshot: FocusSnapshot, now: Long): Long =
    (snapshot.accumulatedActiveMillis +
        if (snapshot.status == FocusStatus.RUNNING)
          (now - snapshot.activeStartedAt).coerceAtLeast(0)
        else 0)
      .coerceAtLeast(0)

  fun start(snapshot: FocusSnapshot, now: Long): FocusSnapshot {
    if (snapshot.status == FocusStatus.RUNNING) return snapshot
    return snapshot.copy(
      status = FocusStatus.RUNNING,
      startedAt = snapshot.startedAt.takeIf { it > 0 } ?: now,
      activeStartedAt = now,
      targetEndTime = now + snapshot.pausedRemaining,
    )
  }

  fun pause(snapshot: FocusSnapshot, now: Long): FocusSnapshot {
    if (snapshot.status != FocusStatus.RUNNING) return snapshot
    return snapshot.copy(
      status = FocusStatus.PAUSED,
      pausedRemaining = remaining(snapshot, now),
      targetEndTime = 0,
      accumulatedActiveMillis = activeDuration(snapshot, now),
      activeStartedAt = 0,
    )
  }

  fun advance(
    snapshot: FocusSnapshot,
    settings: FocusSettings,
    naturalCompletion: Boolean,
  ): FocusSnapshot {
    val workCount = snapshot.completedWorkSessions + if (snapshot.phase == FocusPhase.WORK) 1 else 0
    val nextPhase =
      if (snapshot.phase == FocusPhase.WORK) {
        if (workCount % settings.longBreakEvery == 0) FocusPhase.LONG_BREAK
        else FocusPhase.SHORT_BREAK
      } else FocusPhase.WORK
    val nextNumber = snapshot.sessionNumber + if (snapshot.phase != FocusPhase.WORK) 1 else 0
    val status =
      if (!naturalCompletion) FocusStatus.IDLE
      else if (snapshot.phase == FocusPhase.WORK) FocusStatus.WORK_COMPLETE
      else FocusStatus.COMPLETED
    return FocusSnapshot(
      phase = nextPhase,
      status = status,
      sessionNumber = nextNumber,
      completedWorkSessions = workCount,
      pausedRemaining = settings.duration(nextPhase),
      plannedDurationMillis = settings.duration(nextPhase),
    )
  }

  fun timeLabel(milliseconds: Long): String {
    val seconds = ((milliseconds.coerceAtLeast(0) + 999) / 1000)
    return "%02d:%02d".format(seconds / 60, seconds % 60)
  }

  fun streak(completedDays: Set<LocalDate>, today: LocalDate): Int {
    var day = if (today in completedDays) today else today.minusDays(1)
    var count = 0
    while (day in completedDays) {
      count++
      day = day.minusDays(1)
    }
    return count
  }

  fun localDay(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
}

data class FocusSound(
  val id: String,
  val title: String,
  val description: String,
  val premium: Boolean = false,
  val audioId: String = id,
  val spec: SoundSpec? = null,
)

val FocusSounds =
  listOf(FocusSound("none", "Silence", "Focus without background audio")) +
    SoundCatalog.all.map { it.asFocusSound() }

/** Saved choices may reference an older recording that is no longer in the library. */
fun findFocusSound(id: String): FocusSound {
  val audioId = if (id == "snow_walk") "rain_light" else id
  return FocusSounds.firstOrNull { it.id == id }
    ?: SoundCatalog.find(audioId)?.asFocusSound()?.copy(id = id, audioId = audioId)
    ?: FocusSounds.first()
}

private fun SoundSpec.asFocusSound() =
  FocusSound(id = id, title = name, description = description, premium = premium, spec = this)
