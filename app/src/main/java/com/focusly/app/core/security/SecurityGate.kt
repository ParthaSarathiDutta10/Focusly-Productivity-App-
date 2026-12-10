package com.focusly.app.core.security

import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.designsystem.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.WeakHashMap
import javax.inject.Inject

@HiltViewModel
class SecurityViewModel @Inject constructor(val controller: SecurityController) : ViewModel()

fun Context.fragmentActivity(): FragmentActivity? = when (this) {
  is FragmentActivity -> this
  is ContextWrapper -> baseContext.fragmentActivity()
  else -> null
}

private object ScreenPrivacy {
  private val owners = WeakHashMap<FragmentActivity, Int>()
  fun acquire(activity: FragmentActivity) {
    owners[activity] = (owners[activity] ?: 0) + 1
    activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  }
  fun release(activity: FragmentActivity) {
    val remaining = (owners[activity] ?: 1) - 1
    if (remaining <= 0) {
      owners.remove(activity)
      activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else owners[activity] = remaining
  }
}

@Composable
fun SecurityGate(
  area: String,
  force: Boolean = false,
  onBack: () -> Unit,
  content: @Composable () -> Unit,
) {
  val vm: SecurityViewModel = hiltViewModel()
  val state by vm.controller.state.collectAsStateWithLifecycle()
  val activity = LocalContext.current.fragmentActivity()
  val protected = state.protected(area, force)
  DisposableEffect(activity, protected) {
    if (protected && activity != null) ScreenPrivacy.acquire(activity)
    onDispose { if (protected && activity != null) ScreenPrivacy.release(activity) }
  }
  if (!state.loaded) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Purple) }
  } else if (state.accessible(area, force)) {
    content()
  } else {
    Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 18.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onBack) { Text("Back", color = Purple) }
        Spacer(Modifier.weight(1f))
        Icon(Icons.Outlined.Lock, null, tint = Purple)
        Text("  DEVICE AUTHENTICATION", color = TextMuted, fontSize = 10.sp)
      }
      Spacer(Modifier.height(16.dp))
      Text(areaLabel(area), fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
      Text("SECURE ACCESS", color = Purple, fontSize = 12.sp)
      AppCard(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
          Box(Modifier.size(172.dp).background(Purple.copy(alpha = .08f), CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(128.dp).background(Purple.copy(alpha = .12f), CircleShape), contentAlignment = Alignment.Center) {
              Icon(Icons.Outlined.Fingerprint, null, tint = Purple, modifier = Modifier.size(70.dp))
            }
          }
        }
        Text("Unlock with your device", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Text("Use your registered biometrics or device PIN, pattern or password. Your credentials stay with Android.", color = TextMuted)
        PrimaryButton(if (state.authenticating) "Waiting for authentication…" else "Unlock ${areaLabel(area)}",
          { activity?.let { vm.controller.authenticate(it, area) } },
          enabled = activity != null && !state.authenticating)
        state.error?.let { Text(it, color = Rose, fontSize = 12.sp) }
      }
      Text("Access locks again after your selected background timeout.", color = TextMuted, fontSize = 12.sp)
      Spacer(Modifier.height(16.dp))
    }
  }
}
