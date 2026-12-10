package com.focusly.app.domain.repository

import com.focusly.app.core.database.*
import kotlinx.coroutines.flow.Flow

interface AppRepository {
  val lists: Flow<List<TaskListEntity>>
  val tasks: Flow<List<TaskEntity>>
  val habits: Flow<List<HabitEntity>>
  val entries: Flow<List<HabitEntryEntity>>
  val focusSessions: Flow<List<FocusSessionEntity>>
  val mixes: Flow<List<SoundMixEntity>>
  val mixTracks: Flow<List<SoundMixTrackEntity>>
  val favorites: Flow<List<FavoriteSoundEntity>>

  suspend fun saveTask(task: TaskEntity): Long

  suspend fun getTask(id: Long): TaskEntity?

  suspend fun claimTaskAlarm(id: Long, expected: Long, trigger: Long, firedAt: Long): Boolean

  suspend fun deleteTask(id: Long)

  suspend fun saveList(list: TaskListEntity): Long

  suspend fun deleteList(id: Long, deleteTasks: Boolean)

  suspend fun saveHabit(habit: HabitEntity): Long

  suspend fun getHabit(id: Long): HabitEntity?

  suspend fun deleteHabit(id: Long)

  suspend fun saveEntry(entry: HabitEntryEntity)

  suspend fun clearEntry(habitId: Long, date: String)

  suspend fun saveFocusSession(session: FocusSessionEntity)

  suspend fun saveMix(mix: SoundMixEntity, tracks: List<SoundMixTrackEntity>): Long

  suspend fun deleteMix(id: Long)

  suspend fun setFavorite(soundId: String, favorite: Boolean)
}
