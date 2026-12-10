package com.focusly.app.feature.habits

import com.focusly.app.core.database.HabitEntity
import com.focusly.app.core.database.HabitEntryEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class HabitStreak(val start: LocalDate, val end: LocalDate, val length: Int)

data class HabitOverview(
  val score: Double,
  val monthChange: Double,
  val yearChange: Double,
  val total: Int,
  val currentStreak: Int,
  val bestStreak: Int,
)

data class HabitBucket(val date: LocalDate, val label: String, val value: Double)

data class HabitTargetSummary(val label: String, val actual: Double, val target: Double)

/** Local-date calculations; absence is always distinct from explicit failure or a recorded zero. */
object HabitCalculations {
  fun start(habit: HabitEntity): LocalDate =
    runCatching { LocalDate.parse(habit.startDate) }.getOrDefault(LocalDate.now())

  fun days(value: String): Set<Int> =
    value.split(',').mapNotNull { it.toIntOrNull() }.filter { it in 1..7 }.toSet()

  fun flexible(habit: HabitEntity) =
    habit.frequencyType in setOf("WEEKLY_COUNT", "MONTHLY_COUNT", "COUNT_IN_N_DAYS")

  fun successful(habit: HabitEntity, entry: HabitEntryEntity?): Boolean {
    if (entry == null) return false
    if (habit.type == "YES_NO") return entry.booleanValue == true
    val actual = entry.numericValue?.takeIf { it.isFinite() } ?: return false
    return when (habit.targetType) {
      "AT_MOST" -> actual <= habit.targetValue
      "EXACTLY" -> abs(actual - habit.targetValue) < 0.0000001
      else -> actual >= habit.targetValue
    }
  }

  fun eligible(habit: HabitEntity, date: LocalDate, respectStart: Boolean = true): Boolean {
    val anchor = start(habit)
    if (respectStart && date.isBefore(anchor)) return false
    return when (habit.frequencyType) {
      "WEEKDAYS" -> date.dayOfWeek.value in days(habit.weekdays)
      "EVERY_N_DAYS" ->
        Math.floorMod(
          ChronoUnit.DAYS.between(anchor, date),
          habit.frequencyInterval.coerceAtLeast(1).toLong(),
        ) == 0L
      else -> true
    }
  }

  private fun dateRange(from: LocalDate, through: LocalDate): List<LocalDate> {
    if (through.isBefore(from)) return emptyList()
    return (0..ChronoUnit.DAYS.between(from, through)).map(from::plusDays)
  }

  private fun windowStart(habit: HabitEntity, date: LocalDate): LocalDate =
    when (habit.frequencyType) {
      "WEEKLY_COUNT" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
      "MONTHLY_COUNT" -> date.withDayOfMonth(1)
      else ->
        start(habit)
          .plusDays(
            Math.floorDiv(
              ChronoUnit.DAYS.between(start(habit), date),
              habit.frequencyInterval.coerceAtLeast(1).toLong(),
            ) * habit.frequencyInterval.coerceAtLeast(1)
          )
    }

  private fun windowEnd(habit: HabitEntity, window: LocalDate): LocalDate =
    when (habit.frequencyType) {
      "WEEKLY_COUNT" -> window.plusDays(6)
      "MONTHLY_COUNT" -> window.with(TemporalAdjusters.lastDayOfMonth())
      else -> window.plusDays(habit.frequencyInterval.coerceAtLeast(1).toLong() - 1)
    }

  /** Flexible quotas are prorated by elapsed days; scores never count future opportunities. */
  fun opportunities(
    habit: HabitEntity,
    from: LocalDate,
    through: LocalDate,
    respectStart: Boolean = true,
  ): Double {
    val lower = if (respectStart && from.isBefore(start(habit))) start(habit) else from
    val dates = dateRange(lower, through)
    if (!flexible(habit)) return dates.count { eligible(habit, it, respectStart) }.toDouble()
    return dates
      .groupBy { windowStart(habit, it) }
      .entries
      .sumOf { (window, included) ->
        included.size.toDouble() * habit.frequencyCount.coerceAtLeast(1) /
          (ChronoUnit.DAYS.between(window, windowEnd(habit, window)) + 1)
      }
  }

