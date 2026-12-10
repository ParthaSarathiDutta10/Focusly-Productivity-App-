package com.focusly.app.core.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class AndroidUsageProvider @Inject constructor(@ApplicationContext private val context: Context) : UsageProvider {
  override fun hasAccess(): Boolean = runCatching {
    context.getSystemService(AppOpsManager::class.java)
      .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
  }.getOrDefault(false)

  fun openAccessSettings() {
    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }

  override suspend fun usage(from: LocalDate, through: LocalDate): UsageReport = withContext(Dispatchers.IO) {
    require(!through.isBefore(from) && ChronoUnit.DAYS.between(from, through) <= 366) { "Choose a date range up to one year." }
    if (!hasAccess()) return@withContext UsageReport(false, false,
      message = "Allow Usage Access to see actual app activity. Data stays on this device.")
    if (!context.getSystemService(UserManager::class.java).isUserUnlocked)
      return@withContext UsageReport(true, false, message = "Unlock the device to read screen-time information.")
    val manager = context.getSystemService(UsageStatsManager::class.java)
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val first = from.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = through.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli().coerceAtMost(now)
    if (end <= first) return@withContext UsageReport(true, true)
    val events = mutableListOf<UsageEventRecord>()
    val queried = runCatching { manager.queryEvents(first - 86_400_000L, end) }.getOrNull()
    queried?.let { rows ->
      val event = UsageEvents.Event()
      while (rows.hasNextEvent()) {
        rows.getNextEvent(event)
        val type = when (event.eventType) {
          UsageEvents.Event.ACTIVITY_RESUMED -> UsageEventType.RESUMED
          UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> UsageEventType.PAUSED
          UsageEvents.Event.SCREEN_INTERACTIVE -> UsageEventType.SCREEN_ON
          UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEventType.SCREEN_OFF
          else -> null
        }
        if (type != null) events.add(UsageEventRecord(event.timeStamp, event.packageName.orEmpty(), type, event.className.orEmpty()))
      }
    }
    val labels = mutableMapOf<String, String>()
    fun label(packageName: String): String = labels.getOrPut(packageName) {
      runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(packageName, 0)).toString() }
        .getOrDefault(packageName)
    }
    var unavailable = false
    val days = (0..ChronoUnit.DAYS.between(from, through)).map { from.plusDays(it) }.filter { !it.isAfter(LocalDate.now(zone)) }.map { date ->
      val lower = date.atStartOfDay(zone).toInstant().toEpochMilli()
      val upper = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli().coerceAtMost(now)
      // Detailed events are retained briefly. Older dates use OS aggregated estimates.
      val detailed = events.any { it.at in lower until upper }
      if (detailed) {
        val result = UsageAggregation.aggregate(events, lower, upper)
        UsageDay(date, result.foregroundMillis, result.screenOnMillis,
          result.appMillis.map { (pkg, millis) -> AppUsage(pkg, label(pkg), millis) }.sortedByDescending { it.foregroundMillis })
      } else {
        val raw = runCatching { manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, lower, upper) }.getOrNull()
        if (raw == null) unavailable = true
        val estimates = raw.orEmpty()
          .filter { it.totalTimeInForeground > 0 }.groupBy { it.packageName }
          .map { (pkg, rows) -> AppUsage(pkg, label(pkg), rows.sumOf { it.totalTimeInForeground }) }
          .sortedByDescending { it.foregroundMillis }
        UsageDay(date, estimates.sumOf { it.foregroundMillis }, null, estimates, estimated = true)
      }
    }
    if (unavailable) return@withContext UsageReport(true, false,
      message = "Android could not provide screen-time data for this period. Try again after unlocking the device.")
    UsageReport(true, true, days,
      if (days.any { it.estimated }) "Older days use Android daily estimates. Availability and precision depend on the device." else null)
  }
}
