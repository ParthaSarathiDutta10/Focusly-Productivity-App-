package com.focusly.app.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface FocuslyDao {
  @Query("SELECT * FROM task_lists ORDER BY position,id") fun lists(): Flow<List<TaskListEntity>>

  @Query("SELECT * FROM tasks ORDER BY completed,isPinned DESC,scheduledAt,createdAt DESC")
  fun tasks(): Flow<List<TaskEntity>>

  @Query("SELECT * FROM habits ORDER BY archived,createdAt") fun habits(): Flow<List<HabitEntity>>

  @Query("SELECT * FROM habit_entries ORDER BY localDate")
  fun entries(): Flow<List<HabitEntryEntity>>

  @Query("SELECT * FROM focus_sessions ORDER BY completedAt DESC")
  fun focusSessions(): Flow<List<FocusSessionEntity>>

  @Query("SELECT * FROM sound_mixes ORDER BY updatedAt DESC")
  fun mixes(): Flow<List<SoundMixEntity>>

  @Query("SELECT * FROM sound_mix_tracks") fun mixTracks(): Flow<List<SoundMixTrackEntity>>

  @Query("SELECT * FROM favorite_sounds") fun favorites(): Flow<List<FavoriteSoundEntity>>

  @Query("SELECT COUNT(*) AS total, COALESCE(SUM(CASE WHEN completed=0 THEN 1 ELSE 0 END),0) AS active, COALESCE(SUM(CASE WHEN completed=1 AND completedAt>=:start AND completedAt<:end THEN 1 ELSE 0 END),0) AS doneToday, COALESCE(SUM(CASE WHEN completed=0 AND scheduledAt>=:start AND scheduledAt<:end THEN 1 ELSE 0 END),0) AS dueToday FROM tasks")
  fun taskPulse(start: Long, end: Long): Flow<TaskPulse>

  @Query("SELECT COALESCE(SUM(actualDurationMillis),0) AS millis, COALESCE(SUM(CASE WHEN status='COMPLETED' THEN 1 ELSE 0 END),0) AS completed FROM focus_sessions WHERE type='WORK' AND completedAt>=:start AND completedAt<:end")
  fun focusPulse(start: Long, end: Long): Flow<FocusPulse>

  @Query("SELECT * FROM habit_entries WHERE localDate BETWEEN :from AND :to ORDER BY localDate")
  fun entriesBetween(from: String, to: String): Flow<List<HabitEntryEntity>>

  @Query("SELECT * FROM focus_sessions WHERE completedAt>=:start AND completedAt<:end ORDER BY completedAt DESC LIMIT :limit")
  fun sessionsBetween(start: Long, end: Long, limit: Int=20000): Flow<List<FocusSessionEntity>>
  @Query("SELECT * FROM focus_sessions WHERE completedAt>=:start AND completedAt<:end ORDER BY completedAt DESC,id DESC LIMIT :limit OFFSET :offset")
  fun sessionPage(start: Long, end: Long, limit: Int = 100, offset: Int = 0): Flow<List<FocusSessionEntity>>
  @Query("SELECT COUNT(*) FROM focus_sessions WHERE completedAt>=:start AND completedAt<:end")
  fun sessionCount(start: Long, end: Long): Flow<Int>
  @Query("SELECT * FROM focus_sessions WHERE startedAt>=:start AND startedAt<:end ORDER BY startedAt,id LIMIT :limit")
  fun sessionsStartingBetween(start: Long, end: Long, limit: Int = 5000): Flow<List<FocusSessionEntity>>
  @Query("SELECT date(completedAt/1000,'unixepoch','localtime') AS date,COUNT(*) AS completed FROM tasks WHERE completed=1 AND completedAt>=:start AND completedAt<:end GROUP BY date ORDER BY date")
  fun completedTaskDays(start: Long, end: Long): Flow<List<CompletedTaskDay>>
  @Query("SELECT * FROM habit_entries WHERE localDate<=:through ORDER BY habitId,localDate")
  fun entriesThrough(through: String): Flow<List<HabitEntryEntity>>

  @Query("SELECT * FROM tasks WHERE (scheduledAt>=:start AND scheduledAt<:end) OR (completedAt>=:start AND completedAt<:end) ORDER BY isPinned DESC,scheduledAt,id LIMIT :limit")
  fun tasksBetween(start: Long, end: Long, limit: Int=5000): Flow<List<TaskEntity>>

  @Query("SELECT * FROM tasks WHERE scheduledAt>=:start AND scheduledAt<:end ORDER BY completed,isPinned DESC,scheduledAt,id LIMIT :limit")
  fun scheduledTasksBetween(start:Long,end:Long,limit:Int=10):Flow<List<TaskEntity>>

  @Query("SELECT * FROM tasks WHERE completed=0 AND scheduledAt IS NULL ORDER BY isPinned DESC,createdAt DESC LIMIT :limit")
  fun unscheduledTasks(limit: Int=100): Flow<List<TaskEntity>>

  @Query("SELECT (SELECT COUNT(*) FROM notes WHERE isArchived=0) AS notes, (SELECT COUNT(*) FROM journal_entries) AS journals, (SELECT COUNT(*) FROM bookmarks WHERE isArchived=0) AS bookmarks, (SELECT COUNT(*) FROM bookmarks WHERE isArchived=0 AND isRead=0) AS unread, (SELECT COUNT(*) FROM goals WHERE isCompleted=0) AS goals")
  fun toolPulse(): Flow<ToolPulse>

  @Query("SELECT COALESCE(SUM(actualDurationMillis),0) AS millis, COALESCE(SUM(CASE WHEN status='COMPLETED' THEN 1 ELSE 0 END),0) AS completed, COALESCE(SUM(CASE WHEN status='INTERRUPTED' THEN 1 ELSE 0 END),0) AS interrupted, COALESCE(SUM(CASE WHEN status='COMPLETED' THEN actualDurationMillis ELSE 0 END),0) AS completedMillis FROM focus_sessions WHERE type='WORK' AND completedAt>=:start AND completedAt<:end")
  fun focusSummary(start:Long,end:Long):Flow<FocusSummary>
  @Query("SELECT date(completedAt/1000,'unixepoch','localtime') AS date,SUM(actualDurationMillis) AS millis,SUM(CASE WHEN status='COMPLETED' THEN 1 ELSE 0 END) AS completed FROM focus_sessions WHERE type='WORK' AND completedAt>=:start AND completedAt<:end GROUP BY date ORDER BY date")
  fun focusDays(start:Long,end:Long):Flow<List<FocusDay>>
  @Query("SELECT (SELECT COUNT(*) FROM tasks WHERE createdAt>=:start AND createdAt<:end) AS created,(SELECT COUNT(*) FROM tasks WHERE completed=1 AND completedAt>=:start AND completedAt<:end) AS completed")
  fun reviewTaskCounts(start:Long,end:Long):Flow<ReviewTaskCounts>

  @Upsert suspend fun saveTask(task: TaskEntity): Long

  @Query("SELECT * FROM tasks WHERE id=:id") suspend fun getTask(id: Long): TaskEntity?

  // Claim a delivered occurrence atomically so concurrent receiver instances cannot ring it twice.
  @Query(
    """UPDATE tasks SET lastFiredAt=:firedAt
       WHERE id=:id AND scheduledAt=:expected AND completed=0 AND alarmEnabled=1
       AND (lastFiredAt IS NULL OR lastFiredAt < :trigger)"""
  )
  suspend fun claimTaskAlarm(id: Long, expected: Long, trigger: Long, firedAt: Long): Int

  @Query("DELETE FROM tasks WHERE id=:id") suspend fun deleteTask(id: Long)

  @Upsert suspend fun saveList(list: TaskListEntity): Long

  @Query("DELETE FROM task_lists WHERE id=:id") suspend fun deleteList(id: Long)

  @Query("DELETE FROM tasks WHERE listId=:id") suspend fun deleteTasksInList(id: Long)

  @Query("UPDATE tasks SET listId=1 WHERE listId=:id") suspend fun moveToDefault(id: Long)

  @Query("SELECT COUNT(*) FROM task_lists") suspend fun listCount(): Int

  @Upsert suspend fun saveHabit(habit: HabitEntity): Long

  @Query("SELECT * FROM habits WHERE id=:id") suspend fun getHabit(id: Long): HabitEntity?

  @Query("DELETE FROM habits WHERE id=:id") suspend fun deleteHabit(id: Long)

  @Query("SELECT id FROM habit_entries WHERE habitId=:habitId AND localDate=:date LIMIT 1")
  suspend fun entryId(habitId: Long, date: String): Long?

  @Upsert suspend fun upsertEntry(entry: HabitEntryEntity)

  @Query("DELETE FROM habit_entries WHERE habitId=:habitId AND localDate=:date")
  suspend fun clearEntry(habitId: Long, date: String)

  @Upsert suspend fun saveFocusSession(session: FocusSessionEntity)

  @Upsert suspend fun saveMix(mix: SoundMixEntity): Long

  @Upsert suspend fun saveTracks(tracks: List<SoundMixTrackEntity>)

  @Query("DELETE FROM sound_mix_tracks WHERE mixId=:id") suspend fun deleteTracks(id: Long)

  @Query("DELETE FROM sound_mixes WHERE id=:id") suspend fun deleteMix(id: Long)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun addFavorite(favorite: FavoriteSoundEntity)

  @Query("DELETE FROM favorite_sounds WHERE soundId=:id") suspend fun deleteFavorite(id: String)
}
