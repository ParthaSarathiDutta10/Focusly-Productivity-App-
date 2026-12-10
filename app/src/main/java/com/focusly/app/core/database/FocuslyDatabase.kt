package com.focusly.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
  entities =
    [
      TaskListEntity::class,
      TaskEntity::class,
      HabitEntity::class,
      HabitEntryEntity::class,
      FocusSessionEntity::class,
      SoundMixEntity::class,
      SoundMixTrackEntity::class,
      FavoriteSoundEntity::class,
      NoteEntity::class,
      NoteChecklistItemEntity::class,
      NoteFolderEntity::class,
      TagEntity::class,
      NoteTagCrossRef::class,
      JournalEntryEntity::class,
      JournalTagCrossRef::class,
      FinanceCategoryEntity::class,
      FinanceTransactionEntity::class,
      BudgetEntity::class,
      RecurringTransactionEntity::class,
      SavingsGoalEntity::class,
      SavingsContributionEntity::class,
      GoalEntity::class,
      GoalMilestoneEntity::class,
      GoalProgressEntryEntity::class,
      HabitCategoryEntity::class,
      TaskSubtaskEntity::class,
      BookmarkCategoryEntity::class,
      BookmarkEntity::class,
      BookmarkTagCrossRef::class,
      PlannerEntryEntity::class,
      DetoxSessionEntity::class,
      AppQuotaEntity::class,
    ],
  version = 3,
  exportSchema = true,
)
abstract class FocuslyDatabase : RoomDatabase() {
  abstract fun dao(): FocuslyDao
  abstract fun notesDao(): NotesDao
  abstract fun financeDao(): FinanceDao
  abstract fun goalsDao(): GoalDao
  abstract fun lifeDao(): LifeDao
}
