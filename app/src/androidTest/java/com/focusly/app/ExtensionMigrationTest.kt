package com.focusly.app

import android.content.ContentValues
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExtensionMigrationTest {
  @Test fun versionOneDataSurvivesAndNewRelationshipsValidate() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val name = "extension-migration-test.db"
    context.deleteDatabase(name)
    val schema = JSONObject(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context.assets
      .open("com.focusly.app.core.database.FocuslyDatabase/1.json").bufferedReader().use { it.readText() }).getJSONObject("database")
    val helper = FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name)
      .callback(object : SupportSQLiteOpenHelper.Callback(1) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          val entities = schema.getJSONArray("entities")
          for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices")
            if (indices != null) for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            val values = ContentValues()
            val fields = entity.getJSONArray("fields")
            for (j in 0 until fields.length()) {
              val field = fields.getJSONObject(j)
              val column = field.getString("columnName")
              if (!field.optBoolean("notNull")) values.putNull(column)
              else when(field.getString("affinity")) {
                "TEXT" -> values.put(column, when(column) { "localDate", "startDate" -> "2026-10-08"; "soundId" -> "gentle_rain"; else -> "Preserved $column বাংলা" })
                "REAL" -> values.put(column, 1.0)
                else -> values.put(column, 1L)
              }
            }
            db.insert(table, android.database.sqlite.SQLiteDatabase.CONFLICT_ABORT, values)
          }
          val setup=schema.getJSONArray("setupQueries")
          for(i in 0 until setup.length()) db.execSQL(setup.getString(i))
        }
        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Unexpected upgrade")
      }).build())
    helper.writableDatabase
    helper.close()
    val db=Room.databaseBuilder(context, FocuslyDatabase::class.java,name).addMigrations(DatabaseMigrations.MIGRATION_1_2, DatabaseMigrations.MIGRATION_2_3).build()
    try {
      assertEquals("Preserved title বাংলা",db.dao().getTask(1)!!.title)
      assertFalse(db.dao().getTask(1)!!.isPinned)
      assertNull(db.dao().getHabit(1)!!.categoryId)
      assertEquals(1,db.dao().entries().first().size)
      assertEquals(1,db.dao().focusSessions().first().size)
      assertEquals(1,db.dao().mixes().first().size)
      assertEquals("gentle_rain",db.dao().favorites().first().single().soundId)
      val cat=db.lifeDao().saveHabitCategory(HabitCategoryEntity(name="Study"))
      db.dao().saveHabit(db.dao().getHabit(1)!!.copy(categoryId=cat))
      db.lifeDao().deleteHabitCategory(cat)
      assertNull(db.dao().getHabit(1)!!.categoryId)
      db.lifeDao().saveSubtask(TaskSubtaskEntity(taskId=1,title="Child"))
      db.dao().deleteTask(1)
      assertTrue(db.lifeDao().subtaskSnapshot(1).isEmpty())
      db.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { assertEquals(0,it.count) }
    } finally { db.close(); context.deleteDatabase(name) }
  }
}
