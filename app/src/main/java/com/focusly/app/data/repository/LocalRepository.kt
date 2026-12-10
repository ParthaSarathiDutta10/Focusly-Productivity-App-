package com.focusly.app.data.repository

import androidx.room.withTransaction
import com.focusly.app.core.database.*
import com.focusly.app.domain.repository.AppRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalRepository @Inject constructor(private val db: FocuslyDatabase) : AppRepository {
  private val dao = db.dao()
  override val lists = dao.lists()
  override val tasks = dao.tasks()
  override val habits = dao.habits()
  override val entries = dao.entries()
  override val focusSessions = dao.focusSessions()
  override val mixes = dao.mixes()
  override val mixTracks = dao.mixTracks()
  override val favorites = dao.favorites()

  suspend fun ensureLists() =
    db.withTransaction {
      if (dao.listCount() == 0)
        listOf("Default", "Family", "Personal", "Work", "Wish list").forEachIndexed { i, name ->
          dao.saveList(TaskListEntity(id = (i + 1).toLong(), name = name, position = i))
        }
    }

  override suspend fun saveTask(task: TaskEntity): Long {
    ensureLists()
    require(task.title.isNotBlank())
    val id = dao.saveTask(task)
    return if (task.id == 0L) id else task.id
  }

  override suspend fun getTask(id: Long) = dao.getTask(id)

  override suspend fun claimTaskAlarm(id: Long, expected: Long, trigger: Long, firedAt: Long) =
    dao.claimTaskAlarm(id, expected, trigger, firedAt.coerceAtLeast(trigger)) == 1

  override suspend fun deleteTask(id: Long) = dao.deleteTask(id)

  override suspend fun saveList(list: TaskListEntity): Long {
    require(list.name.isNotBlank())
    val id = dao.saveList(list)
    return if (list.id == 0L) id else list.id
  }

  override suspend fun deleteList(id: Long, deleteTasks: Boolean) {
    require(id != 1L)
    db.withTransaction {
      if (deleteTasks) dao.deleteTasksInList(id) else dao.moveToDefault(id)
      dao.deleteList(id)
    }
  }

  override suspend fun saveHabit(habit: HabitEntity): Long {
    require(habit.name.isNotBlank())
    val id = dao.saveHabit(habit)
    return if (habit.id == 0L) id else habit.id
  }

  override suspend fun getHabit(id: Long) = dao.getHabit(id)

  override suspend fun deleteHabit(id: Long) = dao.deleteHabit(id)

  override suspend fun saveEntry(entry: HabitEntryEntity) =
    db.withTransaction {
      val existing = dao.entryId(entry.habitId, entry.localDate)
      dao.upsertEntry(entry.copy(id = existing ?: entry.id))
    }

  override suspend fun clearEntry(habitId: Long, date: String) = dao.clearEntry(habitId, date)

  override suspend fun saveFocusSession(session: FocusSessionEntity) = dao.saveFocusSession(session)

  override suspend fun saveMix(mix: SoundMixEntity, tracks: List<SoundMixTrackEntity>): Long =
    db.withTransaction {
      require(mix.name.isNotBlank())
      val result = dao.saveMix(mix)
      val id = if (mix.id == 0L) result else mix.id
      dao.deleteTracks(id)
      dao.saveTracks(
        tracks
          .distinctBy { it.soundId }
          .map { it.copy(id = 0, mixId = id, volume = it.volume.coerceIn(0f, 1f)) }
      )
      id
    }

  override suspend fun deleteMix(id: Long) = dao.deleteMix(id)

  override suspend fun setFavorite(soundId: String, favorite: Boolean) {
    if (favorite) dao.addFavorite(FavoriteSoundEntity(soundId)) else dao.deleteFavorite(soundId)
  }
}
