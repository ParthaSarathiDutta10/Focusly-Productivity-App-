package com.focusly.app

import android.app.NotificationManager
import android.content.*
import android.media.AudioManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.alarms.AlarmReceiver
import com.focusly.app.core.alarms.AlarmRingingService
import com.focusly.app.core.database.TaskEntity
import com.focusly.app.feature.focus.*
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SystemIntegrationTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val deps = EntryPointAccessors.fromApplication(context, TestDependencies::class.java)
  private val alarms =
    EntryPointAccessors.fromApplication(context, AlarmTestDependencies::class.java).alarms()
  private var scenario: ActivityScenario<MainActivity>? = null

  private fun waitFor(timeout: Long = 12000, condition: () -> Boolean) {
    val end = System.currentTimeMillis() + timeout
    while (System.currentTimeMillis() < end) {
      if (condition()) return
      Thread.sleep(150)
    }
    Assert.fail("Expected condition within $timeout milliseconds")
  }

  @Before
  fun launch() {
    scenario = ActivityScenario.launch(MainActivity::class.java)
    runBlocking { deps.focus().reset() }
    deps.audio().stopPlayback()
  }

  @After
  fun stop() {
    deps.audio().stopPlayback()
    runBlocking { deps.focus().reset() }
    context.stopService(Intent(context, AlarmRingingService::class.java))
    scenario?.close()
  }

  @Test
  fun actualTaskAlarmFiresAndNotificationCompletePersists() {
    val now = System.currentTimeMillis()
    val task =
      TaskEntity(
        title = "Real alarm verification",
        scheduledAt = now + 2500,
        fullscreen = false,
        snoozeMinutes = 1,
      )
    val id = runBlocking { deps.repo().saveTask(task) }
    runBlocking { alarms.scheduleTask(task.copy(id = id)) }
    context.startActivity(
      Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    waitFor { runBlocking { deps.repo().getTask(id)?.lastFiredAt != null } }
    waitFor {
      context.getSystemService(NotificationManager::class.java).activeNotifications.any {
        it.id == 7001
      }
    }
    context.sendBroadcast(
      Intent(context, AlarmReceiver::class.java)
        .setAction("com.focusly.complete")
        .putExtra("id", id)
    )
    waitFor { runBlocking { deps.repo().getTask(id)?.completed == true } }
    waitFor {
      context.getSystemService(NotificationManager::class.java).activeNotifications.none {
        it.id == 7001
      }
    }
  }

  @Test
  fun fiveDecodedAudioLayersContinueInBackgroundAndTimerStops() {
    listOf("rain_light", "forest", "fire", "stream", "wind").forEach { deps.audio().playSound(it) }
    waitFor { deps.audio().state.value.tracks.size == 5 && deps.audio().state.value.sleepPlaying }
    waitFor { context.getSystemService(AudioManager::class.java).isMusicActive }
    context.startActivity(
      Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    Thread.sleep(1000)
    Assert.assertTrue(deps.audio().state.value.sleepPlaying)
    Assert.assertNull(deps.audio().state.value.error)
    Assert.assertTrue(
      context.getSystemService(NotificationManager::class.java).activeNotifications.any {
        it.id == 3100
      }
    )
    deps.audio().setSleepTimer(600, false)
    waitFor {
      deps.audio().state.value.timerEndAt == null && !deps.audio().state.value.sleepPlaying
    }
    Assert.assertEquals(5, deps.audio().state.value.tracks.size)
  }

  @Test
  fun oneMinuteFocusCompletesWhileAppIsBackgrounded() {
    runBlocking {
      deps
        .focus()
        .saveSettings(FocusSettings(workMinutes = 1, autoStartBreak = false, effectVolume = 0f))
      deps.focus().choosePhase(FocusPhase.WORK)
      deps.focus().toggle()
    }
    val token = deps.focus().snapshot.value.token
    context.startActivity(
      Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    waitFor(75000) {
      runBlocking {
        deps.repo().focusSessions.first().any { it.id == token && it.status == "COMPLETED" }
      } && deps.focus().snapshot.value.phase == FocusPhase.SHORT_BREAK
    }
    Assert.assertEquals(FocusPhase.SHORT_BREAK, deps.focus().snapshot.value.phase)
    Assert.assertEquals(300000L, deps.focus().snapshot.value.pausedRemaining)
  }
}
