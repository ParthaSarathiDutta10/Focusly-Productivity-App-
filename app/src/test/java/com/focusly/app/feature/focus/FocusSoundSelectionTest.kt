package com.focusly.app.feature.focus

import com.focusly.app.core.audio.SoundCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FocusSoundSelectionTest {
  @Test
  fun savedLegacyChoiceKeepsItsRecordingOutsideThePicker() {
    val sound = findFocusSound("white_noise")
    assertEquals("white_noise", sound.id)
    assertEquals("white_noise", sound.audioId)
    assertEquals(SoundCatalog.find("white_noise")?.resourceId, sound.spec?.resourceId)
    assertFalse(FocusSounds.any { it.id == "white_noise" })
  }

  @Test
  fun savedSnowWalkAliasStillPlaysItsUnderlyingRain() {
    val sound = findFocusSound("snow_walk")
    assertEquals("snow_walk", sound.id)
    assertEquals("rain_light", sound.audioId)
    assertEquals(SoundCatalog.find("rain_light")?.resourceId, sound.spec?.resourceId)
  }

  @Test
  fun unknownSavedChoiceFallsBackToSilence() {
    val sound = findFocusSound("unavailable-recording")
    assertEquals("none", sound.id)
    assertNull(sound.spec)
  }
}
