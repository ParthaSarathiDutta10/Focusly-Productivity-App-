package com.focusly.app.core.audio

import com.focusly.app.R
import org.junit.Assert.*
import org.junit.Test

class SoundCatalogTest {
  @Test
  fun importedSectionsHaveTheRequestedOrderAndCounts() {
    assertEquals(
      listOf(
        SoundCategory.RAIN,
        SoundCategory.NATURE,
        SoundCategory.WATER,
        SoundCategory.MEDITATION,
        SoundCategory.CITY,
      ),
      SoundCategory.entries,
    )
    assertEquals(
      linkedMapOf(
        SoundCategory.RAIN to 12,
        SoundCategory.NATURE to 8,
        SoundCategory.WATER to 3,
        SoundCategory.MEDITATION to 7,
        SoundCategory.CITY to 7,
      ),
      SoundCatalog.all.groupingBy { it.category }.eachCount(),
    )
  }

  @Test
  fun everyImportedSoundHasAnIndependentIdentityAndResource() {
    assertEquals(37, SoundCatalog.all.size)
    assertEquals(37, SoundCatalog.all.map { it.id }.toSet().size)
    assertEquals(37, SoundCatalog.all.map { it.resourceId }.toSet().size)
    assertTrue(SoundCatalog.all.all { !it.premium })
    SoundCatalog.all.forEach { assertSame(it, SoundCatalog.find(it.id)) }
  }

  @Test
  fun journeysOnlyUseCurrentRecordingsAndValidMixLevels() {
    val importedIds = SoundCatalog.all.map { it.id }.toSet()
    SoundJourneys.forEach { journey ->
      assertTrue(journey.name, journey.tracks.isNotEmpty())
      assertTrue(journey.name, journey.tracks.size <= 10)
      assertTrue(journey.name, importedIds.containsAll(journey.tracks.keys))
      assertTrue(journey.name, journey.tracks.values.all { it.isFinite() && it in 0f..1f })
    }
  }

  @Test
  fun priorSavedSelectionsResolveWithoutAddingSyntheticSoundsToThePicker() {
    val legacyResources =
      mapOf(
        "rain_roof" to R.raw.rain_roof,
        "rain_window" to R.raw.rain_light,
        "stream" to R.raw.stream,
        "wind" to R.raw.wind,
        "pink_noise" to R.raw.pink_noise,
        "brown_noise" to R.raw.brown_noise,
        "white_noise" to R.raw.white_noise,
        "flute" to R.raw.flute,
        "alpha" to R.raw.alpha,
        "theta" to R.raw.theta,
        "chimes" to R.raw.chimes,
      )
    legacyResources.forEach { (id, resourceId) ->
      assertEquals(id, resourceId, SoundCatalog.find(id)?.resourceId)
      assertFalse(id, SoundCatalog.all.any { it.id == id })
    }
    assertNull(SoundCatalog.find("missing_recording"))
  }

  @Test
  fun completionChimeKeepsTheShortOriginalAssetSeparateFromImportedBowl() {
    assertEquals(R.raw.singing_bowl, SoundCatalog.find("session_chime")?.resourceId)
    assertEquals(R.raw.sound_singing_bowl, SoundCatalog.find("singing_bowl")?.resourceId)
    assertFalse(SoundCatalog.all.any { it.id == "session_chime" })
  }
}
