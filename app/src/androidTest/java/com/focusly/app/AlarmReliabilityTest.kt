package com.focusly.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.alarms.AlarmRingingService
import com.focusly.app.core.database.TaskEntity
import com.focusly.app.core.notifications.Notifications
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmReliabilityTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val repo =
    EntryPointAccessors.fromApplication(context, TestDependencies::class.java).repo()

  @Test
  fun concurrentDeliveriesClaimAnOccurrenceOnceAndSnoozeCanRingAgain() = runBlocking {
    val trigger = System.currentTimeMillis() - 1000
    val task = TaskEntity(title = "Single alarm regression", scheduledAt = trigger)
    val id = repo.saveTask(task)
    try {
      val claimed = coroutineScope {
        (1..8)
          .map {
            async(Dispatchers.IO) {
              repo.claimTaskAlarm(id, trigger, trigger, System.currentTimeMillis())
            }
          }
          .awaitAll()
      }
      assertEquals("Only one receiver may own the delivered alarm", 1, claimed.count { it })
      assertFalse(repo.claimTaskAlarm(id, trigger, trigger, System.currentTimeMillis()))

      val snoozeTrigger = trigger + 60_000
      assertTrue(repo.claimTaskAlarm(id, trigger, snoozeTrigger, snoozeTrigger))
      assertFalse(repo.claimTaskAlarm(id, trigger, snoozeTrigger, snoozeTrigger))
    } finally {
      repo.deleteTask(id)
    }
  }

  @Test
  fun changedOrDisabledTaskCannotClaimAStaleAlarm() = runBlocking {
    val scheduled = System.currentTimeMillis() + 60_000
    val task = TaskEntity(title = "Stale alarm regression", scheduledAt = scheduled)
    val id = repo.saveTask(task)
    try {
      assertFalse(repo.claimTaskAlarm(id, scheduled - 60_000, scheduled, scheduled))
      repo.saveTask(task.copy(id = id, alarmEnabled = false))
      assertFalse(repo.claimTaskAlarm(id, scheduled, scheduled, scheduled))
      repo.saveTask(task.copy(id = id, completed = true))
      assertFalse(repo.claimTaskAlarm(id, scheduled, scheduled, scheduled))
      assertNull(repo.getTask(id)?.lastFiredAt)
    } finally {
      repo.deleteTask(id)
    }
  }

  @Test
  fun ringingNotificationUsesSoundlessChannelWhileFallbackCanAlert() {
    val task = TaskEntity(id = 71, title = "Audio owner regression", fullscreen = false)
    val ringing = AlarmRingingService.notification(context, task)
    val manager = context.getSystemService(NotificationManager::class.java)
    assertEquals(Notifications.TASK_RINGING, ringing.channelId)
    val channel = manager.getNotificationChannel(ringing.channelId)
    assertNotNull(channel)
    assertNull(channel.sound)
    assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
    assertTrue(channel.shouldVibrate())
    assertNull(ringing.sound)
    assertNull(ringing.group)
    assertEquals(Notification.GROUP_ALERT_ALL, ringing.groupAlertBehavior)
    assertTrue(ringing.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)

    val fallback = AlarmRingingService.notification(context, task, serviceOwnsAudio = false)
    assertEquals(Notifications.TASK, fallback.channelId)
    assertNotNull(manager.getNotificationChannel(fallback.channelId).sound)
    assertNull(fallback.group)
    assertEquals(Notification.GROUP_ALERT_ALL, fallback.groupAlertBehavior)
    assertEquals(0, fallback.flags and Notification.FLAG_ONLY_ALERT_ONCE)
  }
}
