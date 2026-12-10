package com.focusly.app.feature.habits

import com.focusly.app.core.database.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class HabitReminderDatesTest {
  private val now = ZonedDateTime.parse("2026-10-06T08:00:00+06:00[Asia/Dhaka]")

  @Test
  fun completedTodaySkipsToTomorrow() {
    val h = HabitEntity(id = 1, name = "Ritual", startDate = "2026-10-01", reminderMinutes = 9 * 60)
    val log = HabitEntryEntity(habitId = 1, localDate = "2026-10-06", booleanValue = true)
    assertEquals(
      now.plusDays(1).withHour(9).toInstant().toEpochMilli(),
      HabitReminderDates.next(h, listOf(log), now),
    )
  }

  @Test
  fun weeklyQuotaStopsRemainingWeekReminders() {
    val h =
      HabitEntity(
        id = 1,
        name = "Ritual",
        startDate = "2026-10-01",
        frequencyType = "WEEKLY_COUNT",
        frequencyCount = 1,
        reminderMinutes = 9 * 60,
      )
    val log = HabitEntryEntity(habitId = 1, localDate = "2026-10-05", booleanValue = true)
    assertEquals(
      ZonedDateTime.parse("2026-10-12T09:00:00+06:00[Asia/Dhaka]").toInstant().toEpochMilli(),
      HabitReminderDates.next(h, listOf(log), now),
    )
  }

  @Test
  fun intervalAndReminderWeekdaysIntersect() {
    val h =
      HabitEntity(
        id = 1,
        name = "Ritual",
        startDate = "2026-10-01",
        frequencyType = "EVERY_N_DAYS",
        frequencyInterval = 2,
        reminderMinutes = 9 * 60,
        reminderDays = "7",
      )
    assertEquals(
      ZonedDateTime.parse("2026-10-11T09:00:00+06:00[Asia/Dhaka]").toInstant().toEpochMilli(),
      HabitReminderDates.next(h, emptyList(), now),
    )
  }
}
