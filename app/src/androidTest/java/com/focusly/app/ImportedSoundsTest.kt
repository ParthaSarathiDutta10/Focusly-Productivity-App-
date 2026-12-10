package com.focusly.app

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.audio.SoundCatalog
import com.focusly.app.core.audio.SoundCategory
import com.focusly.app.core.audio.SoundSpec
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImportedSoundsTest {
  @get:Rule val ui = createAndroidComposeRule<MainActivity>()
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private lateinit var deps: TestDependencies
  private var wasFavorite = false

  @Before
  fun stopPlayback() {
    deps = EntryPointAccessors.fromApplication(context, TestDependencies::class.java)
    wasFavorite =
      runBlocking(Dispatchers.IO) {
        deps.repo().favorites.first().any { it.soundId == "meditation_deep" }
      }
    runBlocking(Dispatchers.IO) { deps.repo().setFavorite("meditation_deep", false) }
    deps.audio().stopPlayback()
    ui.waitUntil(5000) {
      !deps.audio().state.value.playing && deps.audio().state.value.tracks.isEmpty()
    }
  }

  @After
  fun restorePlaybackAndFavorite() {
    deps.audio().stopPlayback()
    runBlocking(Dispatchers.IO) { deps.repo().setFavorite("meditation_deep", wasFavorite) }
    ui.waitUntil(5000) { !deps.audio().state.value.playing }
  }

  @Test
  fun everyImportedRecordingProducesPcmOnTheAndroidDecoder() {
    Assert.assertEquals(37, SoundCatalog.all.size)
    Assert.assertEquals(
      "Every visible sound must use its own supplied recording",
      SoundCatalog.all.size,
      SoundCatalog.all.map { it.resourceId }.distinct().size,
    )
    SoundCatalog.all.forEach { sound ->
      Assert.assertTrue("${sound.name} must decode to PCM audio", decodedPcmBytes(sound) > 0)
    }
  }

  @Test
  fun previouslySavedFavoritesRemainAvailable() {
    val wasSaved =
      runBlocking(Dispatchers.IO) {
        deps.repo().favorites.first().any { it.soundId == "white_noise" }
      }
    try {
      runBlocking(Dispatchers.IO) { deps.repo().setFavorite("white_noise", true) }
      ui.onNodeWithTag("nav-sounds").performClick()
      ui.onNodeWithText("Favorites").performClick()
      ui.onNodeWithTag("sounds-list").performScrollToNode(hasTestTag("sound-white_noise"))
      ui.onNodeWithTag("sound-white_noise").assertIsDisplayed()
      ui.onNodeWithText("White Noise").assertIsDisplayed()
    } finally {
      runBlocking(Dispatchers.IO) { deps.repo().setFavorite("white_noise", wasSaved) }
    }
  }

  @Test
  fun groupedCatalogSearchFavoriteAndRealPlayback() {
    ui.onNodeWithTag("nav-sounds").performClick()
    SoundCategory.entries.forEach { category ->
      val tag = "sound-category-${category.name.lowercase()}"
      ui.onNodeWithTag("sounds-list").performScrollToNode(hasTestTag(tag))
      ui.onNodeWithTag(tag).assertIsDisplayed()
      capture("category-${category.name.lowercase()}")
    }

    ui.onNodeWithTag("sounds-list").performScrollToNode(hasTestTag("sound-search"))
    ui.onNodeWithTag("sound-search").performTextInput("Deep Meditation")
    ui.waitUntil(5000) { ui.onAllNodesWithText("1 sounds").fetchSemanticsNodes().isNotEmpty() }
    ui.runOnUiThread {
      context.getSystemService(InputMethodManager::class.java)
        .hideSoftInputFromWindow(ui.activity.window.decorView.windowToken, 0)
    }
    ui.waitForIdle()
    ui
      .onNodeWithTag("sounds-list")
      .performScrollToNode(hasContentDescription("Favorite Deep Meditation"))
    ui.onNodeWithTag("sound-meditation_deep").assertIsDisplayed().assert(hasText("Deep Meditation"))
    ui.onNodeWithTag("sound-meditation_ambient").assertDoesNotExist()
    ui.onNodeWithTag("sound-rain_light").assertDoesNotExist()
    ui.onNodeWithText("for mediatation2").assertDoesNotExist()
    capture("deep-meditation-search")

    ui.onNodeWithContentDescription("Favorite Deep Meditation").performClick()
    ui.waitUntil(5000) {
      runBlocking(Dispatchers.IO) {
        deps.repo().favorites.first().any { it.soundId == "meditation_deep" }
      }
    }
    ui.onNodeWithTag("sound-meditation_deep").performClick()
    ui.waitUntil(10000) {
      deps.audio().state.value.tracks.containsKey("meditation_deep") &&
        deps.audio().state.value.sleepPlaying &&
        context.getSystemService(AudioManager::class.java).isMusicActive
    }
    // Wait for asynchronous player errors, rather than accepting the optimistic UI state alone.
    Thread.sleep(500)
    Assert.assertNull(deps.audio().state.value.error)
    Assert.assertTrue(context.getSystemService(AudioManager::class.java).isMusicActive)

    ui.onNodeWithContentDescription("Pause all sleep sounds").performClick()
    ui.waitUntil(5000) { !deps.audio().state.value.sleepPlaying }
    ui.onNodeWithContentDescription("Resume all sleep sounds").performClick()
    ui.waitUntil(5000) {
      deps.audio().state.value.sleepPlaying &&
        context.getSystemService(AudioManager::class.java).isMusicActive
    }
  }

  /** Extract and decode actual compressed samples; resource existence alone is insufficient. */
  private fun decodedPcmBytes(sound: SoundSpec): Int {
    val extractor = MediaExtractor()
    var decoder: MediaCodec? = null
    var started = false
    try {
      val raw =
        context.resources.openRawResourceFd(sound.resourceId)
          ?: throw AssertionError("${sound.name} is not bundled as a directly readable resource")
      raw.use { resource ->
        extractor.setDataSource(resource.fileDescriptor, resource.startOffset, resource.length)
      }
      val track =
        (0 until extractor.trackCount).firstOrNull { index ->
          extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") ==
            true
        } ?: throw AssertionError("${sound.name} has no readable audio track")
      extractor.selectTrack(track)
      val format = extractor.getTrackFormat(track)
      val mime = format.getString(MediaFormat.KEY_MIME)!!
      val codec = MediaCodec.createDecoderByType(mime)
      decoder = codec
      codec.configure(format, null, null, 0)
      codec.start()
      started = true
      val info = MediaCodec.BufferInfo()
      var inputEnded = false
      val deadline = SystemClock.elapsedRealtime() + 10000L
      while (SystemClock.elapsedRealtime() < deadline) {
        if (!inputEnded) {
          val inputIndex = codec.dequeueInputBuffer(10000)
          if (inputIndex >= 0) {
            val input = codec.getInputBuffer(inputIndex)!!
            input.clear()
            val bytes = extractor.readSampleData(input, 0)
            if (bytes < 0) {
              codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
              inputEnded = true
            } else {
              codec.queueInputBuffer(inputIndex, 0, bytes, extractor.sampleTime, 0)
              extractor.advance()
            }
          }
        }
        val outputIndex = codec.dequeueOutputBuffer(info, 10000)
        if (outputIndex >= 0) {
          val decodedBytes = info.size
          val ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
          if (decodedBytes > 0) {
            val outputFormat = codec.outputFormat
            Assert.assertEquals(
              "${sound.name} must produce raw audio",
              "audio/raw",
              outputFormat.getString(MediaFormat.KEY_MIME),
            )
            Assert.assertTrue(outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) > 0)
            Assert.assertTrue(outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) > 0)
          }
          codec.releaseOutputBuffer(outputIndex, false)
          if (decodedBytes > 0) return decodedBytes
          if (ended) break
        }
      }
      throw AssertionError("${sound.name} produced no decoded audio within 10 seconds")
    } catch (error: Exception) {
      throw AssertionError("Cannot decode supplied recording for ${sound.name}", error)
    } finally {
      if (started) decoder?.stop()
      decoder?.release()
      extractor.release()
    }
  }

  private fun capture(name: String) {
    ui.waitForIdle()
    val directory = File(ui.activity.filesDir, "qa-sounds").apply { mkdirs() }
    File(directory, "$name.png").outputStream().use { output ->
      ui
        .onRoot()
        .captureToImage()
        .asAndroidBitmap()
        .compress(Bitmap.CompressFormat.PNG, 100, output)
    }
  }
}
