package com.focusly.app.feature.focus

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.focusly.app.core.datastore.SettingsStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class FocusStore @Inject constructor(private val store: SettingsStore) {
  val settings: Flow<FocusSettings> =
    store.values.map { FocusCodec.settings(it[stringPreferencesKey("focus_settings")]) }
  val snapshot: Flow<FocusSnapshot> =
    store.values.map { FocusCodec.snapshot(it[stringPreferencesKey("focus_snapshot")]) }
  val premium: Flow<Boolean> =
    store.values.map { it[booleanPreferencesKey("premium_access")] ?: false }

  suspend fun saveSettings(value: FocusSettings) =
    store.putString("focus_settings", FocusCodec.encode(value.validated()))

  suspend fun saveSnapshot(value: FocusSnapshot) =
    store.putString("focus_snapshot", FocusCodec.encode(value))

  suspend fun setPremium(value: Boolean) = store.putBoolean("premium_access", value)
}

/** One key per object makes each timer transition an atomic DataStore write. */
object FocusCodec {
  fun encode(s: FocusSnapshot) =
    listOf(
        s.phase.name,
        s.status.name,
        s.sessionNumber,
        s.completedWorkSessions,
        s.startedAt,
        s.targetEndTime,
        s.pausedRemaining,
        s.plannedDurationMillis,
        s.activeStartedAt,
        s.accumulatedActiveMillis,
      )
      .joinToString("|")

  fun snapshot(value: String?): FocusSnapshot =
    runCatching {
        val p = requireNotNull(value).split('|')
        FocusSnapshot(
          FocusPhase.valueOf(p[0]),
          FocusStatus.valueOf(p[1]),
          p[2].toInt(),
          p[3].toInt(),
          p[4].toLong(),
          p[5].toLong(),
          p[6].toLong(),
          p[7].toLong(),
          p[8].toLong(),
          p[9].toLong(),
        )
      }
      .getOrDefault(FocusSnapshot())

  fun encode(s: FocusSettings) =
    listOf(
        s.workMinutes,
        s.shortBreakMinutes,
        s.longBreakMinutes,
        s.longBreakEvery,
        s.dailyGoalMinutes,
        s.autoStartBreak,
        s.autoStartFocus,
        s.keepScreenOn,
        s.soundId,
        s.ambientVolume,
        s.effectVolume,
        s.themeId,
        s.objectiveTaskId,
        s.vibrateOnComplete,
      )
      .joinToString("|")

  fun settings(value: String?): FocusSettings =
    runCatching {
        val p = requireNotNull(value).split('|')
        FocusSettings(
            p[0].toInt(),
            p[1].toInt(),
            p[2].toInt(),
            p[3].toInt(),
            p[4].toInt(),
            p[5].toBooleanStrict(),
            p[6].toBooleanStrict(),
            p[7].toBooleanStrict(),
            p[8],
            p[9].toFloat(),
            p[10].toFloat(),
            p[11],
            p[12].toLong(),
            p[13].toBooleanStrict(),
          )
          .validated()
      }
      .getOrDefault(FocusSettings())
}
