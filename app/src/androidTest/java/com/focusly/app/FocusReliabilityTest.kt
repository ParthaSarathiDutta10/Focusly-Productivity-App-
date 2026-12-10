package com.focusly.app

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.TaskEntity
import com.focusly.app.feature.focus.FocusPhase
import com.focusly.app.feature.focus.FocusSettings
import com.focusly.app.feature.focus.FocusStatus
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Fast regressions against the real controller, Room, DataStore, and audio engine. */
@RunWith(AndroidJUnit4::class)
class FocusReliabilityTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val deps = EntryPointAccessors.fromApplication(context, TestDependencies::class.java)
  private var scenario: ActivityScenario<MainActivity>? = null

  @Before
  fun launchCleanSession() {
    scenario = ActivityScenario.launch(MainActivity::class.java)
    runBlocking(Dispatchers.IO) {
      deps.focus().reset()
      deps.focus().choosePhase(FocusPhase.WORK)
      deps
        .focus()
        .saveSettings(
          FocusSettings(autoStartBreak = false, effectVolume = 0f, vibrateOnComplete = false)
        )
      deps.focus().reset()
      deps.db().clearAllTables()
      deps.local().ensureLists()
    }
    deps.audio().stopPlayback()
    waitFor { !deps.audio().state.value.playing && deps.audio().state.value.tracks.isEmpty() }
  }

  @After
  fun stopAndClean() {
    try {
      runBlocking(Dispatchers.IO) {
        deps.focus().reset()
        deps.focus().choosePhase(FocusPhase.WORK)
        deps.focus().saveSettings(FocusSettings())
        deps.focus().reset()
        deps.db().clearAllTables()
        deps.local().ensureLists()
      }
      deps.audio().stopPlayback()
      waitFor { !deps.audio().state.value.playing }
    } finally {
      scenario?.close()
    }
  }

  @Test
  fun idleExtensionSurvivesSoundThemeAndObjectiveChanges() {
    val controller = deps.focus()
    runBlocking(Dispatchers.IO) { controller.addFiveMinutes() }
    val extended = controller.snapshot.value
    assertEquals(FocusStatus.IDLE, extended.status)
    assertEquals(0L, extended.startedAt)
    assertEquals(30 * 60_000L, extended.pausedRemaining)
    assertEquals(30 * 60_000L, extended.plannedDurationMillis)

    runBlocking(Dispatchers.IO) {
      controller.saveSettings(
        controller.settings.value.copy(soundId = "rain_light", ambientVolume = .4f)
      )
    }
    assertEquals(
      "Sound selection must preserve the idle extension",
      extended,
      controller.snapshot.value,
    )

    runBlocking(Dispatchers.IO) {
      controller.saveSettings(controller.settings.value.copy(themeId = "ring"))
    }
    assertEquals("Appearance must preserve the idle extension", extended, controller.snapshot.value)

    val taskId =
      runBlocking(Dispatchers.IO) {
        deps
          .repo()
          .saveTask(TaskEntity(title = "Focused reliability objective", alarmEnabled = false))
      }
    runBlocking(Dispatchers.IO) {
      controller.saveSettings(controller.settings.value.copy(objectiveTaskId = taskId))
    }
    assertEquals(
      "Objective selection must preserve the idle extension",
      extended,
      controller.snapshot.value,
    )
    assertEquals(taskId, controller.settings.value.objectiveTaskId)
    assertEquals("rain_light", controller.settings.value.soundId)
    assertEquals("ring", controller.settings.value.themeId)
    assertFalse(
      "An idle selection must not start focus audio",
      deps.audio().state.value.focusPlaying,
    )

    // An actual interval edit is still expected to replace the idle countdown.
    runBlocking(Dispatchers.IO) {
      controller.saveSettings(controller.settings.value.copy(workMinutes = 40))
    }
    assertEquals(40 * 60_000L, controller.snapshot.value.pausedRemaining)
    assertEquals(40 * 60_000L, controller.snapshot.value.plannedDurationMillis)
  }

  @Test
  fun earlyAndStaleCompletionCannotFinishAnExtendedActiveSession() {
    val controller = deps.focus()
    runBlocking(Dispatchers.IO) {
      controller.toggle()
      controller.addFiveMinutes()
    }
    val active = controller.snapshot.value
    assertEquals(FocusStatus.RUNNING, active.status)
    assertEquals(30 * 60_000L, active.plannedDurationMillis)
    assertTrue(active.targetEndTime > System.currentTimeMillis() + 29 * 60_000L)

    runBlocking(Dispatchers.IO) { controller.complete(active.token, restoreAudio = false) }
    assertEquals(
      "An early deadline callback must keep the timer active",
      active,
      controller.snapshot.value,
    )

    runBlocking(Dispatchers.IO) { controller.complete(active.token - 1, restoreAudio = false) }
    assertEquals(
      "A stale token must not affect the current session",
      active,
      controller.snapshot.value,
    )
    assertTrue(
      runBlocking(Dispatchers.IO) {
        deps.repo().focusSessions.first().none { it.id == active.token }
      }
    )
    assertFalse(deps.audio().state.value.focusPlaying)
  }

  private fun waitFor(timeoutMillis: Long = 5000, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
      if (condition()) return
      Thread.sleep(50)
    }
    fail("Expected condition within $timeoutMillis milliseconds")
  }
}
