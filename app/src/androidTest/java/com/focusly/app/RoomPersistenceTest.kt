package com.focusly.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.*
import com.focusly.app.data.repository.LocalRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomPersistenceTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val name = "qa-persistence.db"

  @After
  fun cleanup() {
    context.deleteDatabase(name)
  }

  @Test
  fun normalizedMixAndDailyEntrySurviveDatabaseReopen() = runBlocking {
    context.deleteDatabase(name)
    var db = Room.databaseBuilder(context, FocuslyDatabase::class.java, name).build()
    var repo = LocalRepository(db)
    repo.ensureLists()
    val habit =
      repo.saveHabit(HabitEntity(name = "Reading", type = "MEASURABLE", targetValue = 30.0))
    repo.saveEntry(
      HabitEntryEntity(
        habitId = habit,
        localDate = "2026-10-06",
        numericValue = 15.0,
        note = "First record",
      )
    )
    repo.saveEntry(
      HabitEntryEntity(
        habitId = habit,
        localDate = "2026-10-06",
        numericValue = 35.0,
        note = "Updated record",
      )
    )
    val mix =
      repo.saveMix(
        SoundMixEntity(name = "Quiet Rain"),
        listOf(
          SoundMixTrackEntity(mixId = 0, soundId = "rain_light", volume = .75f),
          SoundMixTrackEntity(mixId = 0, soundId = "forest", volume = .3f),
        ),
      )
    repo.saveMix(
      SoundMixEntity(id = mix, name = "Night Rain"),
      listOf(SoundMixTrackEntity(mixId = mix, soundId = "rain_light", volume = .8f)),
    )
    db.close()
    db = Room.databaseBuilder(context, FocuslyDatabase::class.java, name).build()
    repo = LocalRepository(db)
    Assert.assertEquals(1, repo.entries.first().size)
    Assert.assertEquals(35.0, repo.entries.first().single().numericValue!!, .001)
    Assert.assertEquals("Night Rain", repo.mixes.first().single().name)
    Assert.assertEquals(1, repo.mixTracks.first().size)
    Assert.assertEquals(.8f, repo.mixTracks.first().single().volume)
    db.close()
  }
}
