package com.focusly.app.core.alarms

import android.app.*
import android.content.*
import android.net.Uri
import android.os.Build
import com.focusly.app.core.database.*
import com.focusly.app.domain.repository.AppRepository
import com.focusly.app.feature.todo.TaskDates
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

@Singleton
class AlarmScheduler
@Inject
constructor(@ApplicationContext private val context: Context, private val repo: AppRepository) {
  private val alarms = context.getSystemService(AlarmManager::class.java)

  fun exactAllowed() = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

  private fun pending(
    type: String,
    id: Long,
    expected: Long = 0,
    trigger: Long = 0,
  ): PendingIntent =
    PendingIntent.getBroadcast(
      context,
      id.toInt(),
      Intent(context, AlarmReceiver::class.java).apply {
        action = "com.focusly.$type"
        data = Uri.parse("focusly://$type/$id")
        putExtra("id", id)
        putExtra("expected", expected)
        putExtra("trigger", trigger)
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private fun schedule(at: Long, intent: PendingIntent) {
    if (at <= System.currentTimeMillis()) return
    if (exactAllowed()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
  }

  fun cancelTask(id: Long) {
    alarms.cancel(pending("task", id))
  }

  suspend fun scheduleTask(task: TaskEntity, overrideAt: Long? = null) {
    cancelTask(task.id)
    if (task.completed || !task.alarmEnabled) return
    val scheduled = task.scheduledAt ?: return
    val at = overrideAt ?: TaskDates.alarmAt(scheduled, task.advanceMinutes)
    schedule(at, pending("task", task.id, scheduled, at))
  }

  fun cancelHabit(id: Long) {
    alarms.cancel(pending("habit", id))
  }

  suspend fun scheduleHabit(habit: HabitEntity) {
    cancelHabit(habit.id)
    if (habit.archived) return
    val at =
      com.focusly.app.feature.habits.HabitReminderDates.next(habit, repo.entries.first()) ?: return
    schedule(at, pending("habit", habit.id, at))
  }

  fun nextHabit(habit: HabitEntity, now: ZonedDateTime = ZonedDateTime.now()): Long? =
    com.focusly.app.feature.habits.HabitReminderDates.next(habit, emptyList(), now)

  suspend fun restoreAll() {
    repo.tasks
      .first()
      .filter { !it.completed && it.scheduledAt != null }
      .forEach { task ->
        if (TaskDates.alarmAt(task.scheduledAt!!, task.advanceMinutes) > System.currentTimeMillis())
          scheduleTask(task)
        else
          TaskDates.nextOccurrence(
              task.scheduledAt,
              TaskDates.parseDays(task.repeatDays),
              System.currentTimeMillis() + task.advanceMinutes * 60000L,
            )
            ?.let { next ->
              val updated = task.copy(scheduledAt = next)
              repo.saveTask(updated)
              scheduleTask(updated)
            }
      }
    repo.habits.first().forEach { scheduleHabit(it) }
  }
}
