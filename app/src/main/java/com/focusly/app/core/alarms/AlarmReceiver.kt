package com.focusly.app.core.alarms

import android.app.*
import android.content.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.focusly.app.MainActivity
import com.focusly.app.R
import com.focusly.app.core.database.HabitEntryEntity
import com.focusly.app.core.notifications.Notifications
import com.focusly.app.domain.repository.AppRepository
import com.focusly.app.feature.todo.TaskDates
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {
  @Inject lateinit var repo: AppRepository
  @Inject lateinit var scheduler: AlarmScheduler

  override fun onReceive(context: Context, intent: Intent) {
    val result = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val id = intent.getLongExtra("id", 0)
        val action = intent.action ?: ""
        when (action) {
          "com.focusly.task" -> {
            val task = repo.getTask(id) ?: return@launch
            val expected = intent.getLongExtra("expected", 0)
            val trigger = intent.getLongExtra("trigger", 0)
            val firedAt = System.currentTimeMillis().coerceAtLeast(trigger)
            if (trigger <= 0 || !repo.claimTaskAlarm(id, expected, trigger, firedAt)) return@launch
            TaskDates.nextOccurrence(
                task.scheduledAt!!,
                TaskDates.parseDays(task.repeatDays),
                System.currentTimeMillis() + task.advanceMinutes * 60000L,
              )
              ?.let { next ->
                val updated = task.copy(scheduledAt = next, lastFiredAt = firedAt)
                repo.saveTask(updated)
                scheduler.scheduleTask(updated)
              }
            val ring =
              Intent(context, AlarmRingingService::class.java)
                .putExtra("id", id)
                .putExtra("title", task.title)
                .putExtra("notes", task.notes)
                .putExtra("tone", task.toneUri)
                .putExtra("fullscreen", task.fullscreen)
                .putExtra("snooze", task.snoozeMinutes)
                .putExtra("ring_time", task.scheduledAt)
                .putExtra("trigger", trigger)
            withContext(Dispatchers.Main) {
              try {
                ContextCompat.startForegroundService(context, ring)
              } catch (_: Exception) {
                AlarmRingingService.postFallback(context, task)
              }
            }
          }
          "com.focusly.dismiss",
          "com.focusly.snooze",
          "com.focusly.complete" -> {
            context.stopService(Intent(context, AlarmRingingService::class.java))
            context
              .getSystemService(NotificationManager::class.java)
              .cancel(AlarmRingingService.NOTIFICATION_ID)
            val task = repo.getTask(id) ?: return@launch
            if (action == "com.focusly.complete") {
              repo.saveTask(task.copy(completed = true, completedAt = System.currentTimeMillis()))
              scheduler.cancelTask(id)
            }
            if (action == "com.focusly.snooze" && task.snoozeMinutes > 0)
              scheduler.scheduleTask(task, System.currentTimeMillis() + task.snoozeMinutes * 60000L)
          }
          "com.focusly.habit" -> {
            val habit = repo.getHabit(id) ?: return@launch
            if (habit.archived || habit.reminderMinutes == null) return@launch
            val due =
              com.focusly.app.feature.habits.HabitReminderDates.next(
                habit,
                repo.entries.first(),
                java.time.Instant.ofEpochMilli(
                    intent.getLongExtra("expected", System.currentTimeMillis()) - 1
                  )
                  .atZone(java.time.ZoneId.systemDefault()),
              )
            if (due != intent.getLongExtra("expected", 0)) {
              scheduler.scheduleHabit(habit)
              return@launch
            }
            val open =
              PendingIntent.getActivity(
                context,
                id.toInt(),
                Intent(context, MainActivity::class.java).putExtra("route", "habits"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
              )
            val done = actionIntent(context, "com.focusly.habit_done", id)
            val skip = actionIntent(context, "com.focusly.habit_skip", id)
            val notification =
              NotificationCompat.Builder(context, Notifications.HABIT)
                .setSmallIcon(R.drawable.ic_focusly)
                .setContentTitle(habit.name)
                .setContentText(habit.question)
                .setAutoCancel(true)
                .setContentIntent(open)
                .addAction(0, "Open", open)
                .apply {
                  if (habit.type == "YES_NO") {
                    addAction(0, "Done", done)
                    addAction(0, "Skip", skip)
                  }
                }
                .build()
            context
              .getSystemService(NotificationManager::class.java)
              .notify((100000 + id).toInt(), notification)
            scheduler.scheduleHabit(habit)
          }
          "com.focusly.habit_done",
          "com.focusly.habit_skip" -> {
            val habit = repo.getHabit(id) ?: return@launch
            if (habit.type == "YES_NO")
              repo.saveEntry(
                HabitEntryEntity(
                  habitId = id,
                  localDate = LocalDate.now().toString(),
                  booleanValue = action.endsWith("done"),
                )
              )
            context.getSystemService(NotificationManager::class.java).cancel((100000 + id).toInt())
          }
        }
      } finally {
        result.finish()
      }
    }
  }

  companion object {
    fun actionIntent(context: Context, action: String, id: Long) =
      PendingIntent.getBroadcast(
        context,
        (id * 31 + action.hashCode()).toInt(),
        Intent(context, AlarmReceiver::class.java).setAction(action).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
  }
}
