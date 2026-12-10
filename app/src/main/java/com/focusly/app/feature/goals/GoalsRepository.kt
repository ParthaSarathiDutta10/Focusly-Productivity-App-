package com.focusly.app.feature.goals

import androidx.room.withTransaction
import com.focusly.app.core.database.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GoalsRepository @Inject constructor(private val db: FocuslyDatabase) {
  private val dao = db.goalsDao()
  val goals = dao.goals()
  fun search(query: String = "", completed: Boolean? = null, limit: Int = 200) = dao.searchGoals(query, completed, limit.coerceAtLeast(1))
  fun goal(id: Long) = dao.goal(id)
  fun subGoals(id: Long) = dao.subGoals(id)
  fun milestones(id: Long) = dao.milestones(id)
  fun history(id: Long, limit: Int = 500) = dao.progressHistory(id, limit.coerceAtLeast(1))
  fun milestonesBetween(start: LocalDate, end: LocalDate) = dao.milestonesBetween(start.toString(), end.toString())
  fun progressBetween(start: LocalDate, end: LocalDate) = dao.progressBetween(start.toString(), end.toString())
  suspend fun getGoal(id: Long) = dao.getGoal(id)

  suspend fun saveGoal(goal: GoalEntity): Long = db.withTransaction {
    require(goal.name.isNotBlank()) { "Enter a goal name" }
    val start = LocalDate.parse(goal.startDate)
    goal.deadline?.let { require(LocalDate.parse(it) >= start) { "Deadline must follow the start date" } }
    val milestones = if (goal.goalType == "MILESTONE" && goal.id != 0L) dao.getMilestones(goal.id) else emptyList()
    val current = if (goal.goalType == "MILESTONE") java.math.BigDecimal.valueOf(milestones.count { it.isCompleted }.toLong()) else GoalMath.value(goal.currentValue, goal.goalType)
    val target = if (goal.goalType == "MILESTONE") java.math.BigDecimal.valueOf(milestones.size.coerceAtLeast(1).toLong()) else GoalMath.value(goal.targetValue, goal.goalType)
    require(target.signum() > 0) { "Target must be greater than zero" }
    validateParent(goal.id, goal.parentGoalId)
    val previous = if (goal.id == 0L) null else dao.getGoal(goal.id)
    val normalized = goal.copy(
      name = goal.name.trim(), currentValue = current.toPlainString(), targetValue = target.toPlainString(),
      isCompleted = current >= target, updatedAt = System.currentTimeMillis(),
    )
    val result = dao.saveGoal(normalized)
    val id = if (goal.id == 0L) result else goal.id
    if (previous == null || previous.currentValue != normalized.currentValue || previous.goalType != normalized.goalType) {
      insertHistory(id, normalized.currentValue, if (previous == null) "Starting value" else "Goal updated", normalized.updatedAt)
    }
    id
  }

  private suspend fun validateParent(goalId: Long, parentId: Long?) {
    var cursor = parentId
    val visited = mutableSetOf<Long>()
    while (cursor != null) {
      require(cursor != goalId && visited.add(cursor)) { "A goal cannot be its own ancestor" }
      val parent = requireNotNull(dao.getGoal(cursor)) { "Parent goal no longer exists" }
      cursor = parent.parentGoalId
    }
  }

  suspend fun deleteGoal(id: Long) = dao.deleteGoal(id)

  /** Progress history is a series of exact absolute values, rather than duplicated goal totals. */
  suspend fun recordProgress(goalId: Long, value: String, note: String = "", recordedAt: Long = System.currentTimeMillis()) = db.withTransaction {
    val goal = requireNotNull(dao.getGoal(goalId)) { "Goal no longer exists" }
    require(goal.goalType != "MILESTONE") { "Complete milestones to update this goal" }
    val current = GoalMath.value(value, goal.goalType)
    val target = GoalMath.value(goal.targetValue, goal.goalType)
    dao.saveGoal(goal.copy(currentValue = current.toPlainString(), isCompleted = current >= target, updatedAt = recordedAt))
    insertHistory(goalId, current.toPlainString(), note, recordedAt)
  }

  suspend fun saveMilestone(milestone: GoalMilestoneEntity): Long = db.withTransaction {
    requireNotNull(dao.getGoal(milestone.goalId)) { "Goal no longer exists" }
    require(milestone.title.isNotBlank()) { "Enter a milestone title" }
    milestone.dueDate?.let(LocalDate::parse)
    val previous = if (milestone.id == 0L) null else dao.getMilestone(milestone.id)
    val position = if (milestone.id == 0L) (dao.getMilestones(milestone.goalId).maxOfOrNull { it.position } ?: -1) + 1 else milestone.position
    val completedAt = if (milestone.isCompleted) previous?.completedAt ?: milestone.completedAt ?: System.currentTimeMillis() else null
    val result = dao.saveMilestone(milestone.copy(title = milestone.title.trim(), position = position, completedAt = completedAt))
    refreshMilestoneProgress(milestone.goalId)
    if (previous != null && previous.goalId != milestone.goalId) refreshMilestoneProgress(previous.goalId)
    if (milestone.id == 0L) result else milestone.id
  }

  suspend fun setMilestoneCompleted(id: Long, completed: Boolean) = db.withTransaction {
    val milestone = requireNotNull(dao.getMilestone(id)) { "Milestone no longer exists" }
    dao.saveMilestone(milestone.copy(isCompleted = completed, completedAt = if (completed) System.currentTimeMillis() else null))
    refreshMilestoneProgress(milestone.goalId)
  }

  suspend fun deleteMilestone(id: Long) = db.withTransaction {
    val milestone = dao.getMilestone(id) ?: return@withTransaction
    dao.deleteMilestone(id)
    refreshMilestoneProgress(milestone.goalId)
  }

  suspend fun reorderMilestones(goalId: Long, ids: List<Long>) = db.withTransaction {
    val current = dao.getMilestones(goalId).map { it.id }
    require(ids.size == ids.distinct().size && ids.toSet() == current.toSet()) { "Reorder all milestones once" }
    ids.forEachIndexed { index, id -> dao.setMilestonePosition(id, goalId, index) }
  }

  suspend fun deleteHistory(id: Long) = dao.deleteProgress(id)

  private suspend fun refreshMilestoneProgress(goalId: Long) {
    val goal = dao.getGoal(goalId) ?: return
    if (goal.goalType != "MILESTONE") return
    val milestones = dao.getMilestones(goalId)
    val current = milestones.count { it.isCompleted }.toString()
    val target = milestones.size.coerceAtLeast(1).toString()
    val completed = milestones.isNotEmpty() && milestones.all { it.isCompleted }
    val updatedAt = System.currentTimeMillis()
    dao.saveGoal(goal.copy(currentValue = current, targetValue = target, isCompleted = completed, updatedAt = updatedAt))
    if (goal.currentValue != current) insertHistory(goalId, current, "Milestone progress", updatedAt)
  }

  private suspend fun insertHistory(goalId: Long, value: String, note: String, recordedAt: Long) =
    dao.insertProgress(GoalProgressEntryEntity(
      goalId = goalId, value = value, note = note, recordedAt = recordedAt,
      localDate = Instant.ofEpochMilli(recordedAt).atZone(ZoneId.systemDefault()).toLocalDate().toString(),
    ))
}
