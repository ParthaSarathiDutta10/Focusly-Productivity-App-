package com.focusly.app.feature.planner

import com.focusly.app.core.database.RecurringTransactionEntity
import com.focusly.app.core.database.FinanceTransactionEntity
import com.focusly.app.feature.finance.FinanceMath
import java.time.temporal.ChronoUnit
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.YearMonth

data class PlanItem(val key: String, val id: Long, val title: String, val date: LocalDate,
  val time: Int?, val kind: String, val route: String, val complete: Boolean = false,
  val detail: String = "", val durationMinutes: Int = 30, val privateFinance: Boolean = false)
data class PlanRange(val from: LocalDate = LocalDate.now(), val through: LocalDate = LocalDate.now())
data class PlannerSuggestion(val id: String, val title: String, val detail: String,
  val route: String, val slotMinutes: Int? = null)

object PlannerMath {
  /** Calendar projections never generate or modify financial records. */
  fun recurringItems(rules: List<RecurringTransactionEntity>, recorded: List<FinanceTransactionEntity>, range: PlanRange): List<PlanItem> {
    val recordedKeys = recorded.mapNotNull { row -> row.recurringSourceId?.let { "$it|${row.recurringPeriod ?: row.date}" } }.toSet()
    val result = recorded.map { row ->
      PlanItem("bill_recorded_${row.id}", row.id, row.note.ifBlank { "Recorded recurring ${row.type.lowercase()}" },
        LocalDate.parse(row.date), row.timeMinutes, "Finance", "finance", true,
        FinanceMath.formatMoney(row.amountMinor), privateFinance = true)
    }.toMutableList()
    rules.filter { it.enabled }.forEach { rule ->
      val anchor = LocalDate.parse(rule.anchorDate)
      var date = LocalDate.parse(rule.nextDate)
      val interval = rule.intervalCount.toLong()
      if (date < range.from) {
        val steps = when (rule.cadence) {
          "DAILY" -> ChronoUnit.DAYS.between(date, range.from) / interval
          "WEEKLY" -> ChronoUnit.DAYS.between(date, range.from) / (7 * interval)
          "MONTHLY" -> ChronoUnit.MONTHS.between(YearMonth.from(date), YearMonth.from(range.from)) / interval
          "YEARLY" -> (range.from.year - date.year).toLong() / interval
          else -> 0
        }
        if (steps > 0) date = when (rule.cadence) {
          "DAILY" -> date.plusDays(steps * interval)
          "WEEKLY" -> date.plusWeeks(steps * interval)
          "MONTHLY" -> date.plusMonths(steps * interval).let { it.withDayOfMonth(minOf(anchor.dayOfMonth, it.lengthOfMonth())) }
          "YEARLY" -> date.plusYears(steps * interval).withMonth(anchor.monthValue).let { it.withDayOfMonth(minOf(anchor.dayOfMonth, it.lengthOfMonth())) }
          else -> date
        }
        while (date < range.from) date = FinanceMath.nextOccurrence(anchor, date, rule.cadence, rule.intervalCount)
      }
      while (date <= range.through) {
        if ("${rule.id}|$date" !in recordedKeys) result.add(PlanItem("bill_${rule.id}_$date", rule.id,
          rule.note.ifBlank { "Recurring ${rule.type.lowercase()}" }, date, null, "Finance", "finance", false,
          FinanceMath.formatMoney(rule.amountMinor), privateFinance = true))
        if (date == range.through) break
        date = FinanceMath.nextOccurrence(anchor, date, rule.cadence, rule.intervalCount)
      }
    }
    return result.sortedWith(compareBy<PlanItem> { it.date }.thenBy { it.key })
  }

