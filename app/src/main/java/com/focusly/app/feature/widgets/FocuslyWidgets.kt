package com.focusly.app.feature.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.net.Uri
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.work.*
import com.focusly.app.MainActivity
import com.focusly.app.R
import com.focusly.app.core.alarms.AlarmScheduler
import com.focusly.app.core.audio.AudioPlaybackService
import com.focusly.app.core.audio.AudioEngine
import com.focusly.app.core.audio.SoundCatalog
import com.focusly.app.core.database.FocuslyDatabase
import com.focusly.app.core.datastore.SettingsStore
import com.focusly.app.feature.focus.*
import com.focusly.app.feature.habits.HabitCalculations
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@EntryPoint @InstallIn(SingletonComponent::class)
interface WidgetDependencies {
  fun database(): FocuslyDatabase
  fun settings(): SettingsStore
  fun focus(): FocusController
  fun alarms(): AlarmScheduler
  fun audio(): AudioEngine
}

enum class WidgetKind(val title: String, val route: String) {
  TASKS("Today's Tasks", "tasks"), HABITS("Habit Tracker", "habits"), FOCUS("Pomodoro", "focus"),
  QUICK_ADD("Quick Add", "home"), SLEEP("Sleep Mix", "sounds")
}

abstract class FocuslyWidgetProvider(private val kind: WidgetKind) : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
    WidgetUpdates.start(context)
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try { ids.forEach { WidgetUpdates.render(context, manager, it, kind) } } finally { pending.finish() }
    }
  }
  override fun onEnabled(context: Context) { WidgetUpdates.start(context) }
  override fun onDisabled(context: Context) { WidgetUpdates.stopIfUnused(context) }
}
class TasksWidget : FocuslyWidgetProvider(WidgetKind.TASKS)
class HabitsWidget : FocuslyWidgetProvider(WidgetKind.HABITS)
class PomodoroWidget : FocuslyWidgetProvider(WidgetKind.FOCUS)
class QuickAddWidget : FocuslyWidgetProvider(WidgetKind.QUICK_ADD)
class SleepMixWidget : FocuslyWidgetProvider(WidgetKind.SLEEP)

