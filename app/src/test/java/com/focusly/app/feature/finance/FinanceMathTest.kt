package com.focusly.app.feature.finance

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class FinanceMathTest {
  @Test fun currencyUsesExactPoishaAndRoundsHalfUp() {
    assertEquals(100L, FinanceMath.parseMinor("1"))
    assertEquals(123456L, FinanceMath.parseMinor("৳1,234.56"))
    assertEquals(13L, FinanceMath.parseMinor("0.125"))
    assertEquals(12L, FinanceMath.parseMinor("0.1249"))
    assertEquals(-13L, FinanceMath.parseMinor("-0.125"))
    assertEquals(12345L, FinanceMath.parseMinor("১২৩.৪৫"))
    assertEquals("0.01", FinanceMath.decimalAmount(1))
  }

  @Test fun rejectsOutOfRangeMoney() {
    assertThrows(IllegalArgumentException::class.java) { FinanceMath.parseMinor("1000000000000") }
    assertThrows(IllegalArgumentException::class.java) { FinanceMath.parseMinor("not money") }
    assertThrows(IllegalArgumentException::class.java) { FinanceMath.parseMinor("1e99999999") }
  }

  @Test fun monthlyRecurrenceKeepsJanuaryThirtyFirstAnchor() {
    val anchor = LocalDate.of(2026, 1, 31)
    val february = FinanceMath.nextOccurrence(anchor, anchor, "MONTHLY")
    assertEquals(LocalDate.of(2026, 2, 28), february)
    assertEquals(LocalDate.of(2026, 3, 31), FinanceMath.nextOccurrence(anchor, february, "MONTHLY"))
  }

  @Test fun yearlyRecurrenceReturnsToLeapDayAndIntervalsWork() {
    val anchor = LocalDate.of(2024, 2, 29)
    val next = FinanceMath.nextOccurrence(anchor, LocalDate.of(2027, 2, 28), "YEARLY")
    assertEquals(LocalDate.of(2028, 2, 29), next)
    assertEquals(anchor.plusDays(3), FinanceMath.nextOccurrence(anchor, anchor, "DAILY", 3))
    assertEquals(anchor.plusWeeks(2), FinanceMath.nextOccurrence(anchor, anchor, "WEEKLY", 2))
  }

  @Test fun overspentBudgetPreservesNegativeRemaining() {
    val budget = FinanceMath.budget(10000, 12500)
    assertEquals(-2500L, budget.remainingMinor)
    assertEquals("125", budget.usagePercent)
    assertEquals(1f, budget.fraction)
    assertEquals(.25f, FinanceMath.ratio(2500, 10000))
  }

  @Test fun categoriesHaveSeparateIncomeAndExpenseOther() {
    val categories = FinanceMath.defaultCategories()
    assertEquals(16, categories.size)
    assertEquals(2, categories.count { it.name == "Other" })
    assertEquals(16, categories.map { it.type to it.name }.distinct().size)
  }
}
