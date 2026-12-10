package com.focusly.app.feature.todo

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class TaskDatesTest {
  private val zone = ZoneId.of("Asia/Dhaka")

  private fun at(date: String) = ZonedDateTime.parse(date).toInstant().toEpochMilli()

  @Test
  fun advanceAlarmSubtractsMinutes() {
    assertEquals(700000L, TaskDates.alarmAt(1000000, 5))
    assertEquals(1000000L, TaskDates.alarmAt(1000000, -5))
  }

  @Test
  fun nextRepeatRetainsLocalClock() {
    val old = at("2026-10-06T15:00:00+06:00")
    val next = TaskDates.nextOccurrence(old, setOf(1, 3), old, zone)
    assertEquals(at("2026-10-07T15:00:00+06:00"), next)
  }

  @Test
  fun passedTodayRollsToNextWeek() {
    val old = at("2026-10-06T15:00:00+06:00")
    assertEquals(
      at("2026-10-13T15:00:00+06:00"),
      TaskDates.nextOccurrence(old, setOf(2), old, zone),
    )
  }

  @Test
  fun noRepeatsRemainOneTime() {
    assertNull(TaskDates.nextOccurrence(1000, emptySet(), 500, zone))
  }

  @Test
  fun dateGroupingRespectsLocalDate() {
    val today = LocalDate.of(2026, 10, 6)
    assertEquals("Today", TaskDates.group(at("2026-10-06T00:00:00+06:00"), false, today, zone))
    assertEquals("No Time", TaskDates.group(null, false, today, zone))
    assertEquals("Completed", TaskDates.group(null, true, today, zone))
    assertEquals("Overdue", TaskDates.group(at("2026-10-05T15:00:00+06:00"), false, today, zone))
  }

  @Test
  fun daylightSavingKeepsWallClock() {
    val ny = ZoneId.of("America/New_York")
    val old = ZonedDateTime.of(2026, 3, 6, 9, 0, 0, 0, ny).toInstant().toEpochMilli()
    val next = TaskDates.nextOccurrence(old, setOf(1), old, ny)!!
    val local = Instant.ofEpochMilli(next).atZone(ny)
    assertEquals(9, local.hour)
    assertEquals(ZoneOffset.ofHours(-4), local.offset)
  }
}