  fun range(date: LocalDate, mode: String): PlanRange = when (mode) {
    "Month" -> PlanRange(date.withDayOfMonth(1), YearMonth.from(date).atEndOfMonth())
    "Week" -> date.minusDays((date.dayOfWeek.value - 1).toLong()).let { PlanRange(it, it.plusDays(6)) }
    else -> PlanRange(date, date)
  }
  fun move(date: LocalDate, mode: String, direction: Long): LocalDate = when (mode) {
    "Month" -> date.plusMonths(direction)
    "Week" -> date.plusWeeks(direction)
    else -> date.plusDays(direction)
  }
  /** Earliest available 5-minute boundary in 08:00–22:30; never places a block in the past. */
  fun firstFreeSlot(date: LocalDate, items: List<PlanItem>, now: ZonedDateTime,
    durationMinutes: Int = 25): Int? {
    if (date < now.toLocalDate() || durationMinutes !in 1..870) return null
    val nowMinute = now.hour * 60 + now.minute + if (now.second > 0 || now.nano > 0) 1 else 0
    val earliest = maxOf(480, if (date == now.toLocalDate()) nowMinute else 480)
    var candidate = ((earliest + 4) / 5) * 5
    val busy = items.filter { it.time != null && !it.complete }.map {
      val minute = checkNotNull(it.time)
      val offset = java.time.temporal.ChronoUnit.DAYS.between(date, it.date).toInt() * 1440
      (minute + offset) to (minute + offset + it.durationMinutes.coerceAtLeast(1))
    }.filter { it.second > 0 && it.first < 1440 }.sortedBy { it.first }
    busy.forEach { (start, end) ->
      if (candidate < end && candidate + durationMinutes > start) candidate = ((end + 4) / 5) * 5
    }
    return candidate.takeIf { it + durationMinutes <= 1350 }
  }

  fun suggestions(date: LocalDate, now: ZonedDateTime, items: List<PlanItem>, unscheduledCount: Int,
    firstTask: String?, budgetLimit: Long = 0, budgetSpent: Long = 0, bedtime: Int = 1320,
    hasSleepMix: Boolean = false, financeVisible: Boolean = true): List<PlannerSuggestion> = buildList {
    if (date < now.toLocalDate()) return@buildList
    val today = date == now.toLocalDate()
    val minute = now.hour * 60 + now.minute
    if (today && financeVisible && budgetLimit > 0 && budgetSpent.toDouble() / budgetLimit >= .9)
      add(PlannerSuggestion("budget", "Check your monthly budget", "At least 90% of your monthly budget is used.", "finance"))
    items.firstOrNull { it.kind in setOf("Goal", "Milestone") && !it.complete && it.date in date..date.plusDays(1) }?.let {
      add(PlannerSuggestion("goal_${it.key}", "A goal deadline is near", it.title, "goals"))
    }
    val incompleteHabits = items.count { it.kind == "Habit" && it.date == date && !it.complete }
    if (today && minute >= 1080 && incompleteHabits > 0)
      add(PlannerSuggestion("habits", "Close your habit loop", "$incompleteHabits habits still need a log today.", "habits"))
    val remainingTasks = unscheduledCount + items.count { it.kind == "Task" && it.date == date && !it.complete }
    val recentFocus = today && items.any { it.kind == "Focus" && it.date == date && (it.time ?: -1440) >= minute - 120 }
    val plannedFocus = items.any { it.kind == "Plan" && it.date == date && !it.complete && it.title.contains("focus", true) }
    if (remainingTasks >= 3 && !recentFocus && !plannedFocus) {
      val slot = firstFreeSlot(date, items, now)
      add(PlannerSuggestion("focus", if (slot == null) "Review tomorrow's workload" else "Make room for focused work",
        if (slot == null) "There is no 25-minute opening left in the planning window."
        else "A free 25-minute block can move ${firstTask ?: "your next task"} forward.", if (slot == null) "tasks" else "planner", slot))
    }
    if (today && hasSleepMix && minute in (bedtime - 45).coerceAtLeast(0)..bedtime)
      add(PlannerSuggestion("sleep", "Ease into your evening", "Your bedtime is near. Start a saved sleep mix.", "sounds"))
  }.take(3)

  fun dismissalKey(date: LocalDate, suggestionId: String) = "$date|$suggestionId"
}
