package com.focusly.app.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface LifeDao {
  @Query("SELECT * FROM habit_categories ORDER BY id") fun habitCategories(): Flow<List<HabitCategoryEntity>>
  @Query("SELECT * FROM habit_categories ORDER BY id") suspend fun allHabitCategories(): List<HabitCategoryEntity>
  @Upsert suspend fun saveHabitCategory(category: HabitCategoryEntity): Long
  @Query("DELETE FROM habit_categories WHERE id=:id") suspend fun deleteHabitCategory(id: Long)
  @Query("SELECT * FROM task_subtasks ORDER BY taskId,position,id") fun subtasks(): Flow<List<TaskSubtaskEntity>>
  @Query("SELECT * FROM task_subtasks WHERE taskId=:taskId ORDER BY position,id") fun subtasksFor(taskId: Long): Flow<List<TaskSubtaskEntity>>
  @Query("SELECT * FROM task_subtasks WHERE taskId=:taskId ORDER BY position,id") suspend fun subtaskSnapshot(taskId: Long): List<TaskSubtaskEntity>
  @Upsert suspend fun saveSubtask(subtask: TaskSubtaskEntity): Long
  @Query("DELETE FROM task_subtasks WHERE id=:id") suspend fun deleteSubtask(id: Long)
  @Query("SELECT * FROM bookmark_categories ORDER BY name") fun bookmarkCategories(): Flow<List<BookmarkCategoryEntity>>
  @Upsert suspend fun saveBookmarkCategory(category: BookmarkCategoryEntity): Long
  @Query("DELETE FROM bookmark_categories WHERE id=:id") suspend fun deleteBookmarkCategory(id: Long)
  @Transaction
  @Query("""SELECT b.* FROM bookmarks b LEFT JOIN bookmark_categories c ON b.categoryId=c.id
    WHERE (:filter!='ARCHIVED' AND b.isArchived=0 OR :filter='ARCHIVED' AND b.isArchived=1)
    AND (:categoryId IS NULL OR b.categoryId=:categoryId)
    AND (:filter!='UNREAD' OR b.isRead=0) AND (:filter!='FAVORITES' OR b.isFavorite=1)
    AND (:query='' OR b.title LIKE '%'||:query||'%' OR b.url LIKE '%'||:query||'%'
      OR b.description LIKE '%'||:query||'%' OR c.name LIKE '%'||:query||'%'
      OR EXISTS(SELECT 1 FROM bookmark_tags bt JOIN tags t ON t.id=bt.tagId WHERE bt.bookmarkId=b.id AND t.name LIKE '%'||:query||'%'))
    ORDER BY b.isFavorite DESC,b.updatedAt DESC LIMIT :limit""")
  fun bookmarks(query: String = "", categoryId: Long? = null, filter: String = "ALL", limit: Int = 500): Flow<List<BookmarkWithDetails>>
  @Query("SELECT * FROM bookmarks WHERE id=:id") suspend fun bookmark(id: Long): BookmarkEntity?
  @Upsert suspend fun saveBookmark(bookmark: BookmarkEntity): Long
  @Query("DELETE FROM bookmarks WHERE id=:id") suspend fun deleteBookmark(id: Long)
  @Query("DELETE FROM bookmark_tags WHERE bookmarkId=:id") suspend fun clearBookmarkTags(id: Long)
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun saveBookmarkTags(tags: List<BookmarkTagCrossRef>)
  @Query("SELECT * FROM planner_entries WHERE date BETWEEN :from AND :to ORDER BY date,timeMinutes,id")
  fun plannerEntries(from: String, to: String): Flow<List<PlannerEntryEntity>>
  @Query("SELECT * FROM planner_entries WHERE id=:id") suspend fun plannerEntry(id: Long): PlannerEntryEntity?
  @Query("SELECT id,date,title,isLocked FROM journal_entries WHERE date BETWEEN :from AND :to ORDER BY date,id")
  fun calendarJournals(from: String, to: String): Flow<List<CalendarJournal>>
  @Upsert suspend fun savePlannerEntry(entry: PlannerEntryEntity): Long
  @Query("DELETE FROM planner_entries WHERE id=:id") suspend fun deletePlannerEntry(id: Long)
  @Query("SELECT COALESCE(SUM(amountMinor),0) FROM savings_contributions WHERE date BETWEEN :from AND :to")
  fun savingsInRange(from:String,to:String):Flow<Long>
  @Query("SELECT COUNT(*) FROM journal_entries WHERE date BETWEEN :from AND :to")
  fun journalCount(from:String,to:String):Flow<Int>
  @Query("SELECT COUNT(*) FROM goal_progress_entries WHERE localDate BETWEEN :from AND :to")
  fun goalProgressCount(from:String,to:String):Flow<Int>
  @Query("SELECT * FROM detox_sessions ORDER BY startedAt DESC LIMIT :limit") fun detoxSessions(limit: Int = 100): Flow<List<DetoxSessionEntity>>
  @Query("SELECT * FROM detox_sessions WHERE status='ACTIVE' ORDER BY startedAt DESC LIMIT 1") suspend fun activeDetox(): DetoxSessionEntity?
  @Upsert suspend fun saveDetoxSession(session: DetoxSessionEntity): Long
  @Query("SELECT * FROM app_quotas ORDER BY packageName") fun appQuotas(): Flow<List<AppQuotaEntity>>
  @Upsert suspend fun saveAppQuota(quota: AppQuotaEntity)
  @Query("DELETE FROM app_quotas WHERE packageName=:packageName") suspend fun deleteAppQuota(packageName: String)
}
