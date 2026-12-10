package com.focusly.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {
  val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
      MigrationSql.VERSION_1_TO_2.forEach(db::execSQL)
    }
  }

  val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL("ALTER TABLE savings_goals ADD COLUMN categoryId INTEGER REFERENCES finance_categories(id) ON DELETE RESTRICT")
      db.execSQL("CREATE INDEX index_savings_goals_categoryId ON savings_goals(categoryId)")
    }
  }
}
