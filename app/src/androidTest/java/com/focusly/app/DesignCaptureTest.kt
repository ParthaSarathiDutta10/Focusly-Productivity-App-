package com.focusly.app

import android.content.Context
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.*
import com.focusly.app.feature.focus.*
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import java.time.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.runner.RunWith

/** Explicit QA fixtures only. The application never seeds runtime statistics. */
@RunWith(AndroidJUnit4::class)
class DesignCaptureTest {
  @get:Rule val ui = createAndroidComposeRule<MainActivity>()

  @Test
  fun captureFiveReferenceScreensFromRealFixtureData() {
    val deps =
      EntryPointAccessors.fromApplication(
        ApplicationProvider.getApplicationContext<Context>(),
        TestDependencies::class.java,
      )
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    runBlocking(Dispatchers.IO) {
      deps.db().clearAllTables()
      deps.local().ensureLists()
      deps.focus().reset()
      deps.focus().saveSettings(FocusSettings())
      val repo = deps.repo()
      listOf(
          "Submit COCOMO Architecture Report",
          "Review Q4 Design Sprint Deliverables",
          "Pick up organic groceries",
          "Renew server certificates & DNS",
        )
        .forEachIndexed { i, title ->
          repo.saveTask(
            TaskEntity(
              title = title,
              notes =
                if (i == 0)
                  "Extract telemetry weights and cross-reference memory footprints against the baseline."
                else "",
              listId = if (i == 2) 3 else 4,
              scheduledAt = now + (i + 1) * 3600000L,
              alarmEnabled = true,
            )
          )
        }
      repo.saveTask(
        TaskEntity(
          title = "Morning meditation & stretch",
          listId = 3,
          completed = true,
          completedAt = now - 3600000,
        )
      )
      val binary =
        repo.saveHabit(
          HabitEntity(
            name = "Daily Leetcode Problem",
            question = "Did you solve a problem today?",
            startDate = today.minusDays(28).toString(),
            colorArgb = 0xFFCCB9FF,
          )
        )
      val reading =
        repo.saveHabit(
          HabitEntity(
            name = "System Design Reading",
            question = "Designing Data-Intensive Apps",
            type = "MEASURABLE",
            unit = "min",
            targetValue = 45.0,
            colorArgb = 0xFF9FC4FF,
            startDate = today.minusDays(28).toString(),
          )
        )
      val cold =
        repo.saveHabit(
          HabitEntity(
            name = "Cold Shower & Breathing",
            question = "Three mindful rounds",
            startDate = today.minusDays(14).toString(),
            colorArgb = 0xFFCCB9FF,
          )
        )
      val water =
        repo.saveHabit(
          HabitEntity(
            name = "Hydration Tracker",
            question = "Electrolytes & mineral water",
            type = "MEASURABLE",
            unit = "ml",
            targetValue = 3000.0,
            colorArgb = 0xFF9FC4FF,
            startDate = today.minusDays(28).toString(),
          )
        )
      for (n in 0..28) {
        val date = today.minusDays(n.toLong()).toString()
        repo.saveEntry(
          HabitEntryEntity(habitId = binary, localDate = date, booleanValue = n % 9 != 8)
        )
        repo.saveEntry(
          HabitEntryEntity(
            habitId = reading,
            localDate = date,
            numericValue = if (n == 0) 32.0 else (28 + n % 7 * 5).toDouble(),
            note = "One thoughtful chapter",
          )
        )
        repo.saveEntry(
          HabitEntryEntity(
            habitId = water,
            localDate = date,
            numericValue = if (n == 0) 2400.0 else 3000.0,
          )
        )
        if (n in 1..14)
          repo.saveEntry(
            HabitEntryEntity(habitId = cold, localDate = date, booleanValue = n % 5 != 0)
          )
      }
      repeat(3) { n ->
        repo.saveFocusSession(
          FocusSessionEntity(
            type = "WORK",
            plannedDurationMillis = 1500000,
            actualDurationMillis = 1500000,
            startedAt = now - (n + 1) * 1800000,
            completedAt = now - n * 1800000,
            status = "COMPLETED",
          )
        )
      }
      repo.saveMix(
        SoundMixEntity(name = "Rainy Forest"),
        listOf(
          SoundMixTrackEntity(mixId = 0, soundId = "rain_light", volume = .75f),
          SoundMixTrackEntity(mixId = 0, soundId = "wind", volume = .4f),
          SoundMixTrackEntity(mixId = 0, soundId = "thunder", volume = .25f),
        ),
      )
    }
    deps.audio().loadMix(linkedMapOf("rain_light" to .75f, "wind" to .4f, "thunder" to .25f))
    ui.waitUntil(5000) { deps.audio().state.value.tracks.size == 3 }
    ui.waitForIdle()
    fun capture(name: String) {
      ui.waitForIdle()
      val dir = File(ui.activity.filesDir, "qa").apply { mkdirs() }
      File(dir, "$name.png").outputStream().use {
        ui
          .onRoot()
          .captureToImage()
          .asAndroidBitmap()
          .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
      }
    }
    ui.onNodeWithTag("nav-home").performClick()
    capture("01-home")
    ui.onNodeWithTag("nav-tasks").performClick()
    capture("02-tasks")
    ui.onNodeWithTag("nav-habits").performClick()
    capture("03-habits")
    ui.onNodeWithTag("nav-focus").performClick()
    capture("04-focus")
    ui.onNodeWithTag("nav-sounds").performClick()
    capture("05-sounds")
    deps.audio().stopPlayback()
  }
}
