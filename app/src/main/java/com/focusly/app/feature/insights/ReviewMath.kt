package com.focusly.app.feature.insights

import com.focusly.app.core.database.*
import com.focusly.app.feature.habits.HabitCalculations
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class HabitPeriodSummary(val successes: Int, val expected: Double) {
  val rate get() = if (expected <= 0) 0.0 else (successes / expected).coerceIn(0.0, 1.0)
  val missed get() = (expected - successes).coerceAtLeast(0.0)
}
data class ProductiveDay(val date: LocalDate, val score: Int, val tasks: Int, val habitRate: Double, val focusMinutes: Long)
data class GoalPeriodProgress(val id: Long, val name: String, val type: String, val start: BigDecimal,
  val end: BigDecimal, val target: BigDecimal) {
  val delta: BigDecimal get() = end.subtract(start)
  val fraction: Double get() = if (target.signum() <= 0) 0.0 else end.divide(target, 8, RoundingMode.HALF_UP).toDouble().coerceIn(0.0, 1.0)
  val pointsChange: Double get() = if (target.signum() <= 0) 0.0 else
    end.subtract(start).divide(target, 8, RoundingMode.HALF_UP).toDouble() * 100
}

object ReviewMath {
  fun habits(habits: List<HabitEntity>, entries: List<HabitEntryEntity>, from: LocalDate,
    through: LocalDate): HabitPeriodSummary {
    if (through < from) return HabitPeriodSummary(0, 0.0)
    val active = habits.filterNot { it.archived }
    val grouped = entries.groupBy { it.habitId }
    val expected = active.sumOf { HabitCalculations.opportunities(it, from, through) }
    val successes = active.sumOf { habit ->
      val dates = grouped[habit.id].orEmpty().filter { HabitCalculations.successful(habit, it) }
        .mapNotNull { runCatching { LocalDate.parse(it.localDate) }.getOrNull() }
        .filter { it in from..through && HabitCalculations.eligible(habit, it) }.distinct()
      if (!HabitCalculations.flexible(habit)) dates.size else dates.groupBy { date ->
        when (habit.frequencyType) {
          "WEEKLY_COUNT" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
          "MONTHLY_COUNT" -> date.withDayOfMonth(1)
          else -> {
            val anchor = HabitCalculations.start(habit); val interval = habit.frequencyInterval.coerceAtLeast(1)
            anchor.plusDays(Math.floorDiv(ChronoUnit.DAYS.between(anchor, date), interval.toLong()) * interval)
          }
        }
      }.values.sumOf { minOf(it.size, habit.frequencyCount.coerceAtLeast(1)) }
    }
    return HabitPeriodSummary(successes, expected)
  }

  /** Public score: tasks 40% (3/day cap), scheduled habit success 35%, focus 25% (90m/day cap). */
  fun mostProductive(from: LocalDate, through: LocalDate, taskDays: List<CompletedTaskDay>,
    focusDays: List<FocusDay>, habits: List<HabitEntity>, entries: List<HabitEntryEntity>): ProductiveDay? {
    if (through < from) return null
    val tasks = taskDays.associateBy { it.date }; val focus = focusDays.associateBy { it.date }
    return generateSequence(from) { it.plusDays(1) }.takeWhile { it <= through }.map { day ->
      val completed = tasks[day.toString()]?.completed ?: 0
      val habit = ReviewMath.habits(habits, entries.filter { it.localDate == day.toString() }, day, day)
      val minutes = (focus[day.toString()]?.millis ?: 0) / 60000
      ProductiveDay(day, InsightMath.dayScore(completed, habit.rate, minutes), completed, habit.rate, minutes)
    }.filter { it.tasks > 0 || it.habitRate > 0 || it.focusMinutes > 0 }
      .maxWithOrNull(compareBy<ProductiveDay> { it.score }.thenBy { it.tasks }.thenBy { it.focusMinutes }.thenBy { it.date })
  }

  fun goal(snapshot: GoalReviewSnapshot): GoalPeriodProgress = GoalPeriodProgress(snapshot.id, snapshot.name,
    snapshot.goalType, BigDecimal(snapshot.startValue), BigDecimal(snapshot.endValue), BigDecimal(snapshot.targetValue))

  fun previousRange(range: ReviewRange, monthly: Boolean): ReviewRange = if (monthly) {
    val from = range.from.minusMonths(1).withDayOfMonth(1)
    ReviewRange(from, from.withDayOfMonth(from.lengthOfMonth()))
  } else ReviewRange(range.from.minusWeeks(1), range.through.minusWeeks(1))

  fun dailyChart(days: List<FocusDay>, from: LocalDate, through: LocalDate): List<Pair<LocalDate, Long>> {
    if (through < from) return emptyList()
    val lookup = days.associateBy { it.date }
    return generateSequence(from) { it.plusDays(1) }.takeWhile { it <= through }
      .map { it to (lookup[it.toString()]?.millis ?: 0L) }.toList()
  }
}
