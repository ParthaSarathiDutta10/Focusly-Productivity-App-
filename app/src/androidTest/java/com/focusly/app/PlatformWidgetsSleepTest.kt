package com.focusly.app

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.*
import android.widget.TextView
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.focusly.app.core.audio.*
import com.focusly.app.core.database.TaskEntity
import com.focusly.app.feature.widgets.*
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlatformWidgetsSleepTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val widgets = EntryPointAccessors.fromApplication(context, WidgetDependencies::class.java)
  private val deps = EntryPointAccessors.fromApplication(context, TestDependencies::class.java)

  @Test fun actualRemoteViewsReflectCanonicalTasksAndCompletionAction() = runBlocking {
    val oldLock = widgets.settings().snapshot()[booleanPreferencesKey("security_app")] ?: false
    widgets.settings().putBoolean("security_app", false)
    val todayStart=java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    val task = TaskEntity(title="Widget canonical task",scheduledAt=todayStart,isPinned=true,alarmEnabled=false)
    val id = deps.repo().saveTask(task)
    try {
      val views = WidgetUpdates.buildViews(context,WidgetKind.TASKS,4001)
      var displayed=""
      InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val inflated=views.apply(context,null)
        displayed=listOf(R.id.widget_row_1,R.id.widget_row_2,R.id.widget_row_3).joinToString { inflated.findViewById<TextView>(it).text.toString() }
      }
      assertTrue(displayed.contains("Widget canonical task"))
      context.sendBroadcast(Intent(context,WidgetActionReceiver::class.java).setAction("complete_task").putExtra("record",id))
      withTimeout(5000) { while(deps.repo().getTask(id)?.completed != true) delay(50) }
      widgets.settings().putBoolean("security_app", true)
      val locked = WidgetUpdates.buildViews(context,WidgetKind.TASKS,4001)
      InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val inflated=locked.apply(context,null)
        assertTrue(inflated.findViewById<TextView>(R.id.widget_row_1).text.toString().contains("Unlock"))
      }
      deps.repo().saveTask(task.copy(id=id,completed=false))
      context.sendBroadcast(Intent(context,WidgetActionReceiver::class.java).setAction("complete_task").putExtra("record",id))
      delay(250)
      assertFalse(deps.repo().getTask(id)!!.completed)
    } finally { deps.repo().deleteTask(id); widgets.settings().putBoolean("security_app",oldLock) }
  }

  @Test fun backgroundAutoOffStopsPlaybackAndNotificationAndIgnoresStaleReceiver() = runBlocking {
    val scenario = ActivityScenario.launch(MainActivity::class.java)
    val settings=widgets.settings()
    val oldPreferences=settings.snapshot().asMap().mapKeys { it.key.name }
    val audio=deps.audio()
    try {
      audio.awaitReady()
      withContext(Dispatchers.Main) { audio.stopPlayback(); audio.playSound("rain_light") }
      scenario.moveToState(Lifecycle.State.CREATED)
      withTimeout(10_000) {
        audio.state.first { it.sleepPlaying }
        while(context.getSystemService(NotificationManager::class.java).activeNotifications.none { it.id==AudioPlaybackService.NOTIFICATION }) delay(50)
      }
      // Read the published deadline on the same main-thread turn as the update. A short
      // deadline read after dispatching back to the test thread may already have expired.
      val actual=withContext(Dispatchers.Main) {
        audio.setSleepTimer(120_000,false)
        checkNotNull(audio.state.value.timerEndAt)
      }
      suspend fun deliverAndAwait(deadline:Long) {
        val delivered=CompletableDeferred<Unit>()
        context.sendOrderedBroadcast(
          Intent(context,SleepTimerReceiver::class.java).putExtra("deadline",deadline), null,
          object:BroadcastReceiver() {
            override fun onReceive(context:Context,intent:Intent) { delivered.complete(Unit) }
          }, null, 0, null, null)
        withTimeout(10_000) { delivered.await() }
      }
      // An already-expired obsolete message deterministically exercises stale rejection;
      // no 200ms sleep or race with the obsolete timer is needed.
      deliverAndAwait(actual-180_000)
      assertEquals(actual,audio.state.value.timerEndAt)
      assertTrue(audio.state.value.sleepPlaying)
      // Even the matching deadline must not stop playback when delivered early.
      deliverAndAwait(actual)
      assertEquals(actual,audio.state.value.timerEndAt)
      assertTrue(audio.state.value.sleepPlaying)
      // Keep the platform integration check on real time: the background app must stop
      // automatically, and never before the requested duration has elapsed.
      val expiryStarted=withContext(Dispatchers.Main) {
        val started=System.currentTimeMillis()
        audio.setSleepTimer(500,false)
        started
      }
      withTimeout(10_000) { audio.state.first { it.timerEndAt==null && !it.sleepPlaying } }
      assertTrue(System.currentTimeMillis() >= expiryStarted+500)
      assertFalse(audio.state.value.playing)
      withTimeout(5000) {
        while(context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id==AudioPlaybackService.NOTIFICATION }) delay(50)
      }
    } finally {
      withContext(Dispatchers.Main) { audio.stopPlayback() }
      delay(250)
      settings.restoreValues(oldPreferences,replace=true)
      audio.restoreSettingsAfterBackup()
      scenario.close()
    }
  }

  @Test fun presetsCustomCancelAndFadeUsePersistedDeadlines() = runBlocking {
    val scenario=ActivityScenario.launch(MainActivity::class.java)
    val audio=deps.audio(); val settings=widgets.settings(); val original=settings.snapshot().asMap().mapKeys { it.key.name }
    try {
      audio.awaitReady()
      listOf(30L,60L,120L,17L).forEach { minutes ->
        val now=System.currentTimeMillis()
        withContext(Dispatchers.Main) { audio.setSleepTimer(minutes*60_000,false) }
        assertTrue(audio.state.value.timerEndAt!! in now+minutes*60_000..System.currentTimeMillis()+minutes*60_000)
      }
      withContext(Dispatchers.Main) { audio.setSleepTimer(null,false) }
      assertNull(audio.state.value.timerEndAt)
      withContext(Dispatchers.Main) { audio.playSound("rain_light");audio.setSleepTimer(100,true) }
      withTimeout(3000) { while(!audio.state.value.fading) delay(20) }
      withContext(Dispatchers.Main) { audio.fadeOut(120) }
      withTimeout(3000) { while(audio.state.value.sleepPlaying || audio.state.value.fading) delay(20) }
      assertNull(audio.state.value.timerEndAt)
      assertTrue(audio.state.value.tracks.containsKey("rain_light"))
    } finally {
      withContext(Dispatchers.Main) { audio.stopPlayback() };delay(250)
      settings.restoreValues(original,true);audio.restoreSettingsAfterBackup();scenario.close()
    }
  }

  @Test fun savedMediaPlayIntentCannotResumeAfterAppProtectionIsEnabled() = runBlocking {
    val scenario=ActivityScenario.launch(MainActivity::class.java)
    val audio=deps.audio();val settings=widgets.settings();val original=settings.snapshot().asMap().mapKeys { it.key.name }
    val oldPlay=PendingIntent.getForegroundService(context,9901,
      Intent(context,AudioPlaybackService::class.java).setAction(AudioPlaybackService.PLAY),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    try {
      audio.awaitReady()
      withContext(Dispatchers.Main) { audio.stopPlayback();audio.playSound("rain_light");audio.pausePlayback() }
      delay(250)
      settings.putBoolean("security_app",true)
      oldPlay.send()
      InstrumentationRegistry.getInstrumentation().waitForIdleSync()
      delay(500)
      assertFalse(audio.state.value.playing)
      withTimeout(5000) {
        while(context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id==AudioPlaybackService.NOTIFICATION }) delay(50)
      }
      // A gated in-app play remains usable, and a denied external intent must not stop it.
      withContext(Dispatchers.Main) { audio.resumeAll() }
      withTimeout(3000) { while(!audio.state.value.sleepPlaying) delay(20) }
      oldPlay.send();delay(250)
      assertTrue(audio.state.value.sleepPlaying)
    } finally {
      oldPlay.cancel()
      withContext(Dispatchers.Main) { audio.stopPlayback() };delay(250)
      settings.restoreValues(original,true);audio.restoreSettingsAfterBackup();scenario.close()
    }
  }
}
