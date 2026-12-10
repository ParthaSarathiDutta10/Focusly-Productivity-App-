package com.focusly.app.feature.settings

import androidx.datastore.preferences.core.*
import androidx.lifecycle.*
import com.focusly.app.core.datastore.SettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SettingsUiState(
  val name: String = "Your sanctuary",
  val premium: Boolean = false,
  val celebration: Boolean = true,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(private val settings: SettingsStore) : ViewModel() {
  val state =
    settings.values
      .map {
        SettingsUiState(
          it[stringPreferencesKey("display_name")] ?: "Your sanctuary",
          it[booleanPreferencesKey("premium_access")] ?: false,
          it[booleanPreferencesKey("habit_celebration")] ?: true,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

  fun name(value: String) {
    viewModelScope.launch {
      settings.putString("display_name", value.trim().ifBlank { "Your sanctuary" })
    }
  }

  fun premium(value: Boolean) {
    viewModelScope.launch { settings.putBoolean("premium_access", value) }
  }

  fun celebration(value: Boolean) {
    viewModelScope.launch { settings.putBoolean("habit_celebration", value) }
  }
}