  fun score(habit: HabitEntity, entries: List<HabitEntryEntity>, through: LocalDate): Double {
    val expected = opportunities(habit, start(habit), through)
    if (expected <= 0) return 0.0
    val successes =
      entries
        .filter { it.habitId == habit.id && successful(habit, it) }
        .mapNotNull { runCatching { LocalDate.parse(it.localDate) }.getOrNull() }
        .filter { !it.isAfter(through) && eligible(habit, it) }
        .distinct()
    val count =
      if (flexible(habit))
        successes
          .groupBy { windowStart(habit, it) }
          .values
          .sumOf { min(it.size, habit.frequencyCount.coerceAtLeast(1)) }
          .toDouble()
      else successes.size.toDouble()
    return (count / expected * 100).coerceIn(0.0, 100.0)
  }

  fun streaks(
    habit: HabitEntity,
    entries: List<HabitEntryEntity>,
    today: LocalDate,
  ): List<HabitStreak> {
    val byDate = entries.filter { it.habitId == habit.id }.associateBy { it.localDate }
    val dates = dateRange(start(habit), today)
    val opportunities: List<Pair<LocalDate, Boolean>> =
      if (flexible(habit)) {
        dates
          .groupBy { windowStart(habit, it) }
          .mapNotNull { (window, periodDates) ->
            val success =
              periodDates.count { successful(habit, byDate[it.toString()]) } >=
                habit.frequencyCount.coerceAtLeast(1)
            // An open quota period is allowed to remain unfinished; it breaks only at expiry.
            if (!success && windowEnd(habit, window).isAfter(today)) null else window to success
          }
      } else
        dates
          .filter { eligible(habit, it) }
          .mapNotNull { date ->
            if (date == today && byDate[date.toString()] == null) null
            else date to successful(habit, byDate[date.toString()])
          }
    val runs = mutableListOf<HabitStreak>()
    var runStart: LocalDate? = null
    var runEnd: LocalDate? = null
    var length = 0
    opportunities.forEach { (date, success) ->
      if (success) {
        if (runStart == null) runStart = date
        runEnd = date
        length++
      } else {
        if (runStart != null) runs += HabitStreak(runStart!!, runEnd!!, length)
        runStart = null
        runEnd = null
        length = 0
      }
    }
    if (runStart != null) runs += HabitStreak(runStart!!, runEnd!!, length)
    return runs
  }

  fun currentStreak(habit: HabitEntity, entries: List<HabitEntryEntity>, today: LocalDate): Int {
    val runs = streaks(habit, entries, today)
    val last = runs.lastOrNull() ?: return 0
    val byDate = entries.filter { it.habitId == habit.id }.associateBy { it.localDate }
    if (flexible(habit)) {
      val currentWindow = windowStart(habit, today)
      val previousWindow = windowStart(habit, currentWindow.minusDays(1))
      return if (
        last.end == currentWindow ||
          (last.end == previousWindow && windowEnd(habit, currentWindow).isAfter(today))
      )
        last.length
      else 0
    }
    val lastDue = dateRange(last.end.plusDays(1), today).filter { eligible(habit, it) }
    val broken = lastDue.any { it != today || byDate[it.toString()] != null }
    return if (broken) 0 else last.length
  }

  fun overview(
    habit: HabitEntity,
    entries: List<HabitEntryEntity>,
    today: LocalDate,
  ): HabitOverview {
    val score = score(habit, entries, today)
    val runs = streaks(habit, entries, today)
    return HabitOverview(
      score,
      score - score(habit, entries, today.withDayOfMonth(1).minusDays(1)),
      score - score(habit, entries, today.withDayOfYear(1).minusDays(1)),
      entries.count {
        it.habitId == habit.id &&
          !LocalDate.parse(it.localDate).isAfter(today) &&
          successful(habit, it)
      },
      currentStreak(habit, entries, today),
      runs.maxOfOrNull { it.length } ?: 0,
    )
  }

  fun aggregate(
    habit: HabitEntity,
    entries: List<HabitEntryEntity>,
    from: LocalDate,
    through: LocalDate,
  ): Double =
    entries
      .filter {
        it.habitId == habit.id &&
          runCatching { LocalDate.parse(it.localDate) in from..through }.getOrDefault(false)
      }
      .sumOf {
        if (habit.type == "MEASURABLE") it.numericValue ?: 0.0
        else if (it.booleanValue == true) 1.0 else 0.0
      }

