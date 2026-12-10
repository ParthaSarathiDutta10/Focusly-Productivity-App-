package com.focusly.app.feature.settings

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import com.focusly.app.core.designsystem.*

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
  val state by vm.state.collectAsState()
  var name by remember(state.name) { mutableStateOf(state.name) }
  val context = LocalContext.current
  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
  LazyColumn(
    Modifier.fillMaxSize().padding(horizontal = 18.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        Text("Your Sanctuary", style = MaterialTheme.typography.headlineSmall)
      }
    }
    item {
      AppCard {
        Text("Make it yours", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
          name,
          { name = it },
          Modifier.fillMaxWidth(),
          label = { Text("Local display name") },
          singleLine = true,
        )
        PrimaryButton("Save name", { vm.name(name) })
        Text("A personal name saved on this device.", color = TextMuted, fontSize = 11.sp)
      }
    }
    item {
      AppCard {
        SectionLabel("Daily rhythm")
        ToggleRow(
          "Completion celebrations",
          "A little color when you log a successful habit",
          state.celebration,
          vm::celebration,
        )
        ToggleRow(
          "Unlock all sounds",
          "Local access to the full sound and theme collection",
          state.premium,
          vm::premium,
        )
      }
    }
    item {
      AppCard {
        SectionLabel("Alerts & reminders")
        Text(
          "Allow alerts when you want task alarms, habit reminders or focus completion notifications.",
          color = TextMuted,
          fontSize = 13.sp,
        )
        PrimaryButton(
          "Notification permissions",
          {
            if (
              Build.VERSION.SDK_INT >= 33 &&
                !context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
            )
              permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else
              context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                  .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
              )
          },
          color = Blue,
        )
        if (Build.VERSION.SDK_INT >= 31)
          TextButton({
            context.startActivity(
              Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}"),
              )
            )
          }) {
            Text("Precise alarm access", color = Blue)
          }
        if (Build.VERSION.SDK_INT >= 34)
          TextButton({
            context.startActivity(
              Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.parse("package:${context.packageName}"),
              )
            )
          }) {
            Text("Fullscreen task alarms", color = Blue)
          }
        TextButton({ context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }) {
          Text("Sound & alarm volume", color = Blue)
        }
      }
    }
    item {
      AppCard {
        Icon(Icons.Outlined.OfflineBolt, null, tint = Purple)
        Text("A quiet place, wherever you are", style = MaterialTheme.typography.titleLarge)
        Text(
          "Your tasks, habits, sessions and mixes stay on this device. All four modules work offline.",
          color = TextMuted,
          fontSize = 13.sp,
        )
        Text("Focusly · Version 1.0", color = Purple, fontSize = 11.sp)
      }
    }
    item { Spacer(Modifier.height(20.dp)) }
  }
}
