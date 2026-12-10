package com.focusly.app.core.security

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.fragment.app.FragmentActivity
import com.focusly.app.core.datastore.SettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SecurityState(
  val loaded: Boolean = false,
  val app: Boolean = false,
  val finance: Boolean = false,
  val journal: Boolean = false,
  val backup: Boolean = false,
  val timeoutMillis: Long = 30_000,
  val onClose: Boolean = false,
  val unlockedAreas: Set<String> = emptySet(),
  val authenticating: Boolean = false,
  val error: String? = null,
) {
  fun protected(area: String, force: Boolean = false): Boolean = force || when (area) {
    "app" -> app
    "finance" -> finance
    "journal" -> journal
    "backup" -> backup
    else -> false
  }

  fun accessible(area: String, force: Boolean = false): Boolean =
    loaded && (!protected(area, force) || area in unlockedAreas)
}

/** Authentication grants live only in memory and can never be imported from a backup. */
@Singleton
class SecurityController @Inject constructor(
  @ApplicationContext private val context: Context,
  private val settings: SettingsStore,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val mutableState = MutableStateFlow(SecurityState())
  val state = mutableState.asStateFlow()
  private var backgroundAt: Long? = null

  init {
    scope.launch {
      settings.values.collect { preferences ->
        mutableState.update { current -> current.copy(
          loaded = true,
          app = preferences[booleanPreferencesKey("security_app")] ?: false,
          finance = preferences[booleanPreferencesKey("security_finance")] ?: false,
          journal = preferences[booleanPreferencesKey("security_journal")] ?: false,
          backup = preferences[booleanPreferencesKey("security_backup")] ?: false,
          timeoutMillis = (preferences[longPreferencesKey("security_timeout")] ?: 30_000L)
            .coerceIn(0, 300_000),
          onClose = preferences[booleanPreferencesKey("security_on_close")] ?: false,
        ) }
      }
    }
  }

  fun authenticators(): Int = if (Build.VERSION.SDK_INT >= 30)
    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
  else BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

  fun canAuthenticate(): Boolean =
    BiometricManager.from(context).canAuthenticate(authenticators()) == BiometricManager.BIOMETRIC_SUCCESS

  fun authenticate(activity: FragmentActivity, area: String, onSuccess: () -> Unit = {}) {
    if (state.value.authenticating) return
    if (!canAuthenticate()) {
      mutableState.update { it.copy(error = "Set up a device screen lock or biometrics in Android Settings first.") }
      return
    }
    mutableState.update { it.copy(authenticating = true, error = null) }
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
          backgroundAt = null
          mutableState.update { it.copy(unlockedAreas = it.unlockedAreas + area,
            authenticating = false, error = null) }
          onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
          mutableState.update { it.copy(authenticating = false, error = errString.toString()) }
        }

        override fun onAuthenticationFailed() {
          mutableState.update { it.copy(error = "Authentication did not match. Try again.") }
        }
      })
    runCatching {
      prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock ${areaLabel(area)}")
        .setSubtitle("Use your device biometrics, PIN, pattern or password")
        .setAllowedAuthenticators(authenticators())
        .build())
    }.onFailure { failure ->
      mutableState.update { it.copy(authenticating = false,
        error = failure.message ?: "Authentication could not start. Try again.") }
    }
  }

  fun background() {
    if (backgroundAt == null) backgroundAt = SystemClock.elapsedRealtime()
    if (state.value.timeoutMillis == 0L || state.value.onClose) lock()
  }

  fun foreground() {
    val leftAt = backgroundAt
    if (leftAt != null && SystemClock.elapsedRealtime() - leftAt >= state.value.timeoutMillis) lock()
    backgroundAt = null
  }

  fun lock() {
    mutableState.update { it.copy(unlockedAreas = emptySet(), error = null) }
  }

  fun lockArea(area: String) {
    mutableState.update { it.copy(unlockedAreas = it.unlockedAreas - area) }
  }

  suspend fun setProtection(area: String, enabled: Boolean) {
    require(area in setOf("app", "finance", "journal", "backup"))
    if (enabled) require(canAuthenticate()) { "Set up a secure device lock first." }
    settings.putBoolean("security_$area", enabled)
    lockArea(area)
  }

  suspend fun setTimeout(millis: Long, onClose: Boolean = false) {
    require(millis in setOf(0L, 30_000L, 60_000L, 300_000L))
    settings.editValues {
      it[longPreferencesKey("security_timeout")] = millis
      it[booleanPreferencesKey("security_on_close")] = onClose
    }
  }
}

fun areaLabel(area: String): String = when {
  area == "app" -> "Focusly"
  area == "finance" -> "Finance"
  area == "journal" -> "Journal"
  area == "backup" -> "Backup & Restore"
  area.startsWith("note_") -> "Private Note"
  else -> "Private Content"
}
