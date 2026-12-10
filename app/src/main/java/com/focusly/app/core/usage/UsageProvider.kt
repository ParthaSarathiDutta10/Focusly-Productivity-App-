package com.focusly.app.core.usage

import java.time.LocalDate

data class AppUsage(val packageName: String, val name: String, val foregroundMillis: Long)
data class UsageDay(
  val date: LocalDate,
  val foregroundMillis: Long,
  val screenOnMillis: Long?,
  val apps: List<AppUsage>,
  val estimated: Boolean = false,
)
data class UsageReport(
  val hasAccess: Boolean,
  val available: Boolean,
  val days: List<UsageDay> = emptyList(),
  val message: String? = null,
) {
  val totalMillis: Long get() = days.sumOf { it.foregroundMillis }
  val dailyAverageMillis: Long get() = if (days.isEmpty()) 0 else totalMillis / days.size
  val topApps: List<AppUsage> get() = days.flatMap { it.apps }.groupBy { it.packageName }
    .map { (packageName, rows) -> AppUsage(packageName, rows.first().name, rows.sumOf { it.foregroundMillis }) }
    .sortedByDescending { it.foregroundMillis }
}

interface UsageProvider {
  fun hasAccess(): Boolean
  suspend fun usage(from: LocalDate, through: LocalDate): UsageReport
}

enum class UsageEventType { RESUMED, PAUSED, SCREEN_ON, SCREEN_OFF }
data class UsageEventRecord(val at: Long, val packageName: String, val type: UsageEventType, val activityClass: String = "")
data class UsageIntervals(val appMillis: Map<String, Long>, val foregroundMillis: Long, val screenOnMillis: Long?)

/** Union intervals to avoid counting multiple activities/windows as extra screen minutes. */
object UsageAggregation {
  fun aggregate(events: List<UsageEventRecord>, from: Long, through: Long): UsageIntervals {
    require(through >= from)
    val active = mutableMapOf<Pair<String, String>, Long>()
    val appIntervals = mutableMapOf<String, MutableList<Pair<Long, Long>>>()
    val screenIntervals = mutableListOf<Pair<Long, Long>>()
    var screenStarted: Long? = null
    var sawScreenEvent = false
    fun close(key: Pair<String, String>, end: Long) {
      val start = active.remove(key) ?: return
      val lower = start.coerceAtLeast(from)
      val upper = end.coerceAtMost(through)
      if (upper > lower) appIntervals.getOrPut(key.first) { mutableListOf() }.add(lower to upper)
    }
    events.asSequence().filter { it.at <= through }.sortedBy { it.at }.forEach { event ->
      when (event.type) {
        UsageEventType.RESUMED -> active.putIfAbsent(event.packageName to event.activityClass, event.at)
        UsageEventType.PAUSED -> {
          if (event.activityClass.isBlank()) active.keys.filter { it.first == event.packageName }
            .toList().forEach { close(it, event.at) }
          else close(event.packageName to event.activityClass, event.at)
        }
        UsageEventType.SCREEN_ON -> {
          sawScreenEvent = true
          if (screenStarted == null) screenStarted = event.at
        }
        UsageEventType.SCREEN_OFF -> {
          sawScreenEvent = true
          screenStarted?.let { start ->
            val lower = start.coerceAtLeast(from)
            val upper = event.at.coerceAtMost(through)
            if (upper > lower) screenIntervals.add(lower to upper)
          }
          screenStarted = null
          active.keys.toList().forEach { close(it, event.at) }
        }
      }
    }
    active.keys.toList().forEach { close(it, through) }
    screenStarted?.let { if (through > it.coerceAtLeast(from)) screenIntervals.add(it.coerceAtLeast(from) to through) }
    return UsageIntervals(appIntervals.mapValues { union(it.value) }, union(appIntervals.values.flatten()),
      if (sawScreenEvent) union(screenIntervals) else null)
  }

  private fun union(intervals: List<Pair<Long, Long>>): Long {
    if (intervals.isEmpty()) return 0
    val ordered = intervals.sortedBy { it.first }
    var lower = ordered.first().first
    var upper = ordered.first().second
    var total = 0L
    ordered.drop(1).forEach { (start, end) ->
      if (start <= upper) upper = maxOf(upper, end)
      else { total += upper - lower; lower = start; upper = end }
    }
    return total + upper - lower
  }
}
