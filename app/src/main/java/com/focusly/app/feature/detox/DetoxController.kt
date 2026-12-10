package com.focusly.app.feature.detox

import android.app.*
import android.content.*
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.room.withTransaction
import androidx.work.*
import com.focusly.app.MainActivity
import com.focusly.app.core.database.*
import com.focusly.app.core.datastore.SettingsStore
import com.focusly.app.core.notifications.Notifications
import com.focusly.app.core.usage.AndroidUsageProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.*

@Singleton
class DetoxController @Inject constructor(@ApplicationContext private val context: Context,
  private val db: FocuslyDatabase, private val settings: SettingsStore, private val provider: AndroidUsageProvider) {
  private val alarms = context.getSystemService(AlarmManager::class.java)
  private fun pending(end: Long): PendingIntent = PendingIntent.getBroadcast(context, 5500,
    Intent(context, DetoxReminderReceiver::class.java).setData(Uri.parse("focusly://detox-expiry")).putExtra("deadline", end),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

  suspend fun start(minutes: Long) {
    require(minutes in 1..1440)
    val now = System.currentTimeMillis()
    db.withTransaction {
      db.lifeDao().activeDetox()?.let { db.lifeDao().saveDetoxSession(it.copy(status = "CANCELLED", completedAt = now)) }
      db.lifeDao().saveDetoxSession(DetoxSessionEntity(startedAt = now, endsAt = now + minutes * 60_000))
    }
    restoreScheduling()
  }
  suspend fun cancel() {
    db.lifeDao().activeDetox()?.let { db.lifeDao().saveDetoxSession(it.copy(status = "CANCELLED", completedAt = System.currentTimeMillis())) }
    alarms.cancel(pending(0))
    WorkManager.getInstance(context).cancelUniqueWork("detox-expiry")
  }
  suspend fun restoreScheduling() {
    val session = db.lifeDao().activeDetox()
    if (session != null) {
      if (session.endsAt <= System.currentTimeMillis()) check()
      else {
        val intent = pending(session.endsAt)
        runCatching {
          if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, session.endsAt, intent)
          else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, session.endsAt, intent)
        }
        WorkManager.getInstance(context).enqueueUniqueWork("detox-expiry", ExistingWorkPolicy.REPLACE,
          OneTimeWorkRequestBuilder<DetoxCheckWorker>().setInitialDelay((session.endsAt-System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS).build())
      }
    }
    WorkManager.getInstance(context).enqueueUniquePeriodicWork("detox-quota-check", ExistingPeriodicWorkPolicy.KEEP,
      PeriodicWorkRequestBuilder<DetoxCheckWorker>(15, TimeUnit.MINUTES).build())
  }
  suspend fun check(expected: Long? = null) {
    var completed = false
    db.withTransaction {
      val session = db.lifeDao().activeDetox()
      if (session != null && session.endsAt <= System.currentTimeMillis() && (expected == null || session.endsAt == expected)) {
        db.lifeDao().saveDetoxSession(session.copy(status = "COMPLETED", completedAt = System.currentTimeMillis()))
        completed = true
      }
    }
    if (completed) notify(5500, "Detox commitment complete", "Your selected screen break has ended. Take a moment to check in.")
    val quotas = db.lifeDao().appQuotas().first().filter { it.enabled }
    if (quotas.isEmpty() || !provider.hasAccess()) return
    val today = LocalDate.now()
    val report = provider.usage(today, today)
    if (!report.available) return
    val totals = report.topApps.associateBy { it.packageName }
    val prefs = settings.snapshot()
    quotas.forEach { quota ->
      val app = totals[quota.packageName] ?: return@forEach
      val key = "quota_notified_${quota.packageName}_$today"
      if (app.foregroundMillis >= quota.limitMinutes * 60_000L && prefs[booleanPreferencesKey(key)] != true) {
        if (notify(5501 + (quota.packageName.hashCode() and 0xffff), "${app.name} daily reminder", "You've reached your ${quota.limitMinutes}-minute target. Consider a screen break."))
          settings.putBoolean(key, true)
      }
    }
  }
  private fun notify(id: Int, title: String, text: String): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(Notifications.GENERAL)?.importance == NotificationManager.IMPORTANCE_NONE) return false
    val intent = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java).putExtra("route", "detox"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    return runCatching { manager.notify(id, NotificationCompat.Builder(context, Notifications.GENERAL)
      .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title).setContentText(text)
      .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(intent).setAutoCancel(true)
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()) }.isSuccess
  }
}

@EntryPoint @InstallIn(SingletonComponent::class)
interface DetoxDependencies { fun detox(): DetoxController }

class DetoxCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result = runCatching {
    EntryPointAccessors.fromApplication(applicationContext, DetoxDependencies::class.java).detox().check()
    Result.success()
  }.getOrElse { Result.retry() }
}
class DetoxReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try { EntryPointAccessors.fromApplication(context.applicationContext, DetoxDependencies::class.java).detox().check(intent.getLongExtra("deadline", 0)) }
      finally { pending.finish() }
    }
  }
}
