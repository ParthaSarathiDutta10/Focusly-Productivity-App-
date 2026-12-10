package com.focusly.app

import android.Manifest
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.feature.focus.*
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FullscreenTimerTest {
  @get:Rule val ui = createAndroidComposeRule<MainActivity>()
  private val deps by lazy {
    EntryPointAccessors.fromApplication(
      ApplicationProvider.getApplicationContext<Context>(),
      TestDependencies::class.java,
    )
  }

  @Before
  fun reset() {
    if (Build.VERSION.SDK_INT >= 33)
      androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        .uiAutomation
        .grantRuntimePermission(ui.activity.packageName, Manifest.permission.POST_NOTIFICATIONS)
    runBlocking(Dispatchers.IO) {
      deps.focus().reset()
      deps.focus().choosePhase(FocusPhase.WORK)
      deps.focus().saveSettings(FocusSettings())
    }
  }

  @After
  fun stop() {
    runBlocking(Dispatchers.IO) { deps.focus().reset() }
  }

  @Test
  fun landscapeFullscreenSharesTimerAndRestoresNavigation() {
    ui.onNodeWithTag("nav-focus").performClick()
    val idle = deps.focus().snapshot.value
    ui.onNodeWithTag("focus-fullscreen-open").performScrollTo().performClick()
    ui.waitUntil(5000) {
      ui.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }
    ui.onNodeWithTag("focus-fullscreen-time").assertIsDisplayed()
    ui.onNodeWithTag("focus-fullscreen-exit").assertIsDisplayed()
    ui.onNodeWithTag("nav-home").assertDoesNotExist()
    Assert.assertEquals(
      "Entering fullscreen must preserve the interval",
      idle,
      deps.focus().snapshot.value,
    )

    ui.onNodeWithTag("focus-fullscreen-toggle").performClick()
    ui.waitUntil(5000) { deps.focus().snapshot.value.status == FocusStatus.RUNNING }
    val token = deps.focus().snapshot.value.token
    ui.onNodeWithText("+5 min").performClick()
    ui.waitUntil(5000) { deps.focus().snapshot.value.plannedDurationMillis == 30 * 60_000L }
    ui.onNodeWithTag("focus-fullscreen-toggle").performClick()
    ui.waitUntil(5000) { deps.focus().snapshot.value.status == FocusStatus.PAUSED }
    Assert.assertEquals(token, deps.focus().snapshot.value.token)
    val paused = deps.focus().snapshot.value

    val dir = File(ui.activity.filesDir, "qa").apply { mkdirs() }
    File(dir, "06-focus-fullscreen.png").outputStream().use {
      ui
        .onRoot()
        .captureToImage()
        .asAndroidBitmap()
        .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
    }
    ui.activityRule.scenario.recreate()
    ui.waitForIdle()
    ui.onNodeWithTag("focus-fullscreen-time").assertIsDisplayed()
    Assert.assertEquals(
      "Recreation preserves fullscreen timer state",
      paused,
      deps.focus().snapshot.value,
    )
    ui.onNodeWithTag("focus-fullscreen-exit").performClick()
    ui.waitUntil(5000) {
      ui.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    }
    ui.onNodeWithTag("nav-focus").assertIsDisplayed()
    Assert.assertEquals(
      "Leaving fullscreen must preserve the paused session",
      paused,
      deps.focus().snapshot.value,
    )

    ui.onNodeWithTag("focus-fullscreen-open").performScrollTo().performClick()
    ui.waitUntil(5000) {
      ui.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }
    ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
    ui.waitUntil(5000) {
      ui.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    }
    ui.onNodeWithTag("nav-home").assertIsDisplayed()
    Assert.assertEquals(paused, deps.focus().snapshot.value)
  }
}
