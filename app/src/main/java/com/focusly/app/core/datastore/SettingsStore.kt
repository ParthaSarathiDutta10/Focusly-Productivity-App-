package com.focusly.app.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.core.DataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

private val Context.focuslyDataStore by preferencesDataStore(name = "focusly_settings")

@Singleton
class SettingsStore private constructor(private val store: DataStore<Preferences>) {
  @Inject constructor(@ApplicationContext context: Context) : this(context.focuslyDataStore)
  companion object {
    /** Instrumentation fixtures supply their own DataStore and never touch an installed user's preferences. */
    internal fun isolated(store: DataStore<Preferences>): SettingsStore = SettingsStore(store)
  }
  val values = store.data

  /** Related settings commit together, avoiding intermediate states and repeated disk writes. */
  suspend fun editValues(block: (MutablePreferences) -> Unit) {
    store.edit { block(it) }
  }

  suspend fun atomicEdit(block: (MutablePreferences) -> Unit) = editValues(block)

  suspend fun snapshot(): Preferences = store.data.first()

  /** Used only after validating a versioned backup; permissions and secrets are never settings. */
  suspend fun restoreValues(values: Map<String, Any>, replace: Boolean = false) {
    store.edit { preferences ->
      if (replace) preferences.clear()
      values.forEach { (key, value) ->
        require(key.isNotBlank() && key.length <= 120)
        when (value) {
          is String -> preferences[stringPreferencesKey(key)] = value
          is Boolean -> preferences[booleanPreferencesKey(key)] = value
          is Int -> preferences[intPreferencesKey(key)] = value
          is Long -> preferences[longPreferencesKey(key)] = value
          is Float -> preferences[floatPreferencesKey(key)] = value
          is Double -> preferences[doublePreferencesKey(key)] = value
          else -> error("Unsupported settings type")
        }
      }
    }
  }

  suspend fun putString(key: String, value: String) {
    store.edit { it[stringPreferencesKey(key)] = value }
  }

  suspend fun putInt(key: String, value: Int) {
    store.edit { it[intPreferencesKey(key)] = value }
  }

  suspend fun putLong(key: String, value: Long) {
    store.edit { it[longPreferencesKey(key)] = value }
  }

  suspend fun putFloat(key: String, value: Float) {
    store.edit { it[floatPreferencesKey(key)] = value }
  }

  suspend fun putBoolean(key: String, value: Boolean) {
    store.edit { it[booleanPreferencesKey(key)] = value }
  }
}
