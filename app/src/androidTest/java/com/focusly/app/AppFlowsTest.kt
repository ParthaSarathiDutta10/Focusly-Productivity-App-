package com.focusly.app

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.*
import com.focusly.app.feature.focus.*
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppFlowsTest {
  @get:Rule val ui = createAndroidComposeRule<MainActivity>()
  private lateinit var deps: TestDependencies

  private fun tasks() = runBlocking(Dispatchers.IO) { deps.repo().tasks.first() }

  private fun habits() = runBlocking(Dispatchers.IO) { deps.repo().habits.first() }

  private fun entries() = runBlocking(Dispatchers.IO) { deps.repo().entries.first() }

  @Before
  fun reset() {
    deps =
      EntryPointAccessors.fromApplication(
        ApplicationProvider.getApplicationContext<Context>(),
        TestDependencies::class.java,
      )
    runBlocking(Dispatchers.IO) {
      deps.db().clearAllTables()
      deps.local().ensureLists()
      deps.focus().reset()
      deps.focus().saveSettings(FocusSettings())
    }
    deps.audio().stopPlayback()
    ui.waitForIdle()
  }

  @Test
  fun taskCreationCompletionAndSearch() {
    ui.onNodeWithTag("nav-tasks").performClick()
    ui.onNodeWithContentDescription("New task").performClick()
    ui.onNodeWithTag("task-title").performTextInput("Read the architecture")
    ui.onNodeWithText("✓ Save Task").performScrollTo().performClick()
    ui.waitUntil(5000) { tasks().any { it.title == "Read the architecture" } }
    ui.onNodeWithText("Read the architecture").assertIsDisplayed()
    ui.onNode(isToggleable()).performClick()
    ui.waitUntil(5000) {
      tasks().any { it.completed } &&
        ui.onAllNodesWithText("Read the architecture").fetchSemanticsNodes().isEmpty()
    }
    ui.onNodeWithContentDescription("Search tasks").performClick()
    ui
      .onNode(hasSetTextAction() and hasText("Search titles and notes"))
      .performTextInput("architecture")
    ui.onNodeWithText("Read the architecture").assertDoesNotExist()
    ui.onNodeWithContentDescription("Close search").performClick()
    ui.onNodeWithText("Completed").performClick()
    ui.onNodeWithText("Read the architecture").assertIsDisplayed()
    ui.onNode(isToggleable()).performClick()
    ui.waitUntil(5000) {
      tasks().none { it.completed } &&
        ui.onAllNodesWithText("Read the architecture").fetchSemanticsNodes().isEmpty()
    }
    ui.onNodeWithText("All").performClick()
    ui.onNodeWithText("Read the architecture").assertIsDisplayed()
  }

  @Test
  fun compactTaskListShowsSevenTasksWithoutScrolling() {
    runBlocking(Dispatchers.IO) {
      (1..7).forEach { number ->
        deps.repo().saveTask(
          TaskEntity(title = "Compact task $number", isPinned = number == 1, alarmEnabled = false)
        )
      }
    }

    ui.onNodeWithTag("nav-tasks").performClick()
    ui.onNodeWithText("All Tasks").assertIsDisplayed()
    ui.onNodeWithContentDescription("New task").assertIsDisplayed()
    (1..7).forEach { number ->
      ui.onNodeWithText("Compact task $number").assertIsDisplayed()
    }
  }

  @Test
  fun scheduledTaskClockCalendarAndAlarmOptions() {
    ui.onNodeWithTag("nav-tasks").performClick()
    ui.onNodeWithContentDescription("New task").performClick()
    ui.onNodeWithTag("task-title").performTextInput("Scheduled review")
    ui.onNodeWithText("◷ Add date, time & alarm").performScrollTo().performClick()
    ui.onNodeWithText("Calendar").performClick()
    ui.onNodeWithText("Set schedule").performClick()
    ui.waitUntil(5000) { ui.onAllNodesWithTag("nav-home").fetchSemanticsNodes().isNotEmpty() }
    ui.onNode(hasText("SNOOZE") and hasClickAction()).performScrollTo().performClick()
    ui.onNodeWithText("10 minutes").performClick()
    ui.onNodeWithText("✓ Save Task with Alarm").performScrollTo().performClick()
    ui.waitUntil(5000) {
      tasks().any {
        it.title == "Scheduled review" &&
          it.scheduledAt != null &&
          it.alarmEnabled &&
          it.snoozeMinutes == 10
      }
    }
  }

  @Test
  fun createYesNoHabitAndLogHistory() {
    ui.onNodeWithTag("nav-habits").performClick()
    ui.onNodeWithContentDescription("Create habit").performClick()
    ui.onNodeWithText("Choose Yes or No").performScrollTo().performClick()
    ui.onNodeWithTag("Habit name").performTextInput("Morning ritual")
    ui.onNodeWithText("Create Habit & Start Day 1").performScrollTo().performClick()
    ui.waitUntil(5000) { habits().any { it.name == "Morning ritual" } }
    ui.onNodeWithText("Tap to complete").performClick()
    ui.onNodeWithText("Success").performClick()
    ui.waitUntil(5000) { entries().any { it.booleanValue == true } }
    ui.onNode(hasText("Morning ritual") and hasClickAction()).performClick()
    ui.onNodeWithText("Overview").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun createMeasurableAndLogNumericNote() {
    ui.onNodeWithTag("nav-habits").performClick()
    ui.onNodeWithContentDescription("Create habit").performClick()
    ui.onNodeWithText("Choose Measurable").performScrollTo().performClick()
    ui.onNodeWithTag("Habit name").performTextInput("Daily reading")
    ui.onNodeWithTag("Daily target").performScrollTo().performTextClearance()
    ui.onNodeWithTag("Daily target").performTextInput("30")
    ui.onNodeWithText("Create Habit & Start Day 1").performScrollTo().performClick()
    ui.waitUntil(5000) { habits().any { it.type == "MEASURABLE" } }
    ui.onNodeWithText("+ Log").performClick()
    ui.onNodeWithTag("Value (min)").performTextInput("35")
    ui.onNodeWithTag("Entry notes (optional)").performTextInput("A focused chapter")
    ui.onNodeWithText("Save").performClick()
    ui.waitUntil(5000) {
      entries().any { it.numericValue == 35.0 && it.note == "A focused chapter" }
    }
  }

  @Test
  fun focusStartPauseSoundAndAppearance() {
    ui.onNodeWithTag("nav-focus").performClick()
    ui.onNodeWithTag("focus-toggle").performScrollTo().performClick()
    ui.waitUntil(5000) { deps.focus().snapshot.value.status == FocusStatus.RUNNING }
    ui.onNodeWithTag("focus-toggle").performClick()
    ui.waitUntil(5000) { deps.focus().snapshot.value.status == FocusStatus.PAUSED }
    ui.onNodeWithText("Config").performScrollTo().performClick()
    ui.onNodeWithText("Timer Settings").assertIsDisplayed()
    ui.onNodeWithTag("focus-settings").performScrollToNode(hasText("Save Timer Settings"))
    ui.onNodeWithText("Save Timer Settings").performClick()
    ui.onAllNodesWithText("Silence").onFirst().performScrollTo().performClick()
    ui.onNodeWithText("Focus Sounds").assertIsDisplayed()
    ui.onNodeWithTag("focus-music").performScrollToNode(hasText("Gentle Rain"))
    ui.onNode(hasText("Gentle Rain") and hasClickAction()).performClick()
    ui.onNodeWithTag("focus-music").performScrollToNode(hasText("Apply to Session"))
    ui.onNodeWithText("Apply to Session").performClick()
    ui.waitUntil(5000) { deps.focus().settings.value.soundId == "rain_light" }
  }

  @Test
  fun simultaneousSoundSlidersRemoveAndSaveMix() {
    ui.onNodeWithTag("nav-sounds").performClick()
    ui.onNodeWithTag("sounds-list").performScrollToNode(hasTestTag("sound-rain_light"))
    ui.onNodeWithTag("sound-rain_light").performClick()
    ui.waitUntil(5000) { deps.audio().state.value.tracks.containsKey("rain_light") }
    ui.onNodeWithTag("sounds-list").performScrollToNode(hasTestTag("sound-rain_medium"))
    ui.onNodeWithTag("sound-rain_medium").performClick()
    ui.waitUntil(5000) { deps.audio().state.value.tracks.size == 2 }
    ui.onNodeWithTag("sounds-list").performScrollToNode(hasTestTag("track-volume-rain_light"))
    ui.onNodeWithTag("track-volume-rain_light").performSemanticsAction(
      androidx.compose.ui.semantics.SemanticsActions.SetProgress
    ) {
      it(.8f)
    }
    ui.waitUntil(5000) { deps.audio().state.value.tracks["rain_light"] == .8f }
    Assert.assertEquals(.5f, deps.audio().state.value.tracks["rain_medium"])
    ui.onNodeWithTag("sounds-list").performScrollToNode(hasContentDescription("Remove Medium Rain"))
    ui.onNodeWithContentDescription("Remove Medium Rain").performClick()
    ui.waitUntil(5000) { deps.audio().state.value.tracks.size == 1 }
    ui.onNodeWithContentDescription("Save current mix").performClick()
    ui.onNode(hasSetTextAction() and hasText("Name")).performTextClearance()
    ui.onNode(hasSetTextAction() and hasText("Name")).performTextInput("Quiet Rain")
    ui.onNodeWithText("Save").performClick()
    ui.waitUntil(5000) {
      runBlocking(Dispatchers.IO) { deps.repo().mixes.first().any { it.name == "Quiet Rain" } }
    }
  }
}
