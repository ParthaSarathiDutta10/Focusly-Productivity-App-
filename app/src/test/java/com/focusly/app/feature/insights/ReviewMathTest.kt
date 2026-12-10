package com.focusly.app.feature.insights

import com.focusly.app.core.database.CompletedTaskDay
import com.focusly.app.core.database.FocusDay
import com.focusly.app.core.database.GoalReviewSnapshot
import com.focusly.app.core.database.HabitEntity
import com.focusly.app.core.database.HabitEntryEntity
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ReviewMathTest {
  private val monday = LocalDate.of(2026, 10, 5)
  private fun habit(id: Long = 1, vararg days: Int) = HabitEntity(id = id, name = "Read", startDate = monday.toString(),
    frequencyType = if (days.isEmpty()) "DAILY" else "WEEKDAYS", weekdays = days.joinToString(","))
  private fun entry(date: LocalDate, success: Boolean, id: Long = 1) = HabitEntryEntity(habitId = id,
    localDate = date.toString(), booleanValue = success)

  @Test fun habitSuccessUsesScheduledDaysAndDistinguishesMissingFailureAndSuccess() {
    val summary = ReviewMath.habits(listOf(habit(1, 1, 3, 5)), listOf(entry(monday, true),
      entry(monday.plusDays(1), true), entry(monday.plusDays(2), false)), monday, monday.plusDays(6))
    assertEquals(1, summary.successes)
    assertEquals(3.0, summary.expected, 0.0)
    assertEquals(1.0 / 3, summary.rate, 0.0001)
    assertEquals(2.0, summary.missed, 0.0)
  }

  @Test fun flexibleQuotaCapsSuccessfulLogsAndExcludesArchivedHabits() {
    val flexible = habit().copy(frequencyType = "WEEKLY_COUNT", frequencyCount = 2)
    val archived = habit(2).copy(archived = true)
    val logs = (0..6).map { entry(monday.plusDays(it.toLong()), true) } + entry(monday, true, 2)
    val summary = ReviewMath.habits(listOf(flexible, archived), logs, monday, monday.plusDays(6))
    assertEquals(2, summary.successes)
    assertEquals(2.0, summary.expected, 0.0)
    assertEquals(1.0, summary.rate, 0.0)
  }

  @Test fun numericZeroAtMostTargetCountsAsSuccessButMissingDoesNot() {
    val measurable = habit().copy(type = "MEASURABLE", targetType = "AT_MOST", targetValue = 0.0)
    val log = HabitEntryEntity(habitId = 1, localDate = monday.toString(), numericValue = 0.0)
    val summary = ReviewMath.habits(listOf(measurable), listOf(log), monday, monday.plusDays(1))
    assertEquals(1, summary.successes)
    assertEquals(0.5, summary.rate, 0.0)
    assertEquals(1.0, summary.missed, 0.0)
  }

  @Test fun mostProductiveDayIncludesTasksAndHabitsAlongsideFocus() {
    val result = ReviewMath.mostProductive(monday, monday.plusDays(1), listOf(CompletedTaskDay(monday.toString(), 3)),
      listOf(FocusDay(monday.plusDays(1).toString(), 90 * 60000L, 3)), listOf(habit()), listOf(entry(monday, true)))
    assertEquals(monday, result?.date)
    assertEquals(75, result?.score)
  }

  @Test fun scoreIsCappedAndDocumentedTiePrefersLaterDate() {
    assertEquals(100, InsightMath.dayScore(50, 2.0, 900))
    assertEquals(0, InsightMath.dayScore(-2, -1.0, -1))
    val result = ReviewMath.mostProductive(monday, monday.plusDays(1),
      listOf(CompletedTaskDay(monday.toString(), 1), CompletedTaskDay(monday.plusDays(1).toString(), 1)), emptyList(), emptyList(), emptyList())
    assertEquals(monday.plusDays(1), result?.date)
    assertNull(ReviewMath.mostProductive(monday, monday, emptyList(), emptyList(), emptyList(), emptyList()))
  }

  @Test fun priorCalendarMonthHandlesLeapYearAndUnequalMonthLengths() {
    assertEquals(ReviewRange(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29)),
      ReviewMath.previousRange(ReviewRange(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 3, 31)), true))
    assertEquals(ReviewRange(monday.minusWeeks(1), monday.minusWeeks(1).plusDays(6)),
      ReviewMath.previousRange(ReviewRange(monday, monday.plusDays(6)), false))
  }

  @Test fun chartFillsMissingDatesAndRejectsFutureOnlyRange() {
    val points = ReviewMath.dailyChart(listOf(FocusDay(monday.toString(), 60000, 1)), monday, monday.plusDays(2))
    assertEquals(listOf(60000L, 0L, 0L), points.map { it.second })
    assertTrue(ReviewMath.dailyChart(emptyList(), monday, monday.minusDays(1)).isEmpty())
  }

  @Test fun goalDeltaUsesExactRecordedValuesAndKeepsUnitsSeparate() {
    val result = ReviewMath.goal(GoalReviewSnapshot(1, "Save", "MONEY", "1000", "100.25", "250.75"))
    assertEquals(BigDecimal("150.50"), result.delta)
    assertEquals(0.25075, result.fraction, 0.0000001)
    assertEquals(15.05, result.pointsChange, 0.0000001)
    assertEquals(-25.0, GoalPeriodProgress(2, "Read", "COUNT", BigDecimal("5"), BigDecimal("3"), BigDecimal("8")).pointsChange, 0.0)
  }

  @Test fun zeroGoalTargetCannotCreateNonFinitePercentages() {
    val result = GoalPeriodProgress(1, "Goal", "COUNT", BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ZERO)
    assertEquals(0.0, result.fraction, 0.0)
    assertEquals(0.0, result.pointsChange, 0.0)
  }
}
