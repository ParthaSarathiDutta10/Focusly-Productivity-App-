package com.focusly.app.core.audio

import org.junit.Assert.*
import org.junit.Test

class SoundMathTest {
  @Test
  fun timerUsesDeadlineAcrossBackgroundDelays() {
    assertEquals(45_000L, SoundMath.remainingMillis(100_000L, 55_000L))
    assertEquals(0L, SoundMath.remainingMillis(100_000L, 180_000L))
    assertEquals(0L, SoundMath.remainingMillis(null, 55_000L))
  }

  @Test
  fun fadeClampsAtEndpoints() {
    assertEquals(1f, SoundMath.fadeMultiplier(-100L, 30_000L), .001f)
    assertEquals(.5f, SoundMath.fadeMultiplier(15_000L, 30_000L), .001f)
    assertEquals(0f, SoundMath.fadeMultiplier(45_000L, 30_000L), .001f)
    assertEquals(0f, SoundMath.fadeMultiplier(0L, 0L), .001f)
  }

  @Test
  fun mixRestorationPreservesIndependentLevelsAndRejectsMalformedData() {
    val tracks = linkedMapOf("rain_light" to .75f, "forest" to .4f, "fire" to .25f)
    assertEquals(tracks, SoundMath.decode(SoundMath.encode(tracks)))
    assertEquals(
      mapOf("rain_light" to 1f, "forest" to 0f),
      SoundMath.decode("rain_light:3|broken|forest:-2|:0.5|fire:bad"),
    )
  }

  @Test
  fun restoredMixNeverExceedsTenLayers() {
    val saved = (1..14).joinToString("|") { "sound$it:0.5" }
    assertEquals(10, SoundMath.decode(saved).size)
    assertEquals(.5f, SoundMath.volume(Float.NaN), .001f)
  }
}
