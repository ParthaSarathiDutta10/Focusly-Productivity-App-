package com.focusly.app.core.database

import androidx.room.*
import java.time.LocalDate

@Entity(tableName = "task_lists")
data class TaskListEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val color: Long = 0xFF9FC4FF,
  val position: Int = 0,
)

@Entity(
  tableName = "tasks",
  foreignKeys =
    [
      ForeignKey(
        entity = TaskListEntity::class,
        parentColumns = ["id"],
        childColumns = ["listId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index("listId"), Index("scheduledAt"), Index("completedAt")],
)
data class TaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val notes: String = "",
  val listId: Long = 1,
  val scheduledAt: Long? = null,
  val completed: Boolean = false,
  val completedAt: Long? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val alarmEnabled: Boolean = true,
  val advanceMinutes: Int = 0,
  val fullscreen: Boolean = true,
  val snoozeMinutes: Int = 5,
  val toneUri: String = "",
  val repeatDays: String = "",
  val lastFiredAt: Long? = null,
  @ColumnInfo(defaultValue = "0") val isPinned: Boolean = false,
)

@Entity(
  tableName = "habits",
  foreignKeys = [ForeignKey(entity = HabitCategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL)],
  indices = [Index("categoryId")],
)
data class HabitEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val question: String = "",
  val type: String = "YES_NO",
  val colorArgb: Long = 0xFFCCB9FF,
  val unit: String = "",
  val targetValue: Double = 1.0,
  val targetType: String = "AT_LEAST",
  val frequencyType: String = "DAILY",
  val frequencyCount: Int = 1,
  val frequencyInterval: Int = 1,
  val weekdays: String = "1,2,3,4,5,6,7",
  val reminderMinutes: Int? = null,
  val reminderDays: String = "1,2,3,4,5,6,7",
  val notes: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val startDate: String = LocalDate.now().toString(),
  val archived: Boolean = false,
  val categoryId: Long? = null,
)

@Entity(
  tableName = "habit_entries",
  foreignKeys =
    [
      ForeignKey(
        entity = HabitEntity::class,
        parentColumns = ["id"],
        childColumns = ["habitId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["habitId", "localDate"], unique = true), Index("localDate")],
)
data class HabitEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val habitId: Long,
  val localDate: String,
  val booleanValue: Boolean? = null,
  val numericValue: Double? = null,
  val note: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "focus_sessions", indices = [Index("completedAt")])
data class FocusSessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val type: String,
  val plannedDurationMillis: Long,
  val actualDurationMillis: Long,
  val startedAt: Long,
  val completedAt: Long,
  val status: String,
)

@Entity(tableName = "sound_mixes")
data class SoundMixEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "sound_mix_tracks",
  foreignKeys =
    [
      ForeignKey(
        entity = SoundMixEntity::class,
        parentColumns = ["id"],
        childColumns = ["mixId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["mixId", "soundId"], unique = true)],
)
data class SoundMixTrackEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val mixId: Long,
  val soundId: String,
  val volume: Float,
)

@Entity(tableName = "favorite_sounds")
data class FavoriteSoundEntity(@PrimaryKey val soundId: String)
