package com.focusly.app.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {
  @Query("SELECT * FROM goals ORDER BY isCompleted,deadline IS NULL,deadline,updatedAt DESC")
  fun goals(): Flow<List<GoalEntity>>

  @Query("SELECT * FROM goals ORDER BY isCompleted,deadline IS NULL,deadline,updatedAt DESC LIMIT :limit OFFSET :offset")
  suspend fun getGoals(limit: Int = 1000, offset: Int = 0): List<GoalEntity>

  @Query("SELECT * FROM goals WHERE (:query='' OR name LIKE '%'||:query||'%' OR description LIKE '%'||:query||'%' OR category LIKE '%'||:query||'%') AND (:completed IS NULL OR isCompleted=:completed) ORDER BY isCompleted,deadline IS NULL,deadline,updatedAt DESC LIMIT :limit")
  fun searchGoals(query: String = "", completed: Boolean? = null, limit: Int = 200): Flow<List<GoalEntity>>

  @Query("SELECT * FROM goals WHERE id=:id") fun goal(id: Long): Flow<GoalEntity?>

  @Query("SELECT * FROM goals WHERE id=:id") suspend fun getGoal(id: Long): GoalEntity?

  @Query("SELECT * FROM goals WHERE parentGoalId=:parentId ORDER BY createdAt,id")
  fun subGoals(parentId: Long): Flow<List<GoalEntity>>

  @Upsert suspend fun saveGoal(goal: GoalEntity): Long

  @Query("DELETE FROM goals WHERE id=:id") suspend fun deleteGoal(id: Long)

  @Query("SELECT * FROM goal_milestones WHERE goalId=:goalId ORDER BY position,id")
  fun milestones(goalId: Long): Flow<List<GoalMilestoneEntity>>

  @Query("SELECT * FROM goal_milestones WHERE goalId=:goalId ORDER BY position,id")
  suspend fun getMilestones(goalId: Long): List<GoalMilestoneEntity>

  @Query("SELECT * FROM goal_milestones WHERE dueDate BETWEEN :startDate AND :endDate ORDER BY dueDate,position")
  fun milestonesBetween(startDate: String, endDate: String): Flow<List<GoalMilestoneEntity>>

  @Query("SELECT * FROM goal_milestones WHERE id=:id") suspend fun getMilestone(id: Long): GoalMilestoneEntity?

  @Upsert suspend fun saveMilestone(milestone: GoalMilestoneEntity): Long

  @Query("DELETE FROM goal_milestones WHERE id=:id") suspend fun deleteMilestone(id: Long)

  @Query("UPDATE goal_milestones SET position=:position WHERE id=:id AND goalId=:goalId")
  suspend fun setMilestonePosition(id: Long, goalId: Long, position: Int)

  @Query("SELECT * FROM goal_progress_entries WHERE goalId=:goalId ORDER BY recordedAt DESC,id DESC LIMIT :limit")
  fun progressHistory(goalId: Long, limit: Int = 500): Flow<List<GoalProgressEntryEntity>>

  @Query("SELECT * FROM goal_progress_entries WHERE localDate BETWEEN :startDate AND :endDate ORDER BY recordedAt,id")
  fun progressBetween(startDate: String, endDate: String): Flow<List<GoalProgressEntryEntity>>
  @Query("""SELECT g.id,g.name,g.goalType,g.targetValue,
    COALESCE((SELECT p.value FROM goal_progress_entries p WHERE p.goalId=g.id AND p.recordedAt<:start ORDER BY p.recordedAt DESC,p.id DESC LIMIT 1),
      (SELECT p.value FROM goal_progress_entries p WHERE p.goalId=g.id AND p.recordedAt<:end ORDER BY p.recordedAt,p.id LIMIT 1),'0') AS startValue,
    COALESCE((SELECT p.value FROM goal_progress_entries p WHERE p.goalId=g.id AND p.recordedAt<:end ORDER BY p.recordedAt DESC,p.id DESC LIMIT 1),'0') AS endValue
    FROM goals g WHERE g.createdAt<:end ORDER BY g.name,g.id""")
  fun reviewGoalSnapshots(start: Long, end: Long): Flow<List<GoalReviewSnapshot>>

  @Insert suspend fun insertProgress(progress: GoalProgressEntryEntity): Long

  @Query("DELETE FROM goal_progress_entries WHERE id=:id") suspend fun deleteProgress(id: Long)
}
