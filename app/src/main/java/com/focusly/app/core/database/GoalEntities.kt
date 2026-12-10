package com.focusly.app.core.database

import androidx.room.*

/** Decimal strings keep MONEY and fractional numeric targets exact in backup and storage. */
@Entity(
  tableName = "goals",
  foreignKeys = [ForeignKey(entity = GoalEntity::class, parentColumns = ["id"], childColumns = ["parentGoalId"], onDelete = ForeignKey.SET_NULL)],
  indices = [Index("parentGoalId"), Index("deadline")],
)
data class GoalEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val description: String = "",
  val category: String = "Personal",
  val goalType: String = "PERCENTAGE",
  val currentValue: String = "0",
  val targetValue: String = "100",
  val parentGoalId: Long? = null,
  val startDate: String,
  val deadline: String? = null,
  val color: Long = 0xFFCCB9FF,
  val notes: String = "",
  val isCompleted: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "goal_milestones",
  foreignKeys = [ForeignKey(entity = GoalEntity::class, parentColumns = ["id"], childColumns = ["goalId"], onDelete = ForeignKey.CASCADE)],
  indices = [Index(value = ["goalId", "position"]), Index("dueDate")],
)
data class GoalMilestoneEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val goalId: Long,
  val title: String,
  val description: String = "",
  val dueDate: String? = null,
  val isCompleted: Boolean = false,
  val position: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
  val completedAt: Long? = null,
)

@Entity(
  tableName = "goal_progress_entries",
  foreignKeys = [ForeignKey(entity = GoalEntity::class, parentColumns = ["id"], childColumns = ["goalId"], onDelete = ForeignKey.CASCADE)],
  indices = [Index(value = ["goalId", "recordedAt"]), Index("localDate")],
)
data class GoalProgressEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val goalId: Long,
  val value: String,
  val note: String = "",
  val localDate: String,
  val recordedAt: Long = System.currentTimeMillis(),
)

object GoalSchema {
  val createStatements = listOf(
    "CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `category` TEXT NOT NULL, `goalType` TEXT NOT NULL, `currentValue` TEXT NOT NULL, `targetValue` TEXT NOT NULL, `parentGoalId` INTEGER, `startDate` TEXT NOT NULL, `deadline` TEXT, `color` INTEGER NOT NULL, `notes` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`parentGoalId`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)",
    "CREATE INDEX IF NOT EXISTS `index_goals_parentGoalId` ON `goals` (`parentGoalId`)",
    "CREATE INDEX IF NOT EXISTS `index_goals_deadline` ON `goals` (`deadline`)",
    "CREATE TABLE IF NOT EXISTS `goal_milestones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goalId` INTEGER NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `dueDate` TEXT, `isCompleted` INTEGER NOT NULL, `position` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `completedAt` INTEGER, FOREIGN KEY(`goalId`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
    "CREATE INDEX IF NOT EXISTS `index_goal_milestones_goalId_position` ON `goal_milestones` (`goalId`, `position`)",
    "CREATE INDEX IF NOT EXISTS `index_goal_milestones_dueDate` ON `goal_milestones` (`dueDate`)",
    "CREATE TABLE IF NOT EXISTS `goal_progress_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goalId` INTEGER NOT NULL, `value` TEXT NOT NULL, `note` TEXT NOT NULL, `localDate` TEXT NOT NULL, `recordedAt` INTEGER NOT NULL, FOREIGN KEY(`goalId`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
    "CREATE INDEX IF NOT EXISTS `index_goal_progress_entries_goalId_recordedAt` ON `goal_progress_entries` (`goalId`, `recordedAt`)",
    "CREATE INDEX IF NOT EXISTS `index_goal_progress_entries_localDate` ON `goal_progress_entries` (`localDate`)",
  )
}
