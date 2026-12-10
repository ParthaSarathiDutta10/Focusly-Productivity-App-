package com.focusly.app.feature.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusly.app.core.designsystem.*
import kotlin.math.roundToInt

@Composable
internal fun FocusSettingsPanel(
  state: FocusUiState,
  viewModel: FocusViewModel,
  onBack: () -> Unit,
) {
  var draft by remember(state.settings) { mutableStateOf(state.settings) }
  LazyColumn(
    Modifier.fillMaxSize().testTag("focus-settings").padding(horizontal = 18.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item { FocusPanelHeader("Timer Settings", "Customize session intervals & automation", onBack) }
    item {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DurationControl("FOCUS", draft.workMinutes, Purple, Modifier.weight(1f)) {
          draft = draft.copy(workMinutes = it.coerceIn(1, 240))
        }
        DurationControl("SHORT", draft.shortBreakMinutes, Peach, Modifier.weight(1f)) {
          draft = draft.copy(shortBreakMinutes = it.coerceIn(1, 120))
        }
        DurationControl("LONG", draft.longBreakMinutes, Blue, Modifier.weight(1f)) {
          draft = draft.copy(longBreakMinutes = it.coerceIn(1, 180))
        }
      }
    }
    item {
      SectionLabel("CADENCE & DAILY RHYTHM")
      AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Column(Modifier.weight(1f)) {
            Text("Long Break Interval", color = TextPrimary, fontSize = 16.sp)
            Text("A longer rest after sustained focus", color = TextMuted, fontSize = 12.sp)
          }
          Text("Every ${draft.longBreakEvery}\nsessions", color = Blue, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
          (1..6).forEach { count ->
            Pill(
              count.toString(),
              Purple,
              selected = draft.longBreakEvery == count,
              onClick = { draft = draft.copy(longBreakEvery = count) },
            )
          }
        }
      }
    }
    item {
      AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Daily Focus Target", color = TextPrimary, fontSize = 15.sp)
          Text("${draft.dailyGoalMinutes}m", color = Peach, fontSize = 14.sp)
        }
        Text("Choose a realistic daily rhythm", color = TextMuted, fontSize = 12.sp)
        Slider(
          draft.dailyGoalMinutes.toFloat(),
          { draft = draft.copy(dailyGoalMinutes = (it / 15).roundToInt() * 15) },
          valueRange = 15f..480f,
          steps = 30,
          colors = SliderDefaults.colors(thumbColor = Peach, activeTrackColor = Peach),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("15m", color = TextMuted, fontSize = 11.sp)
          Text("480m", color = TextMuted, fontSize = 11.sp)
        }
      }
    }
    item {
      SectionLabel("FLOW AUTOMATION")
      AppCard {
        ToggleRow(
          "Auto-start Breaks",
          "Transition into rest when focus ends",
          draft.autoStartBreak,
        ) {
          draft = draft.copy(autoStartBreak = it)
        }
        ToggleRow(
          "Auto-start Focus",
          "Begin the next work round automatically",
          draft.autoStartFocus,
        ) {
          draft = draft.copy(autoStartFocus = it)
        }
        ToggleRow(
          "Keep Screen On",
          "Keep the timer visible while this screen is open",
          draft.keepScreenOn,
        ) {
          draft = draft.copy(keepScreenOn = it)
        }
        ToggleRow(
          "Completion Vibration",
          "A gentle nudge when the interval ends",
          draft.vibrateOnComplete,
        ) {
          draft = draft.copy(vibrateOnComplete = it)
        }
      }
    }
    item {
      SectionLabel("SOUNDSCAPE & CHIMES")
      AppCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("Completion Chime", color = TextPrimary, fontSize = 15.sp)
            Text("A gentle singing bowl chime", color = Purple, fontSize = 12.sp)
          }
          CircleIcon(
            Icons.Outlined.PlayArrow,
            "Preview completion chime",
            { viewModel.previewChime(draft.effectVolume) },
          )
        }
        VolumeControl("Session Alarm Volume", draft.effectVolume, Peach) {
          draft = draft.copy(effectVolume = it)
        }
        VolumeControl("Ambient Sound Volume", draft.ambientVolume, Purple) {
          draft = draft.copy(ambientVolume = it)
        }
      }
    }
    item {
      if (state.snapshot.startedAt > 0L)
        Text(
          "Your current countdown keeps its duration. New intervals use these settings.",
          color = TextMuted,
          fontSize = 12.sp,
        )
      PrimaryButton(
        "Save Timer Settings",
        {
          viewModel.saveSettings(draft)
          onBack()
        },
        Modifier.fillMaxWidth(),
      )
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextButton(
          onClick = {
            draft =
              draft.copy(
                workMinutes = 25,
                shortBreakMinutes = 5,
                longBreakMinutes = 15,
                longBreakEvery = 4,
              )
          }
        ) {
          Text("Reset to Classical Pomodoro (25/5/15)", color = TextMuted, fontSize = 11.sp)
        }
      }
    }
    item { Spacer(Modifier.height(12.dp)) }
  }
}

@Composable
private fun DurationControl(
  title: String,
  value: Int,
  color: Color,
  modifier: Modifier,
  change: (Int) -> Unit,
) {
  AppCard(modifier = modifier) {
    Text(title, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    Text(
      value.toString(),
      color = TextPrimary,
      fontSize = 33.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.fillMaxWidth(),
      textAlign = TextAlign.Center,
    )
    Text(
      "minutes",
      color = TextMuted,
      fontSize = 11.sp,
      modifier = Modifier.fillMaxWidth(),
      textAlign = TextAlign.Center,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      CircleIcon(
        Icons.Outlined.Remove,
        "Decrease ${title.lowercase()} duration",
        { change(value - 1) },
        tint = TextMuted,
        modifier = Modifier.width(30.dp).height(30.dp),
      )
      CircleIcon(
        Icons.Outlined.Add,
        "Increase ${title.lowercase()} duration",
        { change(value + 1) },
        tint = color,
        modifier = Modifier.width(30.dp).height(30.dp),
      )
    }
  }
}

@Composable
internal fun VolumeControl(title: String, value: Float, color: Color, change: (Float) -> Unit) {
  Column {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(title, color = TextPrimary, fontSize = 12.sp)
      Text("${(value * 100).roundToInt()}%", color = color, fontSize = 12.sp)
    }
    Slider(
      value,
      change,
      colors =
        SliderDefaults.colors(
          thumbColor = color,
          activeTrackColor = color,
          inactiveTrackColor = CardRaised,
        ),
    )
  }
}
