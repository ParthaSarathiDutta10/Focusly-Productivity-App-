package com.focusly.app.core.usage

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class UsageAggregationTest {
  @Test fun clipsActivityAcrossDayBoundary() {
    val result = UsageAggregation.aggregate(listOf(
      UsageEventRecord(50, "reader", UsageEventType.RESUMED),
      UsageEventRecord(150, "reader", UsageEventType.PAUSED)), 100, 200)
    assertEquals(50L, result.appMillis["reader"])
    assertEquals(50L, result.foregroundMillis)
    assertNull(result.screenOnMillis)
  }

  @Test fun overlappingWindowsDoNotInflateScreenTime() {
    val result = UsageAggregation.aggregate(listOf(
      UsageEventRecord(0, "reader", UsageEventType.RESUMED, "ActivityA"),
      UsageEventRecord(30, "reader", UsageEventType.RESUMED, "ActivityB"),
      UsageEventRecord(40, "notes", UsageEventType.RESUMED),
      UsageEventRecord(60, "reader", UsageEventType.PAUSED, "ActivityA"),
      UsageEventRecord(100, "reader", UsageEventType.PAUSED, "ActivityB"),
      UsageEventRecord(120, "notes", UsageEventType.PAUSED)), 0, 120)
    assertEquals(100L, result.appMillis["reader"])
    assertEquals(80L, result.appMillis["notes"])
    assertEquals(120L, result.foregroundMillis)
  }

  @Test fun screenOffClosesOpenActivityAndScreenInterval() {
    val result = UsageAggregation.aggregate(listOf(
      UsageEventRecord(0, "", UsageEventType.SCREEN_ON),
      UsageEventRecord(10, "reader", UsageEventType.RESUMED),
      UsageEventRecord(70, "", UsageEventType.SCREEN_OFF)), 0, 100)
    assertEquals(60L, result.foregroundMillis)
    assertEquals(70L, result.screenOnMillis)
  }

  @Test fun repeatedResumeAndPackageOnlyPauseDoNotLeavePhantomUsage() {
    val result = UsageAggregation.aggregate(listOf(
      UsageEventRecord(10, "reader", UsageEventType.RESUMED, "ReaderActivity"),
      UsageEventRecord(20, "reader", UsageEventType.RESUMED, "ReaderActivity"),
      UsageEventRecord(60, "reader", UsageEventType.PAUSED)), 0, 100)
    assertEquals(50L, result.foregroundMillis)
    assertEquals(50L, result.appMillis["reader"])
  }

  @Test fun reportAggregatesAllDaysAndAppsForWeekOrMonth() {
    val start = LocalDate.of(2026, 10, 1)
    val days = (0..6).map { day -> UsageDay(start.plusDays(day.toLong()), 100L + day,
      null, listOf(AppUsage("reader", "Reader", 80), AppUsage("notes", "Notes", 20L + day))) }
    val report = UsageReport(true, true, days)
    assertEquals(721L, report.totalMillis)
    assertEquals(103L, report.dailyAverageMillis)
    assertEquals("reader", report.topApps.first().packageName)
    assertEquals(560L, report.topApps.first().foregroundMillis)
    assertFalse(UsageReport(false, false).available)
  }
}
