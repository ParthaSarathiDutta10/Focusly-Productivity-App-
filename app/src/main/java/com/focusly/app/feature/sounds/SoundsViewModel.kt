package com.focusly.app.feature.sounds

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusly.app.core.audio.AudioEngine
import com.focusly.app.core.audio.AudioState
import com.focusly.app.core.audio.SoundCatalog
import com.focusly.app.core.audio.SoundCategory
import com.focusly.app.core.audio.SoundJourney
import com.focusly.app.core.database.FavoriteSoundEntity
import com.focusly.app.core.database.SoundMixEntity
import com.focusly.app.core.database.SoundMixTrackEntity
import com.focusly.app.core.datastore.SettingsStore
import com.focusly.app.domain.repository.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SoundsSection {
  SOUNDS,
  JOURNEYS,
  MY_SOUNDS,
  FAVORITES,
  COMPOSER,
  SETTINGS,
}

data class SoundsUiState(
  val audio: AudioState = AudioState(),
  val mixes: List<SoundMixEntity> = emptyList(),
  val mixTracks: List<SoundMixTrackEntity> = emptyList(),
  val favorites: Set<String> = emptySet(),
  val premium: Boolean = false,
  val category: SoundCategory? = null,
  val section: SoundsSection = SoundsSection.SOUNDS,
  val expanded: Boolean = true,
  val query: String = "",
  val editingId: Long? = null,
  val compositionName: String = "",
  val message: String? = null,
)

private data class LibraryState(
  val mixes: List<SoundMixEntity>,
  val tracks: List<SoundMixTrackEntity>,
  val favorites: List<FavoriteSoundEntity>,
)

@HiltViewModel
class SoundsViewModel
@Inject
constructor(
  private val repository: AppRepository,
  private val settings: SettingsStore,
  val audio: AudioEngine,
) : ViewModel() {
  private val local = MutableStateFlow(SoundsUiState())
  private val library =
    combine(repository.mixes, repository.mixTracks, repository.favorites) { mixes, tracks, favorites
      ->
      LibraryState(mixes, tracks, favorites)
    }
  val state =
    combine(local, audio.state, library, settings.values) { ui, audioState, saved, preferences ->
        ui.copy(
          audio = audioState,
          mixes = saved.mixes,
          mixTracks = saved.tracks,
          favorites = saved.favorites.map { it.soundId }.toSet(),
          premium = preferences[booleanPreferencesKey("premium_access")] ?: false,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SoundsUiState())

  fun selectCategory(category: SoundCategory?) {
    local.value = local.value.copy(category = category)
  }

  fun navigate(section: SoundsSection) {
    local.value = local.value.copy(section = section)
  }

  fun query(value: String) {
    local.value = local.value.copy(query = value)
  }

  fun toggleExpanded() {
    local.value = local.value.copy(expanded = !local.value.expanded)
  }

  fun compositionName(name: String) {
    local.value = local.value.copy(compositionName = name)
  }

  fun toggleSound(id: String) {
    val sound = SoundCatalog.find(id) ?: return
    if (id in state.value.audio.tracks) audio.stopSound(id)
    else if (sound.premium && !state.value.premium)
      local.value =
        local.value.copy(
          message =
            "This sound uses local Premium access. Enable it in Settings; no account or payment is needed."
        )
    else audio.playSound(id)
  }

  fun favorite(id: String) {
    viewModelScope.launch { repository.setFavorite(id, id !in state.value.favorites) }
  }

  fun togglePlayback() {
    if (state.value.audio.sleepPlaying) audio.pauseAll() else audio.resumeAll()
  }

  fun journey(journey: SoundJourney) {
    audio.loadMix(journey.tracks)
    local.value = local.value.copy(compositionName = journey.name, editingId = null)
  }

  fun playMix(mix: SoundMixEntity) {
    audio.loadMix(tracksFor(mix.id))
    local.value = local.value.copy(compositionName = mix.name, editingId = null)
  }

  fun editMix(mix: SoundMixEntity) {
    audio.loadMix(tracksFor(mix.id), play = false)
    local.value =
      local.value.copy(
        section = SoundsSection.COMPOSER,
        editingId = mix.id,
        compositionName = mix.name,
      )
  }

  fun newComposition() {
    audio.stopAll()
    local.value =
      local.value.copy(section = SoundsSection.COMPOSER, editingId = null, compositionName = "")
  }

  fun saveMix(name: String, existingId: Long? = local.value.editingId) {
    if (name.isBlank()) {
      local.value = local.value.copy(message = "Give this mix a name.")
      return
    }
    val tracks = state.value.audio.tracks
    if (tracks.isEmpty()) {
      local.value = local.value.copy(message = "Add at least one sound to save a mix.")
      return
    }
    viewModelScope.launch {
      val previous = state.value.mixes.firstOrNull { it.id == existingId }
      repository.saveMix(
        SoundMixEntity(
          id = existingId ?: 0L,
          name = name.trim(),
          createdAt = previous?.createdAt ?: System.currentTimeMillis(),
          updatedAt = System.currentTimeMillis(),
        ),
        tracks.map {
          SoundMixTrackEntity(mixId = existingId ?: 0L, soundId = it.key, volume = it.value)
        },
      )
      local.value =
        local.value.copy(
          section = SoundsSection.MY_SOUNDS,
          editingId = null,
          compositionName = name.trim(),
          message = "Mix saved on this device.",
        )
    }
  }

  fun renameMix(mix: SoundMixEntity, name: String) {
    if (name.isBlank()) return
    viewModelScope.launch {
      repository.saveMix(
        mix.copy(name = name.trim(), updatedAt = System.currentTimeMillis()),
        state.value.mixTracks.filter { it.mixId == mix.id },
      )
    }
  }

  fun deleteMix(id: Long) {
    viewModelScope.launch { repository.deleteMix(id) }
  }

  fun premium(value: Boolean) {
    viewModelScope.launch { settings.putBoolean("premium_access", value) }
  }

  fun fade(value: Boolean) {
    audio.setSleepTimer(
      state.value.audio.timerEndAt?.let { (it - System.currentTimeMillis()).coerceAtLeast(1) },
      value,
    )
  }

  fun dismissMessage() {
    local.value = local.value.copy(message = null)
    audio.clearError()
  }

  fun tracksFor(id: Long): Map<String, Float> =
    state.value.mixTracks.filter { it.mixId == id }.associate { it.soundId to it.volume }
}
