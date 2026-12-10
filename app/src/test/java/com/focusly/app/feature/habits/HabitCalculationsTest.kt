package com.focusly.app.feature.habits

import com.focusly.app.core.database.HabitEntity
import com.focusly.app.core.database.HabitEntryEntity
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class HabitCalculationsTest {
  private val monday = LocalDate.of(2026, 10, 5)

  private fun habit(
    type: String = "YES_NO",
    frequency: String = "DAILY",
    start: LocalDate = monday,
  ) =
    HabitEntity(
      id = 7,
      name = "Test",
      type = type,
      startDate = start.toString(),
      targetValue = 12.0,
      frequencyType = frequency,
    )

  private fun yes(day: LocalDate, value: Boolean = true, id: Long = 7) =
    HabitEntryEntity(habitId = id, localDate = day.toString(), booleanValue = value)

  private fun number(day: LocalDate, value: Double, id: Long = 7) =
    HabitEntryEntity(habitId = id, localDate = day.toString(), numericValue = value)

  @Test
  fun targetRulesRespectBoundaries() {
    val h = habit("MEASURABLE")
    assertTrue(HabitCalculations.successful(h, number(monday, 12.0)))
    assertTrue(HabitCalculations.successful(h, number(monday, 13.0)))
    assertFalse(HabitCalculations.successful(h, number(monday, 11.0)))
    assertTrue(HabitCalculations.successful(h.copy(targetType = "AT_MOST"), number(monday, 12.0)))
    assertTrue(HabitCalculations.successful(h.copy(targetType = "AT_MOST"), number(monday, 0.0)))
    assertFalse(HabitCalculations.successful(h.copy(targetType = "AT_MOST"), number(monday, 13.0)))
    assertTrue(HabitCalculations.successful(h.copy(targetType = "EXACTLY"), number(monday, 12.0)))
    assertFalse(HabitCalculations.successful(h.copy(targetType = "EXACTLY"), number(monday, 12.1)))
  }

  @Test
  fun missingEntryIsNeverSuccessfulEvenForAtMostZero() {
    val h = habit("MEASURABLE").copy(targetType = "AT_MOST", targetValue = 0.0)
    assertFalse(HabitCalculations.successful(h, null))
    assertFalse(HabitCalculations.successful(h, yes(monday)))
    assertTrue(HabitCalculations.successful(h, number(monday, 0.0)))
  }

  @Test
  fun invalidNumericValuesAreNotSuccesses() {
    assertFalse(HabitCalculations.successful(habit("MEASURABLE"), number(monday, Double.NaN)))
    assertFalse(
      HabitCalculations.successful(habit("MEASURABLE"), number(monday, Double.POSITIVE_INFINITY))
    )
  }

  @Test
  fun futureEntriesAreExcludedFromScoreAndTotal() {
    val h = habit()
    val entries = listOf(yes(monday), yes(monday.plusDays(1)), yes(monday.plusDays(3)))
    assertEquals(100.0, HabitCalculations.score(h, entries, monday), .001)
    assertEquals(1, HabitCalculations.overview(h, entries, monday).total)
    assertEquals(0.0, HabitCalculations.score(h, entries, monday.minusDays(1)), .001)
  }

  @Test
  fun scoreCountsMissingScheduledDaysAndExplicitFailure() {
    val entries = listOf(yes(monday), yes(monday.plusDays(1), false))
    assertEquals(100.0 / 3, HabitCalculations.score(habit(), entries, monday.plusDays(2)), .001)
  }

  @Test
  fun recordsForOtherHabitsCannotAffectAnalytics() {
    val h = habit()
    val entries = listOf(yes(monday, id = 99), number(monday, 45.0, id = 99))
    assertEquals(0.0, HabitCalculations.score(h, entries, monday), .001)
    assertEquals(0.0, HabitCalculations.aggregate(h, entries, monday, monday), .001)
  }

  @Test
  fun intervalScheduleUsesOriginalAnchorAndSkipsUnscheduledDays() {
    val h = habit(frequency = "EVERY_N_DAYS").copy(frequencyInterval = 3)
    assertTrue(HabitCalculations.eligible(h, monday))
    assertFalse(HabitCalculations.eligible(h, monday.plusDays(1)))
    assertTrue(HabitCalculations.eligible(h, monday.plusDays(3)))
    assertFalse(HabitCalculations.eligible(h, monday.minusDays(3)))
    assertEquals(3.0, HabitCalculations.opportunities(h, monday, monday.plusDays(6)), .001)
  }

  @Test
  fun weekdayScheduleDoesNotBreakStreakOnWeekend() {
    val friday = monday.plusDays(4)
    val nextMonday = monday.plusDays(7)
    val h = habit(frequency = "WEEKDAYS", start = friday).copy(weekdays = "1,2,3,4,5")
    val entries = listOf(yes(friday), yes(nextMonday))
    assertEquals(2, HabitCalculations.currentStreak(h, entries, nextMonday))
    assertEquals(100.0, HabitCalculations.score(h, entries, nextMonday), .001)
  }

  @Test
  fun unresolvedTodayPreservesCurrentStreakButFailureBreaksIt() {
    val h = habit()
    val entries = listOf(yes(monday), yes(monday.plusDays(1)))
    assertEquals(2, HabitCalculations.currentStreak(h, entries, monday.plusDays(2)))
    assertEquals(
      0,
      HabitCalculations.currentStreak(
        h,
        entries + yes(monday.plusDays(2), false),
        monday.plusDays(2),
      ),
    )
    assertEquals(0, HabitCalculations.currentStreak(h, entries, monday.plusDays(3)))
  }

  @Test
  fun longestStreakRetainsEarlierRunAfterFailure() {
    val h = habit()
    val entries =
      listOf(
        yes(monday),
        yes(monday.plusDays(1)),
        yes(monday.plusDays(2), false),
        yes(monday.plusDays(3)),
      )
    val overview = HabitCalculations.overview(h, entries, monday.plusDays(3))
    assertEquals(1, overview.currentStreak)
    assertEquals(2, overview.bestStreak)
    assertEquals(2, HabitCalculations.streaks(h, entries, monday.plusDays(3)).size)
  }

  @Test
  fun flexibleWeeklyQuotaCapsScoreAndUsesElapsedOpportunity() {
    val h = habit(frequency = "WEEKLY_COUNT").copy(frequencyCount = 3)
    val entries = (0..6).map { yes(monday.plusDays(it.toLong())) }
    assertEquals(3.0, HabitCalculations.opportunities(h, monday, monday.plusDays(6)), .001)
    assertEquals(100.0, HabitCalculations.score(h, entries, monday.plusDays(6)), .001)
    assertEquals(3.0 / 7, HabitCalculations.opportunities(h, monday, monday), .001)
    assertEquals(1, HabitCalculations.currentStreak(h, entries, monday.plusDays(6)))
  }

  @Test
  fun openFlexiblePeriodPreservesPriorCompletedPeriod() {
    val h = habit(frequency = "WEEKLY_COUNT").copy(frequencyCount = 2)
    val entries = listOf(yes(monday), yes(monday.plusDays(2)))
    assertEquals(1, HabitCalculations.currentStreak(h, entries, monday.plusDays(8)))
    assertEquals(0, HabitCalculations.currentStreak(h, entries, monday.plusDays(13)))
  }

  @Test
  fun everyNTimesWindowUsesAnchorRatherThanCalendarWeek() {
    val h = habit(frequency = "COUNT_IN_N_DAYS").copy(frequencyCount = 2, frequencyInterval = 10)
    assertEquals(2.0, HabitCalculations.opportunities(h, monday, monday.plusDays(9)), .001)
    assertEquals(2.2, HabitCalculations.opportunities(h, monday, monday.plusDays(10)), .001)
  }

  @Test
  fun measurableAggregatesUseActualNumbersAndDateBounds() {
    val h = habit("MEASURABLE")
    val entries =
      listOf(
        number(monday, 3.0),
        number(monday.plusDays(1), 12.0),
        number(monday.plusDays(2), 32.5),
      )
    assertEquals(15.0, HabitCalculations.aggregate(h, entries, monday, monday.plusDays(1)), .001)
    assertEquals(47.5, HabitCalculations.aggregate(h, entries, monday, monday.plusDays(2)), .001)
    val day = HabitCalculations.history(h, entries, monday.plusDays(2), "Day")
    assertEquals(32.5, day.last().value, .001)
  }

  @Test
  fun targetPeriodsUseLeapYearAndCalendarMonthLength() {
    val today = LocalDate.of(2024, 2, 15)
    val h = habit("MEASURABLE", start = today).copy(targetValue = 10.0)
    val summaries =
      HabitCalculations.targetSummaries(h, emptyList(), today).associateBy { it.label }
    assertEquals(10.0, summaries.getValue("Today").target, .001)
    assertEquals(70.0, summaries.getValue("Week").target, .001)
    assertEquals(290.0, summaries.getValue("Month").target, .001)
    assertEquals(910.0, summaries.getValue("Quarter").target, .001)
    assertEquals(3660.0, summaries.getValue("Year").target, .001)
  }

  @Test
  fun specificWeekdaysGenerateConfiguredPeriodTargets() {
    val h = habit("MEASURABLE", "WEEKDAYS").copy(targetValue = 5.0, weekdays = "1,3,5")
    assertEquals(
      15.0,
      HabitCalculations.targetSummaries(h, emptyList(), monday).first { it.label == "Week" }.target,
      .001,
    )
  }

  @Test
  fun monthlyCountProratesLeapFebruary() {
    val start = LocalDate.of(2024, 2, 1)
    val h = habit(frequency = "MONTHLY_COUNT", start = start).copy(frequencyCount = 10)
    assertEquals(10.0, HabitCalculations.opportunities(h, start, start.plusDays(28)), .001)
    assertEquals(100.0 / 29, HabitCalculations.opportunities(h, start, start.plusDays(9)), .001)
  }
}
