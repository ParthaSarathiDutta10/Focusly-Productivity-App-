package com.focusly.app.feature.todo

import java.time.*

object TaskDates {
  fun alarmAt(scheduledAt: Long, advanceMinutes: Int): Long =
    scheduledAt - advanceMinutes.coerceAtLeast(0) * 60000L

  fun parseDays(days: String): Set<Int> =
    days.split(',').mapNotNull { it.toIntOrNull() }.filter { it in 1..7 }.toSet()

  fun nextOccurrence(
    scheduledAt: Long,
    days: Set<Int>,
    after: Long,
    zone: ZoneId = ZoneId.systemDefault(),
  ): Long? {
    if (days.isEmpty()) return null
    val original = Instant.ofEpochMilli(scheduledAt).atZone(zone)
    val from = Instant.ofEpochMilli(after).atZone(zone).toLocalDate()
    for (offset in 0..8) {
      val date = from.plusDays(offset.toLong())
      if (date.dayOfWeek.value in days) {
        val next = date.atTime(original.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
        if (next > after) return next
      }
    }
    return null
  }

  fun group(
    taskDate: Long?,
    completed: Boolean,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
  ): String {
    if (completed) return "Completed"
    if (taskDate == null) return "No Time"
    val date = Instant.ofEpochMilli(taskDate).atZone(zone).toLocalDate()
    return when {
      date < today -> "Overdue"
      date == today -> "Today"
      date == today.plusDays(1) -> "Tomorrow"
      else -> "Upcoming"
    }
  }
}
