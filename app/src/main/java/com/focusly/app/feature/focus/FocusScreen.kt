package com.focusly.app.feature.focus

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.designsystem.*
import kotlin.math.sin

@Composable
fun FocusScreen(
  viewModel: FocusViewModel = hiltViewModel(),
  fullscreen: Boolean = false,
  onFullscreenChange: (Boolean) -> Unit = {},
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val message by viewModel.message.collectAsStateWithLifecycle()
  var panel by rememberSaveable { mutableStateOf("main") }
  val view = LocalView.current
  DisposableEffect(state.settings.keepScreenOn, state.snapshot.status) {
    view.keepScreenOn = state.settings.keepScreenOn && state.snapshot.status == FocusStatus.RUNNING
    onDispose { view.keepScreenOn = false }
  }
  DisposableEffect(Unit) { onDispose { viewModel.stopPreview() } }
  BackHandler(fullscreen || panel != "main") {
    viewModel.stopPreview()
    if (fullscreen) onFullscreenChange(false) else panel = "main"
  }
  val back: () -> Unit = {
    viewModel.stopPreview()
    panel = "main"
  }
  if (fullscreen) FocusFullscreen(state, viewModel) { onFullscreenChange(false) }
  else
    when (panel) {
      "settings" -> FocusSettingsPanel(state, viewModel, back)
      "music" -> FocusMusicPanel(state, viewModel, back)
      "appearance" -> FocusAppearancePanel(state, viewModel, back)
      "history" -> FocusHistoryPanel(state, back)
      "objective" -> FocusObjectivePanel(state, viewModel, back)
      else -> FocusMain(state, viewModel, { onFullscreenChange(true) }) { panel = it }
    }
  if (message != null)
    AlertDialog(
      onDismissRequest = { viewModel.message.value = null },
      title = { Text("Unable to save change") },
      text = { Text(message.orEmpty()) },
      confirmButton = { TextButton(onClick = { viewModel.message.value = null }) { Text("OK") } },
    )
}

