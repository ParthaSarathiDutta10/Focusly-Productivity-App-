package com.focusly.app.feature.habits

import com.focusly.app.core.database.HabitEntity
import com.focusly.app.core.database.HabitEntryEntity
import java.time.*
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

object HabitReminderDates {
  fun next(
    habit: HabitEntity,
    entries: List<HabitEntryEntity>,
    now: ZonedDateTime = ZonedDateTime.now(),
  ): Long? {
    val minutes = habit.reminderMinutes ?: return null
    if (habit.archived) return null
    val reminderDays = HabitCalculations.days(habit.reminderDays)
    val history = entries.filter { it.habitId == habit.id }.associateBy { it.localDate }
    for (offset in 0..370) {
      val date = now.toLocalDate().plusDays(offset.toLong())
      if (date.dayOfWeek.value !in reminderDays || !HabitCalculations.eligible(habit, date))
        continue
      if (HabitCalculations.flexible(habit)) {
        val start =
          when (habit.frequencyType) {
            "WEEKLY_COUNT" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            "MONTHLY_COUNT" -> date.withDayOfMonth(1)
            else -> {
              val anchor = HabitCalculations.start(habit)
              val length = habit.frequencyInterval.coerceAtLeast(1)
              anchor.plusDays(
                Math.floorDiv(ChronoUnit.DAYS.between(anchor, date), length.toLong()) * length
              )
            }
          }
        val end =
          when (habit.frequencyType) {
            "WEEKLY_COUNT" -> start.plusDays(6)
            "MONTHLY_COUNT" -> start.with(TemporalAdjusters.lastDayOfMonth())
            else -> start.plusDays(habit.frequencyInterval.coerceAtLeast(1).toLong() - 1)
          }
        val completed =
          history.values.count {
            val logged = LocalDate.parse(it.localDate)
            logged in start..end && HabitCalculations.successful(habit, it)
          }
        if (completed >= habit.frequencyCount.coerceAtLeast(1)) continue
      } else if (HabitCalculations.successful(habit, history[date.toString()])) continue
      val time = date.atTime(minutes / 60, minutes % 60).atZone(now.zone)
      if (time > now) return time.toInstant().toEpochMilli()
    }
    return null
  }
}
