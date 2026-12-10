package com.focusly.app.feature.security

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.designsystem.*
import com.focusly.app.core.security.*
import kotlinx.coroutines.launch

@Composable
fun SecuritySettingsScreen(onBack: () -> Unit) {
  val vm: SecurityViewModel = hiltViewModel()
  val controller = vm.controller
  val state by controller.state.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val activity = context.fragmentActivity()
  val scope = rememberCoroutineScope()
  var message by remember { mutableStateOf<String?>(null) }
  fun change(action: suspend () -> Unit) {
    if (activity == null) return
    controller.authenticate(activity, "security_settings") {
      scope.launch { runCatching { action() }.onFailure { message = it.message } }
    }
  }
  LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    item { TextButton(onBack) { Text("‹  Security", color = Purple) } }
    item { AppCard {
      Text("Your private sanctuary", style = MaterialTheme.typography.headlineSmall)
      Text("Biometrics and your Android device lock protect access. Credentials stay with Android; each protected area unlocks separately.", color = TextMuted)
      Text(if (controller.canAuthenticate()) "Device authentication ready" else "Set up a secure Android device lock", color = Purple)
      TextButton({ context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }) { Text("Android Security Settings") }
    } }
    item { AppCard {
      SectionLabel("Protected areas")
      listOf("app" to state.app, "finance" to state.finance, "backup" to state.backup).forEach { (area, enabled) ->
        ToggleRow(areaLabel(area), "Authenticate before changing this preference", enabled,
          { value -> change { controller.setProtection(area, value) } })
      }
      Text("Mark individual notes private in the editor. Protected screens prevent screenshots and recent-app previews.", color = TextMuted)
    } }
    item { AppCard {
      SectionLabel("Lock after leaving the app")
      listOf("Immediately" to 0L, "30 seconds" to 30_000L, "1 minute" to 60_000L, "5 minutes" to 300_000L).forEach { (label, value) ->
        Row(Modifier.fillMaxWidth()) {
          RadioButton(!state.onClose && state.timeoutMillis == value, { change { controller.setTimeout(value) } })
          TextButton({ change { controller.setTimeout(value) } }) { Text(label) }
        }
      }
      Row { RadioButton(state.onClose, { change { controller.setTimeout(0, true) } }); TextButton({ change { controller.setTimeout(0, true) } }) { Text("On app close") } }
      PrimaryButton("Lock Protected Areas Now", controller::lock)
    } }
    item { AppCard {
      Text("Data stays on this device", style = MaterialTheme.typography.titleMedium)
      Text("This access lock uses the Android app sandbox and device storage protection. Exported CSV, PDF and backup files contain readable personal data.", color = TextMuted)
      (message ?: state.error)?.let { Text(it, color = Rose) }
    } }
    item { Spacer(Modifier.height(24.dp)) }
  }
}
