package com.focusly.app.feature.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focusly.app.core.designsystem.*

@Composable
fun WidgetsScreen(onBack: () -> Unit) {
  val context = LocalContext.current
  val manager = AppWidgetManager.getInstance(context)
  LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    item { TextButton(onBack) { Text("‹  Home-screen Widgets", color = Purple) } }
    item { AppCard {
      Text("A little focus at a glance", style = MaterialTheme.typography.headlineSmall)
      Text("Widgets use your real tasks, habits, timer and saved mixes. Protected data stays hidden until you open and unlock Focusly.", color = TextMuted)
    } }
    WidgetKind.entries.forEachIndexed { index, kind -> item { AppCard {
      SectionLabel(kind.title)
      Text(when (kind) {
        WidgetKind.TASKS -> "Today's scheduled tasks with completion and quick add."
        WidgetKind.HABITS -> "Habit status and a direct path to logging."
        WidgetKind.FOCUS -> "A countdown from the persisted deadline, with start/pause controls."
        WidgetKind.QUICK_ADD -> "Task, expense, note and habit entry in one tap."
        WidgetKind.SLEEP -> "Play or pause your current selection or latest saved mix."
      }, color = TextMuted)
      PrimaryButton("Add ${kind.title} Widget", {
        if (manager.isRequestPinAppWidgetSupported) manager.requestPinAppWidget(ComponentName(context, WidgetUpdates.providers[index]), null, null)
      }, enabled = manager.isRequestPinAppWidgetSupported)
    } } }
    item { Text("If your launcher does not support adding widgets here, long-press its Home screen and choose Widgets → Focusly. Android controls background refresh; timer countdowns use a native Chronometer.", color = TextMuted) }
    item { Spacer(Modifier.height(24.dp)) }
  }
}
