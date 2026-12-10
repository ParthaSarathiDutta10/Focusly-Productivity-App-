package com.focusly.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.designsystem.FocuslyTheme
import com.focusly.app.feature.todo.SchedulePicker
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SchedulePickerLayoutTest {
  @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
  private lateinit var previousLocale: Locale

  @Before
  fun usePredictableWeekdays() {
    previousLocale = Locale.getDefault()
    Locale.setDefault(Locale.US)
  }

  @After
  fun restoreLocale() {
    Locale.setDefault(previousLocale)
  }

  @Test fun calendarFitsNarrowPortrait() = verifyCalendar(fontScale = 1f)

  @Test fun calendarFitsNarrowPortraitWithLargeText() = verifyCalendar(fontScale = 1.5f)

  private fun verifyCalendar(fontScale: Float) {
    val initial =
      LocalDate.of(2026, 10, 8)
        .atTime(9, 30)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
    var saved: Long? = null
    ui.setContent {
      val density = LocalDensity.current
      CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
        FocuslyTheme {
          SchedulePicker(initial, {}, modifier = Modifier.width(320.dp)) { saved = it }
        }
      }
    }
    ui.onNodeWithText("Calendar").performClick()
    ui.onNodeWithText("Set schedule").assertIsDisplayed()
    ui.onNodeWithText("Cancel").assertIsDisplayed()
    val dialog = ui.onNodeWithTag("schedule-dialog").fetchSemanticsNode().boundsInRoot
    val weekdays =
      (1..7).map { weekday ->
        ui
          .onNodeWithTag("schedule-weekday-$weekday")
          .assertIsDisplayed()
          .fetchSemanticsNode()
          .boundsInRoot
      }
    weekdays.forEach { bounds ->
      Assert.assertTrue(
        "Every weekday fits inside the dialog",
        bounds.left >= dialog.left && bounds.right <= dialog.right,
      )
      Assert.assertEquals(
        "All seven weekday columns have their full width",
        weekdays.first().width,
        bounds.width,
        1f,
      )
    }
    // October 4–10 is a complete Sunday-to-Saturday week. Check both ends and every column.
    for (day in 4..10) {
      val bounds =
        ui
          .onNodeWithTag("schedule-day-2026-10-${day.toString().padStart(2, '0')}")
          .performScrollTo()
          .assertIsDisplayed()
          .fetchSemanticsNode()
          .boundsInRoot
      Assert.assertTrue(
        "Every date column fits inside the dialog",
        bounds.left >= dialog.left && bounds.right <= dialog.right,
      )
      Assert.assertEquals(
        "A date column must not be clipped",
        weekdays.first().width,
        bounds.width,
        1f,
      )
    }
    ui.onNodeWithTag("schedule-day-2026-10-10").performClick().assertIsSelected()
    capture("calendar-320-font-${(fontScale * 100).toInt()}")
    ui.onNodeWithText("Clock").performClick()
    ui.onNodeWithText("Enter time").performScrollTo().performClick()
    ui.onNodeWithText("Use clock").assertIsDisplayed()
    ui.onNodeWithText("Set schedule").performClick()
    Assert.assertEquals(
      LocalDate.of(2026, 10, 10)
        .atTime(9, 30)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli(),
      saved,
    )
  }

  private fun capture(name: String) {
    val dir = File(ui.activity.filesDir, "qa").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use {
      ui
        .onNodeWithTag("schedule-dialog")
        .captureToImage()
        .asAndroidBitmap()
        .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
    }
  }
}
