package com.focusly.app.feature.focus

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.focusly.app.core.designsystem.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun FocusAppearancePanel(state: FocusUiState, vm: FocusViewModel, onBack: () -> Unit) {
  var selected by remember { mutableStateOf(state.settings.themeId) }
  LazyColumn(
    Modifier.fillMaxSize().padding(horizontal = 18.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item { FocusPanelHeader("Choose Your Atmosphere", "A quiet space that feels like you", onBack) }
    items(
      listOf(
        "ceramic" to "Ceramic · Rose",
        "ring" to "Lavender Orbit",
        "glass" to "Ocean Glass",
        "tea" to "Warm Sunrise",
      )
    ) { (id, title) ->
      val color =
        when (id) {
          "glass" -> Blue
          "tea" -> Peach
          "ring" -> Purple
          else -> Rose
        }
      AppCard(
        Modifier.fillMaxWidth().clickable { selected = id },
        if (selected == id) CardRaised else Card,
      ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Column {
            Icon(
              if (id == "ring") Icons.Outlined.Timelapse else Icons.Outlined.Coffee,
              null,
              tint = color,
              modifier = Modifier.size(45.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text("Original Focusly design", fontSize = 11.sp, color = TextMuted)
          }
          if (selected == id) Icon(Icons.Outlined.CheckCircle, "Selected theme", tint = color)
        }
      }
    }
    item {
      PrimaryButton(
        "Apply Appearance",
        {
          vm.saveTheme(selected)
          onBack()
        },
      )
    }
    item { Spacer(Modifier.height(16.dp)) }
  }
}

@Composable
internal fun FocusHistoryPanel(state: FocusUiState, onBack: () -> Unit) {
  LazyColumn(
    Modifier.fillMaxSize().padding(horizontal = 18.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item { FocusPanelHeader("Focus History", "Your time, thoughtfully spent", onBack) }
    item {
      AppCard {
        Text("${state.todayMinutes} minutes today", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
          "${state.sessions.count {it.status=="COMPLETED"}} completed intervals · ${state.streak} day streak",
          color = Purple,
          fontSize = 12.sp,
        )
      }
    }
    if (state.sessions.isEmpty())
      item {
        Text(
          "No focus sessions yet. Start a session to build your history.",
          color = TextMuted,
          modifier = Modifier.padding(vertical = 30.dp),
        )
      }
    items(state.sessions, key = { it.id }) { session ->
      AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(
            FocusPhase.entries.find { it.name == session.type }?.title ?: session.type,
            fontWeight = FontWeight.SemiBold,
          )
          Text("${session.actualDurationMillis/60000}m", color = Peach)
        }
        Text(
          Instant.ofEpochMilli(session.completedAt)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("EEE, d MMM · h:mm a")),
          fontSize = 12.sp,
          color = TextMuted,
        )
        Text(
          if (session.status == "COMPLETED") "✓ Completed" else "Interrupted",
          fontSize = 11.sp,
          color = if (session.status == "COMPLETED") Purple else TextMuted,
        )
      }
    }
    item { Spacer(Modifier.height(14.dp)) }
  }
}

@Composable
internal fun FocusObjectivePanel(state: FocusUiState, vm: FocusViewModel, onBack: () -> Unit) {
  LazyColumn(
    Modifier.fillMaxSize().padding(horizontal = 18.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item { FocusPanelHeader("Current Objective", "Bring one task into your focus session", onBack) }
    item {
      TextButton({
        vm.chooseTask(0)
        onBack()
      }) {
        Text("Focus without a task", color = TextMuted)
      }
    }
    val tasks = state.tasks.filterNot { it.completed }
    if (tasks.isEmpty())
      item {
        Text("No tasks yet. Add a task from the Tasks tab to link it here.", color = TextMuted)
      }
    items(tasks, key = { it.id }) { task ->
      AppCard(
        Modifier.fillMaxWidth().clickable {
          vm.chooseTask(task.id)
          onBack()
        }
      ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(task.title, Modifier.weight(1f), fontWeight = FontWeight.Medium)
          if (state.settings.objectiveTaskId == task.id)
            Icon(Icons.Outlined.CheckCircle, "Selected objective", tint = Purple)
        }
        if (task.notes.isNotBlank())
          Text(task.notes, maxLines = 2, fontSize = 12.sp, color = TextMuted)
      }
    }
  }
}
