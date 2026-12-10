package com.focusly.app.feature.focus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusly.app.core.audio.AudioEngine
import com.focusly.app.core.database.FocusSessionEntity
import com.focusly.app.core.database.TaskEntity
import com.focusly.app.domain.repository.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FocusUiState(
  val snapshot: FocusSnapshot = FocusSnapshot(),
  val settings: FocusSettings = FocusSettings(),
  val now: Long = System.currentTimeMillis(),
  val sessions: List<FocusSessionEntity> = emptyList(),
  val tasks: List<TaskEntity> = emptyList(),
  val premium: Boolean = false,
  val preciseAlerts: Boolean = true,
  val audioPlaying: Boolean = false,
  val audioError: String? = null,
) {
  val remaining: Long
    get() = FocusMath.remaining(snapshot, now)

  val todayMinutes: Int
    get() =
      (sessions
          .filter {
            it.type == FocusPhase.WORK.name && FocusMath.localDay(it.completedAt) == LocalDate.now()
          }
          .sumOf { it.actualDurationMillis } / 60_000)
        .toInt()

  val streak: Int
    get() =
      FocusMath.streak(
        sessions
          .filter { it.type == FocusPhase.WORK.name && it.status == "COMPLETED" }
          .map { FocusMath.localDay(it.completedAt) }
          .toSet(),
        LocalDate.now(),
      )

  val objective: TaskEntity?
    get() = tasks.firstOrNull { it.id == settings.objectiveTaskId && !it.completed }

  val selectedSound: FocusSound
    get() = findFocusSound(settings.soundId)
}

@HiltViewModel
class FocusViewModel
@Inject
constructor(
  private val controller: FocusController,
  private val store: FocusStore,
  private val repository: AppRepository,
  private val audio: AudioEngine,
  private val alarms: com.focusly.app.core.alarms.AlarmScheduler,
) : ViewModel() {
  private val base =
    combine(
      controller.snapshot,
      controller.settings,
      controller.now,
      repository.focusSessions,
      repository.tasks,
    ) { snapshot, settings, now, sessions, tasks ->
      FocusUiState(snapshot, settings, now, sessions, tasks)
    }
  val state =
    combine(base, store.premium, controller.preciseAlerts, audio.state) {
        value,
        premium,
        precise,
        sound ->
        value.copy(
          premium = premium,
          preciseAlerts = precise,
          audioPlaying = sound.focusPlaying,
          audioError = sound.error,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusUiState())
  val message = MutableStateFlow<String?>(null)

  private fun act(block: suspend () -> Unit) {
    viewModelScope.launch {
      runCatching { block() }
        .onFailure { message.value = it.message ?: "The change could not be saved" }
    }
  }

  fun toggle() = act { controller.toggle() }

  fun reset() = act { controller.reset() }

  fun skip() = act { controller.skip() }

  fun addFiveMinutes() = act { controller.addFiveMinutes() }

  fun choosePhase(phase: FocusPhase) = act { controller.choosePhase(phase) }

  fun saveSettings(settings: FocusSettings) = act { controller.saveSettings(settings) }

  fun saveSound(id: String, ambient: Float, effect: Float) = act {
    val current = controller.settings.value
    controller.saveSettings(
      current.copy(soundId = id, ambientVolume = ambient, effectVolume = effect)
    )
    audio.stopPreview()
  }

  fun preview(sound: FocusSound, volume: Float) {
    if (sound.id == "none") audio.stopPreview() else audio.preview(sound.audioId, volume)
  }

  fun stopPreview() = audio.stopPreview()

  fun previewChime(volume: Float) = audio.playEffect("session_chime", volume)

  fun saveTheme(id: String) = act {
    controller.saveSettings(controller.settings.value.copy(themeId = id))
  }

  fun chooseTask(id: Long) = act {
    controller.saveSettings(controller.settings.value.copy(objectiveTaskId = id))
  }

  fun completeObjective() = act {
    state.value.objective?.let {
      alarms.cancelTask(it.id)
      repository.saveTask(
        it.copy(
          completed = true,
          completedAt = System.currentTimeMillis(),
          updatedAt = System.currentTimeMillis(),
        )
      )
    }
  }

  fun setPremium(value: Boolean) = act { store.setPremium(value) }

  fun refreshScheduling() = act { controller.restoreScheduling() }

  fun toggleAudio() {
    if (audio.state.value.focusPlaying) audio.pauseFocus()
    else {
      val sound = state.value.selectedSound
      if (sound.id != "none") audio.playFocus(sound.audioId, state.value.settings.ambientVolume)
    }
  }

  override fun onCleared() {
    audio.stopPreview()
    super.onCleared()
  }
}