object WidgetUpdates {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var observerJob: Job? = null
  val providers = listOf(TasksWidget::class.java, HabitsWidget::class.java, PomodoroWidget::class.java, QuickAddWidget::class.java, SleepMixWidget::class.java)
  private val rowIds = listOf(R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3, R.id.widget_row_4)
  fun start(context: Context) {
    if (!installed(context)) return
    WorkManager.getInstance(context).enqueueUniquePeriodicWork("widget-refresh", ExistingPeriodicWorkPolicy.KEEP,
      PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES).build())
    synchronized(this) {
      if (observerJob?.isActive == true) return
      val app = context.applicationContext
      observerJob = scope.launch {
        val deps = EntryPointAccessors.fromApplication(app, WidgetDependencies::class.java)
        while (installed(app)) {
          val today = LocalDate.now(); val zone = ZoneId.systemDefault()
          val nextDay = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
          withTimeoutOrNull((nextDay-System.currentTimeMillis()).coerceAtLeast(1)) {
            combine(deps.database().dao().taskPulse(today.atStartOfDay(zone).toInstant().toEpochMilli(), nextDay),
              deps.database().dao().habits(), deps.database().dao().entriesBetween(today.toString(),today.toString()),
              deps.settings().values, deps.focus().snapshot) { _, _, _, _, _ -> Unit }
              .debounce(250).collect { updateAll(app) }
          }
        }
      }
    }
  }
  private fun installed(context: Context): Boolean = AppWidgetManager.getInstance(context).let { manager ->
    providers.any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
  }
  fun stopIfUnused(context: Context) {
    if (!installed(context)) { synchronized(this) { observerJob?.cancel(); observerJob=null }; WorkManager.getInstance(context).cancelUniqueWork("widget-refresh") }
  }
  suspend fun updateAll(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    providers.forEachIndexed { index, provider -> manager.getAppWidgetIds(ComponentName(context, provider)).forEach {
      render(context, manager, it, WidgetKind.entries[index])
    } }
  }

  suspend fun render(context: Context, manager: AppWidgetManager, id: Int, kind: WidgetKind) {
    manager.updateAppWidget(id, buildViews(context, kind, id))
  }
  suspend fun buildViews(context: Context, kind: WidgetKind, id: Int): RemoteViews {
    val deps = EntryPointAccessors.fromApplication(context.applicationContext, WidgetDependencies::class.java)
    val prefs = deps.settings().snapshot()
    val locked = prefs[booleanPreferencesKey("security_app")] ?: false
    val views = RemoteViews(context.packageName, R.layout.focusly_widget)
    views.setTextViewText(R.id.widget_title, kind.title)
    views.setTextViewText(R.id.widget_subtitle, "Focusly · ${LocalDate.now()}")
    views.setOnClickPendingIntent(R.id.widget_root, open(context, kind.route, id))
    views.setViewVisibility(R.id.widget_clock, android.view.View.GONE)
    rowIds.forEach { views.setViewVisibility(it, android.view.View.GONE) }
    fun row(index: Int, text: String, action: PendingIntent) {
      views.setViewVisibility(rowIds[index], android.view.View.VISIBLE)
      views.setTextViewText(rowIds[index], text)
      views.setOnClickPendingIntent(rowIds[index], action)
    }
    if (locked && kind != WidgetKind.QUICK_ADD) {
      row(0, "🔒 Unlock Focusly", open(context, kind.route, id + 100))
    } else when (kind) {
      WidgetKind.TASKS -> {
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val tasks = deps.database().dao().scheduledTasksBetween(today.atStartOfDay(zone).toInstant().toEpochMilli(),
          today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), 30).first().filterNot { it.completed }.take(3)
        tasks.forEachIndexed { i, task -> row(i, "☐  ${task.title}", broadcast(context, "complete_task", task.id, id + i)) }
        if (tasks.isEmpty()) row(0, "No scheduled tasks today", open(context, "tasks", id))
        row(3, "+ Add task", open(context, "task_add", id + 4))
      }
      WidgetKind.HABITS -> {
        val date = LocalDate.now()
        val today = date.toString()
        val entries = deps.database().dao().entriesBetween(today,today).first().associateBy { it.habitId }
        deps.database().dao().habits().first().filter { !it.archived && HabitCalculations.eligible(it,date) }.take(3).forEachIndexed { i, habit ->
          val complete = HabitCalculations.successful(habit, entries[habit.id])
          row(i, "${if (complete) "✓" else "○"}  ${habit.name}", open(context, "habits", id + i))
        }
        row(3, "+ Create habit", open(context, "habit_add", id + 4))
      }
      WidgetKind.FOCUS -> {
        val timer = FocusCodec.snapshot(prefs[stringPreferencesKey("focus_snapshot")])
        views.setTextViewText(R.id.widget_subtitle, timer.phase.title)
        views.setViewVisibility(R.id.widget_clock, android.view.View.VISIBLE)
        val remaining = FocusMath.remaining(timer, System.currentTimeMillis())
        views.setChronometer(R.id.widget_clock, SystemClock.elapsedRealtime() + remaining, null, timer.status == FocusStatus.RUNNING)
        views.setChronometerCountDown(R.id.widget_clock, true)
        row(0, if (timer.status == FocusStatus.RUNNING) "Ⅱ Pause" else "▶ Start / Resume",
          if (timer.status == FocusStatus.RUNNING) broadcast(context, "pause_focus", 0, id) else open(context, "focus_start", id))
        row(1, "Open Focus", open(context, "focus", id + 1))
      }
      WidgetKind.QUICK_ADD -> listOf("+ Task" to "task_add", "+ Expense" to "expense_add", "+ Note" to "note_add", "+ Habit" to "habit_add")
        .forEachIndexed { i, (title, route) -> row(i, title, open(context, route, id + i)) }
      WidgetKind.SLEEP -> {
        val audio = deps.audio()
        audio.awaitReady()
        val selection = audio.state.value
        val label = when {
          selection.tracks.isNotEmpty() -> {
            val names = selection.tracks.keys.mapNotNull { SoundCatalog.find(it)?.name }
            names.take(2).joinToString(" · ") + if (names.size > 2) " · +${names.size-2} more" else ""
          }
          selection.focusSoundId != null -> "Focus · ${SoundCatalog.find(selection.focusSoundId)?.name ?: "Selected audio"}"
          else -> deps.database().dao().mixes().first().firstOrNull()?.name ?: "Choose a mix in Sounds"
        }
        views.setTextViewText(R.id.widget_subtitle,label)
        row(0, "▶ Play mix", media(context, AudioPlaybackService.PLAY, id))
        row(1, "Ⅱ Pause", media(context, AudioPlaybackService.PAUSE, id + 1))
        row(2, "Choose Sounds", open(context, "sounds", id + 2))
      }
    }
    return views
  }

  private fun open(context: Context, route: String, request: Int): PendingIntent = PendingIntent.getActivity(context, request,
    Intent(context, MainActivity::class.java).putExtra("route", route).setData(Uri.parse("focusly://widget/$route/$request"))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  private fun broadcast(context: Context, action: String, record: Long, request: Int): PendingIntent = PendingIntent.getBroadcast(context, request,
    Intent(context, WidgetActionReceiver::class.java).setAction(action).setData(Uri.parse("focusly://widget-action/$action/$record"))
      .putExtra("record", record), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  private fun media(context: Context, action: String, request: Int): PendingIntent = PendingIntent.getForegroundService(context, request,
    Intent(context, AudioPlaybackService::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

class WidgetActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val deps = EntryPointAccessors.fromApplication(context.applicationContext, WidgetDependencies::class.java)
        val locked = deps.settings().snapshot()[booleanPreferencesKey("security_app")] ?: false
        if (locked) return@launch
        when (intent.action) {
          "complete_task" -> deps.database().dao().getTask(intent.getLongExtra("record", 0))?.let { task ->
            deps.database().dao().saveTask(task.copy(completed = true, completedAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()))
            deps.alarms().cancelTask(task.id)
          }
          "pause_focus" -> deps.focus().pause()
        }
        WidgetUpdates.updateAll(context)
      } finally { pending.finish() }
    }
  }
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result = runCatching { WidgetUpdates.updateAll(applicationContext); Result.success() }.getOrElse { Result.retry() }
}
