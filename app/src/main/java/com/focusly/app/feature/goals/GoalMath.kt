package com.focusly.app.feature.goals

import com.focusly.app.core.database.GoalEntity
import com.focusly.app.core.database.GoalMilestoneEntity
import java.math.BigDecimal
import java.math.RoundingMode

data class GoalProgress(val current: BigDecimal, val target: BigDecimal, val fraction: Float, val isComplete: Boolean)

object GoalMath {
  val types = setOf("PERCENTAGE", "NUMERIC", "MONEY", "COUNT", "MILESTONE")

  fun value(input: String, type: String): BigDecimal {
    require(type in types) { "Choose a supported goal type" }
    require(input.length in 1..40) { "Enter a valid value" }
    val value = try { BigDecimal(input.trim()).stripTrailingZeros() }
      catch (_: NumberFormatException) { throw IllegalArgumentException("Enter a valid value") }
    require(value.signum() >= 0 && value <= BigDecimal("9999999999.99")) { "Value must be between 0 and 9,999,999,999.99" }
    val scale = when (type) { "MONEY" -> 2; "COUNT", "MILESTONE" -> 0; else -> 6 }
    require(value.scale() <= scale) { if (scale == 0) "Use a whole number" else "Use at most $scale decimal places" }
    if (type == "PERCENTAGE") require(value <= BigDecimal("100")) { "Percentage must be between 0 and 100" }
    return value
  }

  fun canonicalValue(input: String, type: String): String = value(input, type).toPlainString()

  fun progress(goal: GoalEntity, milestones: List<GoalMilestoneEntity> = emptyList()): GoalProgress {
    val current: BigDecimal
    val target: BigDecimal
    if (goal.goalType == "MILESTONE" && milestones.isNotEmpty()) {
      current = BigDecimal.valueOf(milestones.count { it.isCompleted }.toLong())
      target = BigDecimal.valueOf(milestones.size.toLong())
    } else {
      current = value(goal.currentValue, goal.goalType)
      target = value(goal.targetValue, goal.goalType)
    }
    val fraction = if (target.signum() == 0) 0f else current.divide(target, 6, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)
    return GoalProgress(current, target, fraction, target.signum() > 0 && current >= target)
  }

  /** Also rejects cycles already present in a parent chain, which may arrive in an invalid backup. */
  fun hierarchyIsValid(goalId: Long, parentId: Long?, parents: Map<Long, Long?>): Boolean {
    val visited = mutableSetOf<Long>()
    var cursor = parentId
    while (cursor != null) {
      if (cursor == goalId || !visited.add(cursor) || !parents.containsKey(cursor)) return false
      cursor = parents[cursor]
    }
    return true
  }
}
