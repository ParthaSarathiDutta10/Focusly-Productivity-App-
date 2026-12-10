package com.focusly.app.feature.planner

import com.focusly.app.core.database.RecurringTransactionEntity
import com.focusly.app.core.database.FinanceTransactionEntity
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class PlannerMathTest {
  private val date = LocalDate.of(2026, 10, 8)
  private val now = date.atTime(9, 2, 1).atZone(ZoneId.of("Asia/Dhaka"))
  private fun block(id: String, minute: Int, duration: Int, day: LocalDate = date) =
    PlanItem(id, 1, id, day, minute, "Plan", "planner", durationMinutes = duration)

  @Test fun freeSlotRoundsUpAndAvoidsOverlappingAndBackToBackBlocks() {
    val items = listOf(block("first", 540, 30), block("second", 560, 30), block("third", 590, 15))
    assertEquals(605, PlannerMath.firstFreeSlot(date, items, now))
  }

  @Test fun freeSlotRespectsCrossMidnightBlocksAndIgnoresUntimedOrCompletedItems() {
    val items = listOf(block("overnight", 1380, 660, date.minusDays(1)),
      block("complete", 610, 120).copy(complete = true), block("untimed", 600, 120).copy(time = null))
    assertEquals(600, PlannerMath.firstFreeSlot(date, items, now))
  }

  @Test fun pastDatesAndFullyOccupiedEveningsHaveNoSlot() {
    assertNull(PlannerMath.firstFreeSlot(date.minusDays(1), emptyList(), now))
    assertNull(PlannerMath.firstFreeSlot(date, emptyList(), date.atTime(22, 15).atZone(now.zone)))
    assertEquals(480, PlannerMath.firstFreeSlot(date.plusDays(1), emptyList(), now))
  }

  @Test fun budgetWarningRequiresAccessAndFocusRequiresRemainingTasks() {
    val public = PlannerMath.suggestions(date, now, emptyList(), 3, "Read", 10000, 9000, financeVisible = true)
    assertTrue(public.any { it.id == "budget" })
    assertTrue(public.any { it.id == "focus" && it.slotMinutes == 545 })
    val protected = PlannerMath.suggestions(date, now, emptyList(), 0, null, 10000, 9000, financeVisible = false)
    assertTrue(protected.none { it.id == "budget" || it.id == "focus" })
  }

  @Test fun recentFocusAndExistingFocusPlanSuppressDuplicateSuggestion() {
    val recent = block("recent", 540, 25).copy(kind = "Focus", complete = true)
    assertTrue(PlannerMath.suggestions(date, now, listOf(recent), 3, null).none { it.id == "focus" })
    val plan = block("planned", 600, 25).copy(title = "Focus: Read")
    assertTrue(PlannerMath.suggestions(date, now, listOf(plan), 3, null).none { it.id == "focus" })
  }

  @Test fun bedtimeAndHabitSuggestionsOnlyAppearAtAppropriateTime() {
    val evening = date.atTime(21, 30).atZone(now.zone)
    val habit = block("habit", 1080, 10).copy(kind = "Habit")
    val suggestions = PlannerMath.suggestions(date, evening, listOf(habit), 0, null, hasSleepMix = true)
    assertTrue(suggestions.any { it.id == "habits" })
    assertTrue(suggestions.any { it.id == "sleep" })
    assertTrue(PlannerMath.suggestions(date, now, listOf(habit), 0, null, hasSleepMix = true).isEmpty())
  }

  @Test fun rangeNavigationAndDismissalsUseTheSelectedLocalDate() {
    assertEquals(PlanRange(LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 11)), PlannerMath.range(date, "Week"))
    assertEquals(PlanRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)), PlannerMath.range(date, "Month"))
    assertEquals(date.plusWeeks(1), PlannerMath.move(date, "Week", 1))
    assertNotEquals(PlannerMath.dismissalKey(date, "focus"), PlannerMath.dismissalKey(date.plusDays(1), "focus"))
  }
  private fun rule(cadence: String, anchor: String, next: String = anchor, interval: Int = 1) =
    RecurringTransactionEntity(id=1,type="EXPENSE",amountMinor=50000,categoryId=1,
      cadence=cadence,anchorDate=anchor,nextDate=next,intervalCount=interval)

  @Test fun projectedRecurringBillsKeepMonthEndAndLeapYearAnchors() {
    val range=PlanRange(LocalDate.parse("2028-02-01"),LocalDate.parse("2028-04-30"))
    val items=PlannerMath.recurringItems(listOf(rule("MONTHLY","2024-01-31")),emptyList(),range)
    assertEquals(listOf("2028-02-29","2028-03-31","2028-04-30"),items.map { it.date.toString() })
    val yearly=PlannerMath.recurringItems(listOf(rule("YEARLY","2024-02-29")),emptyList(),range)
    assertEquals(listOf("2028-02-29"),yearly.map { it.date.toString() })
  }

  @Test fun weeklyProjectionIncludesEveryOccurrenceAndDeduplicatesRecordedPeriods() {
    val range=PlanRange(LocalDate.parse("2026-10-01"),LocalDate.parse("2026-10-31"))
    val recorded=FinanceTransactionEntity(id=42,type="EXPENSE",amountMinor=50000,categoryId=1,
      date="2026-10-09",isRecurringGenerated=true,recurringSourceId=1,recurringPeriod="2026-10-08")
    val items=PlannerMath.recurringItems(listOf(rule("WEEKLY","2026-10-01")),listOf(recorded),range)
    assertEquals(5,items.size)
    assertEquals(listOf("2026-10-01","2026-10-09","2026-10-15","2026-10-22","2026-10-29"),items.map { it.date.toString() })
    assertEquals(1,items.count { it.complete })
  }

  @Test fun intervalProjectionJumpsOldDatesAndExcludesDisabledRules() {
    val range=PlanRange(LocalDate.parse("2026-10-01"),LocalDate.parse("2026-10-07"))
    val active=rule("DAILY","2000-01-01",interval=2)
    val items=PlannerMath.recurringItems(listOf(active,active.copy(id=2,enabled=false)),emptyList(),range)
    assertTrue(items.size in 3..4)
    assertTrue(items.all { it.date in range.from..range.through && it.id == 1L })
    assertTrue(items.zipWithNext().all { (a,b) -> a.date.plusDays(2) == b.date })
  }

}