  fun targetSummaries(
    habit: HabitEntity,
    entries: List<HabitEntryEntity>,
    today: LocalDate,
  ): List<HabitTargetSummary> {
    val week = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val month = today.withDayOfMonth(1)
    val quarter = today.withMonth(((today.monthValue - 1) / 3) * 3 + 1).withDayOfMonth(1)
    val year = today.withDayOfYear(1)
    return listOf(
        Triple("Today", today, today),
        Triple("Week", week, week.plusDays(6)),
        Triple("Month", month, month.plusMonths(1).minusDays(1)),
        Triple("Quarter", quarter, quarter.plusMonths(3).minusDays(1)),
        Triple("Year", year, year.plusYears(1).minusDays(1)),
      )
      .map { (label, from, to) ->
        HabitTargetSummary(
          label,
          aggregate(habit, entries, from, minOf(to, today)),
          habit.targetValue * opportunities(habit, from, to, respectStart = false),
        )
      }
  }

  fun graphDates(habit: HabitEntity, today: LocalDate, period: String): List<LocalDate> {
    val lower =
      when (period) {
        "Week" -> today.minusDays(6)
        "Month" -> today.minusDays(29)
        "Quarter" -> today.minusMonths(3).plusDays(1)
        "Year" -> today.minusYears(1).plusDays(1)
        else -> start(habit)
      }
    val from = maxOf(lower, start(habit))
    val all = dateRange(from, today)
    if (all.size <= 40) return all
    val step = max(1, all.size / 30)
    return all.filterIndexed { i, _ -> i % step == 0 || i == all.lastIndex }
  }

  fun history(
    habit: HabitEntity,
    entries: List<HabitEntryEntity>,
    today: LocalDate,
    period: String,
  ): List<HabitBucket> {
    val from =
      when (period) {
        "Day" -> today.minusDays(6)
        "Week" -> today.minusWeeks(7)
        "Month" -> today.minusMonths(5).withDayOfMonth(1)
        "Quarter" -> today.minusMonths(15).withDayOfMonth(1)
        else -> today.minusYears(4).withDayOfYear(1)
      }
    val relevant =
      entries.filter { it.habitId == habit.id && LocalDate.parse(it.localDate) in from..today }
    val dates = dateRange(from, today)
    fun bucket(date: LocalDate) =
      when (period) {
        "Week" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        "Month" -> date.withDayOfMonth(1)
        "Quarter" -> date.withMonth(((date.monthValue - 1) / 3) * 3 + 1).withDayOfMonth(1)
        "Year" -> date.withDayOfYear(1)
        else -> date
      }
    return dates.groupBy(::bucket).map { (date, days) ->
      val value =
        relevant
          .filter { LocalDate.parse(it.localDate) in days }
          .sumOf {
            if (habit.type == "MEASURABLE") it.numericValue ?: 0.0
            else if (successful(habit, it)) 1.0 else 0.0
          }
      val label =
        when (period) {
          "Day" -> date.dayOfWeek.name.take(1)
          "Week" -> "${date.dayOfMonth}/${date.monthValue}"
          "Quarter" -> "Q${(date.monthValue-1)/3+1}"
          "Year" -> date.year.toString()
          else -> date.month.name.take(3)
        }
      HabitBucket(date, label, value)
    }
  }

  fun frequencyLabel(habit: HabitEntity): String =
    when (habit.frequencyType) {
      "EVERY_N_DAYS" -> "Every ${habit.frequencyInterval} days"
      "WEEKLY_COUNT" -> "${habit.frequencyCount} times per week"
      "MONTHLY_COUNT" -> "${habit.frequencyCount} times per month"
      "COUNT_IN_N_DAYS" -> "${habit.frequencyCount} times in ${habit.frequencyInterval} days"
      "WEEKDAYS" ->
        days(habit.weekdays).sorted().joinToString(" · ") {
          DayOfWeek.of(it).name.take(3).lowercase().replaceFirstChar(Char::uppercase)
        }
      else -> "Every day"
    }
}
