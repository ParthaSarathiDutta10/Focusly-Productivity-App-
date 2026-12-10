package com.focusly.app.feature.goals

import com.focusly.app.core.database.GoalEntity
import com.focusly.app.core.database.GoalMilestoneEntity
import org.junit.Assert.*
import org.junit.Test

class GoalMathTest {
  private fun goal(type: String, current: String, target: String) =
    GoalEntity(name = "Test", goalType = type, currentValue = current, targetValue = target, startDate = "2026-10-08")

  @Test fun everyGoalTypeHasCorrectProgress() {
    assertEquals(.5f, GoalMath.progress(goal("PERCENTAGE", "50", "100")).fraction)
    assertEquals(.25f, GoalMath.progress(goal("NUMERIC", "2.5", "10")).fraction)
    assertEquals(.5f, GoalMath.progress(goal("MONEY", "0.10", "0.20")).fraction)
    assertEquals(.3f, GoalMath.progress(goal("COUNT", "3", "10")).fraction)
    val milestones = listOf(
      GoalMilestoneEntity(goalId = 1, title = "Done", isCompleted = true),
      GoalMilestoneEntity(goalId = 1, title = "Pending"),
    )
    assertEquals(.5f, GoalMath.progress(goal("MILESTONE", "0", "2"), milestones).fraction)
  }

  @Test fun completionClampsVisualButPreservesExactValue() {
    val progress = GoalMath.progress(goal("MONEY", "100.01", "100"))
    assertTrue(progress.isComplete)
    assertEquals(1f, progress.fraction)
    assertEquals("100.01", progress.current.toPlainString())
    assertEquals("0.1", GoalMath.canonicalValue("0.10", "MONEY"))
  }

  @Test fun wholeCountsAndMoneyPrecisionAreValidated() {
    assertThrows(IllegalArgumentException::class.java) { GoalMath.value("0.5", "COUNT") }
    assertThrows(IllegalArgumentException::class.java) { GoalMath.value("1.001", "MONEY") }
    assertThrows(IllegalArgumentException::class.java) { GoalMath.value("101", "PERCENTAGE") }
    assertThrows(IllegalArgumentException::class.java) { GoalMath.value("-1", "NUMERIC") }
  }

  @Test fun nestedAndPreviouslyCorruptedCyclesAreRejected() {
    val parents = mapOf(1L to null, 2L to 1L, 3L to 2L)
    assertTrue(GoalMath.hierarchyIsValid(4, 3, parents))
    assertFalse(GoalMath.hierarchyIsValid(1, 3, parents))
    assertFalse(GoalMath.hierarchyIsValid(1, 1, parents))
    assertFalse(GoalMath.hierarchyIsValid(4, 9, parents))
    assertFalse(GoalMath.hierarchyIsValid(4, 2, mapOf(2L to 3L, 3L to 2L)))
  }
}
