package com.focusly.app.feature.focus

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.focusly.app.core.designsystem.*

/** The fullscreen view observes the same controller; entering it never restarts the timer. */
@Composable
internal fun FocusFullscreen(state: FocusUiState, viewModel: FocusViewModel, exit: () -> Unit) {
  val context = LocalContext.current
  val activity = remember(context) { context.focusActivity() }
  val previousOrientation = rememberSaveable {
    activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
  }
  DisposableEffect(activity) {
    val insets = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
    val previousBehavior = insets?.systemBarsBehavior
    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    insets?.hide(WindowInsetsCompat.Type.systemBars())
    onDispose {
      if (activity?.isChangingConfigurations != true) {
        activity?.requestedOrientation = previousOrientation
        insets?.show(WindowInsetsCompat.Type.systemBars())
        if (previousBehavior != null) insets?.systemBarsBehavior = previousBehavior
      }
    }
  }
  val notificationPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) viewModel.refreshScheduling()
    }
  var confirmReset by rememberSaveable { mutableStateOf(false) }
  val running = state.snapshot.status == FocusStatus.RUNNING
  val accent = if (state.snapshot.phase == FocusPhase.WORK) Rose else Blue
  val progress =
    (state.remaining.toFloat() / state.snapshot.plannedDurationMillis.coerceAtLeast(1)).coerceIn(
      0f,
      1f,
    )
  val fontScale = LocalDensity.current.fontScale
  Box(
    Modifier.fillMaxSize()
      .background(Bg)
      .testTag("focus-fullscreen")
      .windowInsetsPadding(WindowInsets.displayCutout)
      .padding(horizontal = 24.dp, vertical = 12.dp)
  ) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(
            "${state.snapshot.phase.title} · Session ${state.snapshot.sessionNumber}",
            color = accent,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
          )
          Text(
            if (running) "In flow"
            else if (state.snapshot.status == FocusStatus.PAUSED) "Paused" else "Ready to flow",
            color = TextMuted,
            fontSize = 12.sp,
          )
        }
        IconButton(exit, Modifier.testTag("focus-fullscreen-exit")) {
          Icon(Icons.Outlined.FullscreenExit, "Exit fullscreen timer", tint = TextPrimary)
        }
      }
      BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        // Reserve room for the progress and objective after the header/controls are measured.
        val digits =
          minOf(
            maxWidth.value * .20f,
            (maxHeight.value - 30f - 18f * fontScale).coerceAtLeast(30f) / 1.25f,
            156f,
          ) / fontScale
        Column(
          Modifier.fillMaxSize(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            FocusMath.timeLabel(state.remaining),
            modifier = Modifier.testTag("focus-fullscreen-time"),
            color = Color.White,
            fontSize = digits.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
          )
          LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(.7f).height(5.dp).clip(CircleShape),
            color = accent,
            trackColor = CardRaised,
          )
          Text(
            state.objective?.title
              ?: if (state.snapshot.phase == FocusPhase.WORK) "DEEP FOCUS" else "REST & RESET",
            modifier = Modifier.padding(top = 10.dp),
            color = TextMuted,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircleIcon(
          Icons.Outlined.RestartAlt,
          "Reset timer",
          { confirmReset = true },
          tint = TextMuted,
        )
        FilledIconButton(
          onClick = {
            if (!running && Build.VERSION.SDK_INT >= 33)
              notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            viewModel.toggle()
          },
          modifier = Modifier.size(64.dp).testTag("focus-fullscreen-toggle"),
          colors =
            IconButtonDefaults.filledIconButtonColors(containerColor = accent, contentColor = Bg),
        ) {
          Icon(
            if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
            if (running) "Pause focus"
            else if (state.snapshot.status == FocusStatus.PAUSED) "Resume focus" else "Start focus",
            modifier = Modifier.size(36.dp),
          )
        }
        CircleIcon(
          Icons.Outlined.SkipNext,
          "Skip to next session",
          viewModel::skip,
          tint = TextMuted,
        )
        TextButton(viewModel::addFiveMinutes) { Text("+5 min", color = TextPrimary) }
      }
    }
  }
  if (confirmReset)
    AlertDialog(
      onDismissRequest = { confirmReset = false },
      title = { Text("Reset this session?") },
      text = { Text("Time already focused will be saved as an interrupted session.") },
      confirmButton = {
        TextButton({
          viewModel.reset()
          confirmReset = false
        }) {
          Text("Reset")
        }
      },
      dismissButton = { TextButton({ confirmReset = false }) { Text("Keep going") } },
    )
}

private tailrec fun Context.focusActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.focusActivity()
    else -> null
  }