@Composable
private fun FocusMain(
  state: FocusUiState,
  viewModel: FocusViewModel,
  enterFullscreen: () -> Unit,
  open: (String) -> Unit,
) {
  var confirmReset by remember { mutableStateOf(false) }
  var pendingPhase by remember { mutableStateOf<FocusPhase?>(null) }
  val context = LocalContext.current
  val notificationPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) viewModel.refreshScheduling()
    }
  val running = state.snapshot.status == FocusStatus.RUNNING
  val accent = if (state.snapshot.phase == FocusPhase.WORK) Rose else Blue
  LaunchedEffect(Unit) { viewModel.refreshScheduling() }
  LazyColumn(
    Modifier.fillMaxSize().padding(horizontal = 18.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Pill(
          "●  Session ${state.snapshot.sessionNumber} · ${state.snapshot.phase.title}",
          accent,
          selected = true,
        )
        Pill("♨  ${state.streak} day streak", Peach, onClick = { open("history") })
      }
    }
    item {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FocusShortcut(Icons.Outlined.Headphones, state.selectedSound.title, Modifier.weight(1f)) {
          open("music")
        }
        FocusShortcut(
          Icons.Outlined.Coffee,
          state.settings.themeId.replaceFirstChar(Char::uppercase),
          Modifier.weight(1f),
        ) {
          open("appearance")
        }
        FocusShortcut(
          Icons.Outlined.CheckCircle,
          state.objective?.title ?: "Objective",
          Modifier.weight(1f),
        ) {
          open("objective")
        }
        FocusShortcut(Icons.Outlined.Tune, "Config", Modifier.weight(1f)) { open("settings") }
      }
    }
    item {
      Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        FocusPhase.entries.forEach { phase ->
          Box(
            Modifier.weight(1f)
              .clip(RoundedCornerShape(18.dp))
              .background(
                if (phase == state.snapshot.phase) accent.copy(alpha = .22f) else Color.Transparent
              )
              .clickable {
                if (state.snapshot.startedAt > 0 && phase != state.snapshot.phase)
                  pendingPhase = phase
                else viewModel.choosePhase(phase)
              }
              .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              phase.title,
              color = if (phase == state.snapshot.phase) accent else TextMuted,
              fontSize = 11.sp,
            )
          }
        }
      }
    }
    item {
      Box(Modifier.fillMaxWidth()) {
        FocusTimerHero(state, accent)
        CircleIcon(
          Icons.Outlined.Fullscreen,
          "Open fullscreen timer",
          enterFullscreen,
          tint = TextPrimary,
          modifier = Modifier.align(Alignment.TopEnd).size(44.dp).testTag("focus-fullscreen-open"),
        )
      }
    }
    item {
      AppCard {
        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircleIcon(
            Icons.Outlined.CheckCircle,
            "Complete current objective",
            { if (state.objective != null) viewModel.completeObjective() else open("objective") },
            tint = accent,
          )
          Column(Modifier.weight(1f).clickable { open("objective") }) {
            Text("CURRENT OBJECTIVE", color = accent, fontSize = 11.sp, letterSpacing = .8.sp)
            Text(
              state.objective?.title ?: "Choose a task for this session",
              color = TextPrimary,
              fontSize = 15.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Icon(
            Icons.Outlined.Check,
            "Choose objective",
            tint = TextMuted,
            modifier = Modifier.size(18.dp).clickable { open("objective") },
          )
        }
      }
    }
    item {
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircleIcon(
          Icons.Outlined.RestartAlt,
          "Reset timer",
          { confirmReset = true },
          tint = TextMuted,
          modifier = Modifier.size(58.dp),
        )
        Box(
          Modifier.size(86.dp)
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(listOf(accent.copy(alpha = 1f), accent.copy(alpha = .68f)))
            )
            .testTag("focus-toggle")
            .clickable {
              if (!running && Build.VERSION.SDK_INT >= 33)
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
              viewModel.toggle()
            }
            .semantics {
              contentDescription =
                if (running) "Pause focus"
                else if (state.snapshot.status == FocusStatus.PAUSED) "Resume focus"
                else "Start focus"
            },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
            null,
            tint = Bg,
            modifier = Modifier.size(42.dp),
          )
        }
        CircleIcon(
          Icons.Outlined.SkipNext,
          "Skip to next session",
          { viewModel.skip() },
          tint = TextMuted,
          modifier = Modifier.size(58.dp),
        )
      }
      Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
      ) {
        Pill("+5 min", TextMuted, onClick = { viewModel.addFiveMinutes() })
        Pill(
          if (running) "In flow"
          else if (state.snapshot.status == FocusStatus.PAUSED) "Paused" else "Ready to flow",
          accent,
        )
      }
    }
    item {
      AppCard {
        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircleIcon(Icons.Outlined.Headphones, "Focus music", { open("music") }, tint = accent)
          Column(Modifier.weight(1f).clickable { open("music") }) {
            Text(state.selectedSound.title, color = TextPrimary, fontSize = 14.sp)
            Text(
              if (state.selectedSound.id == "none") "Select your focus sound"
              else
                "${(state.settings.ambientVolume * 100).toInt()}% volume · ${if (state.audioPlaying) "playing" else "paused"}",
              color = TextMuted,
              fontSize = 12.sp,
            )
          }
          CircleIcon(
            if (state.audioPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
            "Toggle focus music",
            { if (state.selectedSound.id == "none") open("music") else viewModel.toggleAudio() },
            tint = TextPrimary,
          )
        }
        state.audioError?.let { Text(it, color = Peach, fontSize = 12.sp) }
      }
    }
    item {
      AppCard {
        SectionLabel("TODAY'S FOCUS", "History", { open("history") })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(
            "${state.todayMinutes}m",
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
          )
          Text(
            "/ ${state.settings.dailyGoalMinutes}m goal",
            color = TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.align(Alignment.CenterVertically),
          )
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(CardRaised)) {
          Box(
            Modifier.fillMaxWidth(
                (state.todayMinutes.toFloat() / state.settings.dailyGoalMinutes).coerceIn(0f, 1f)
              )
              .height(6.dp)
              .background(Brush.horizontalGradient(listOf(Purple, Peach)))
          )
        }
        if (!state.preciseAlerts && running && Build.VERSION.SDK_INT >= 31)
          Text(
            "Timer is accurate. Background alerts may be delayed. Enable precise alerts.",
            color = Peach,
            fontSize = 12.sp,
            modifier =
              Modifier.clickable {
                  context.startActivity(
                    Intent(
                      Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                      Uri.parse("package:${context.packageName}"),
                    )
                  )
                }
                .padding(top = 8.dp),
          )
      }
    }
    item { Spacer(Modifier.height(12.dp)) }
  }
  if (confirmReset)
    AlertDialog(
      onDismissRequest = { confirmReset = false },
      title = { Text("Reset this session?") },
      text = { Text("Time already focused will be saved as an interrupted session.") },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.reset()
            confirmReset = false
          }
        ) {
          Text("Reset")
        }
      },
      dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Keep going") } },
    )
  pendingPhase?.let { phase ->
    AlertDialog(
      onDismissRequest = { pendingPhase = null },
      title = { Text("Switch to ${phase.title.lowercase()}?") },
      text = { Text("The current session will be recorded as interrupted.") },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.choosePhase(phase)
            pendingPhase = null
          }
        ) {
          Text("Switch")
        }
      },
      dismissButton = { TextButton(onClick = { pendingPhase = null }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun FocusShortcut(icon: ImageVector, title: String, modifier: Modifier, click: () -> Unit) {
  Column(
    modifier
      .clip(RoundedCornerShape(16.dp))
      .background(Card)
      .clickable(onClick = click)
      .padding(vertical = 12.dp, horizontal = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(icon, null, tint = TextMuted, modifier = Modifier.size(22.dp))
    Text(title, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun FocusTimerHero(state: FocusUiState, accent: Color) {
  val progress =
    (state.remaining.toFloat() / state.snapshot.plannedDurationMillis.coerceAtLeast(1)).coerceIn(
      0f,
      1f,
    )
  val transition = rememberInfiniteTransition(label = "liquid")
  val wave by
    transition.animateFloat(
      0f,
      6.283185f,
      infiniteRepeatable(tween(3600, easing = LinearEasing)),
      label = "wave",
    )
  Box(Modifier.fillMaxWidth().height(270.dp), contentAlignment = Alignment.Center) {
    Canvas(Modifier.size(244.dp, 260.dp)) {
      if (state.settings.themeId == "ring") {
        val diameter = size.width - 12.dp.toPx()
        drawArc(
          CardRaised,
          -90f,
          360f,
          false,
          Offset(6.dp.toPx(), (size.height - diameter) / 2),
          Size(diameter, diameter),
          style = Stroke(7.dp.toPx()),
        )
        drawArc(
          Brush.sweepGradient(listOf(Purple, Blue, Peach, Purple)),
          -90f,
          progress * 360f,
          false,
          Offset(6.dp.toPx(), (size.height - diameter) / 2),
          Size(diameter, diameter),
          style = Stroke(7.dp.toPx(), cap = StrokeCap.Round),
        )
      } else {
        val rect = Rect(0f, 22.dp.toPx(), size.width, size.height)
        val cup =
          Path().apply {
            addRoundRect(
              RoundRect(
                rect,
                CornerRadius(26.dp.toPx()),
                CornerRadius(26.dp.toPx()),
                CornerRadius(55.dp.toPx()),
                CornerRadius(55.dp.toPx()),
              )
            )
          }
        drawPath(cup, Brush.verticalGradient(listOf(CardRaised, Card)))
        val liquidColor =
          when (state.settings.themeId) {
            "glass" -> Blue
            "tea" -> Peach
            else -> accent
          }
        clipPath(cup) {
          val y = size.height - (size.height - 80.dp.toPx()) * progress
          val liquid =
            Path().apply {
              moveTo(0f, y)
              for (x in 0..80) lineTo(
                size.width * x / 80,
                y + sin(x / 80f * 6.283185f + wave) * 3.dp.toPx(),
              )
              lineTo(size.width, size.height)
              lineTo(0f, size.height)
              close()
            }
          drawPath(
            liquid,
            Brush.verticalGradient(
              listOf(liquidColor, liquidColor.copy(alpha = .66f), Bg),
              startY = y,
              endY = size.height + 20,
            ),
          )
        }
        if (state.snapshot.status == FocusStatus.RUNNING)
          for (i in 0..2) {
            val x = size.width * (.42f + i * .08f)
            val steam =
              Path().apply {
                moveTo(x, 16.dp.toPx())
                cubicTo(
                  x - 5.dp.toPx(),
                  3.dp.toPx(),
                  x + 4.dp.toPx(),
                  -8.dp.toPx(),
                  x,
                  -20.dp.toPx(),
                )
              }
            drawPath(
              steam,
              liquidColor.copy(alpha = .18f),
              style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
            )
          }
      }
    }
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(top = 15.dp),
    ) {
      Text(
        FocusMath.timeLabel(state.remaining),
        color = TextPrimary,
        fontSize = 53.sp,
        fontWeight = FontWeight.Bold,
      )
      Text(
        if (state.snapshot.phase == FocusPhase.WORK) "● DEEP FOCUS" else "● REST & RESET",
        color = TextPrimary,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        modifier =
          Modifier.clip(CircleShape)
            .background(Bg.copy(alpha = .55f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
      )
      Text(
        "${(progress * 100).toInt()}% remaining",
        color = TextPrimary.copy(alpha = .65f),
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 6.dp),
      )
    }
  }
}

@Composable
internal fun FocusPanelHeader(title: String, subtitle: String, onBack: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CircleIcon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to focus", onBack, tint = TextMuted)
    Column(Modifier.weight(1f)) {
      Text(title, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
      if (subtitle.isNotEmpty()) Text(subtitle, color = TextMuted, fontSize = 12.sp)
    }
  }
}
