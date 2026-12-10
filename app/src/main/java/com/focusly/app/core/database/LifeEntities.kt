package com.focusly.app.core.database

import androidx.room.*

@Entity(tableName = "habit_categories", indices = [Index(value = ["name"], unique = true)])
data class HabitCategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val color: Long = 0xFFCCB9FF,
)

@Entity(
  tableName = "task_subtasks",
  foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
  indices = [Index(value = ["taskId", "position"])],
)
data class TaskSubtaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val title: String,
  val isCompleted: Boolean = false,
  val position: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "bookmark_categories", indices = [Index(value = ["name"], unique = true)])
data class BookmarkCategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val color: Long = 0xFFCCB9FF,
)

@Entity(
  tableName = "bookmarks",
  foreignKeys = [ForeignKey(entity = BookmarkCategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL)],
  indices = [Index("categoryId"), Index(value = ["isArchived", "updatedAt"])],
)
data class BookmarkEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val url: String,
  val title: String,
  val description: String = "",
  val categoryId: Long? = null,
  val isRead: Boolean = false,
  val isFavorite: Boolean = false,
  val isArchived: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "bookmark_tags",
  primaryKeys = ["bookmarkId", "tagId"],
  foreignKeys = [
    ForeignKey(entity = BookmarkEntity::class, parentColumns = ["id"], childColumns = ["bookmarkId"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [Index("tagId")],
)
data class BookmarkTagCrossRef(val bookmarkId: Long, val tagId: Long)

data class BookmarkWithDetails(
  @Embedded val bookmark: BookmarkEntity,
  @Relation(parentColumn = "id", entityColumn = "id", associateBy = Junction(BookmarkTagCrossRef::class, parentColumn = "bookmarkId", entityColumn = "tagId")) val tags: List<TagEntity>,
)

@Entity(tableName = "planner_entries", indices = [Index(value = ["date", "timeMinutes"])])
data class PlannerEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val date: String,
  val timeMinutes: Int? = null,
  val durationMinutes: Int = 30,
  val notes: String = "",
  val isCompleted: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "detox_sessions", indices = [Index("startedAt")])
data class DetoxSessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val startedAt: Long,
  val endsAt: Long,
  val completedAt: Long? = null,
  val status: String = "ACTIVE",
)

@Entity(tableName = "app_quotas")
data class AppQuotaEntity(
  @PrimaryKey val packageName: String,
  val limitMinutes: Int = 30,
  val enabled: Boolean = true,
  val updatedAt: Long = System.currentTimeMillis(),
)
