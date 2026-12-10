package com.focusly.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.*
import com.focusly.app.data.repository.LifeRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class) class ExtensionLifePersistenceTest {
  @Test fun subtaskOrderAndIndependentCompletionSurviveReopen()=runBlocking {
    val context=ApplicationProvider.getApplicationContext<android.content.Context>();val name="life-extension-test.db";context.deleteDatabase(name)
    var db=Room.databaseBuilder(context,FocuslyDatabase::class.java,name).build()
    try {
      db.dao().saveList(TaskListEntity(id=1,name="Default"))
      val parent=db.dao().saveTask(TaskEntity(title="Parent",isPinned=true))
      val repo=LifeRepository(db)
      val a=repo.saveSubtask(TaskSubtaskEntity(taskId=parent,title="A",isCompleted=true))
      val b=repo.saveSubtask(TaskSubtaskEntity(taskId=parent,title="B",isCompleted=true,position=1))
      repo.reorderSubtasks(parent,listOf(b,a))
      assertFalse(db.dao().getTask(parent)!!.completed)
      db.close();db=Room.databaseBuilder(context,FocuslyDatabase::class.java,name).build()
      assertTrue(db.dao().getTask(parent)!!.isPinned)
      assertEquals(listOf("B","A"),db.lifeDao().subtaskSnapshot(parent).map{it.title})
      db.dao().deleteTask(parent);assertTrue(db.lifeDao().subtaskSnapshot(parent).isEmpty())
    } finally {db.close();context.deleteDatabase(name)}
  }
  @Test fun bookmarkFolderDeletionDetachesAndTagsNormalize()=runBlocking {
    val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),FocuslyDatabase::class.java).build()
    try {
      val repo=LifeRepository(db);val folder=db.lifeDao().saveBookmarkCategory(BookmarkCategoryEntity(name="Work"))
      val id=repo.saveBookmark(BookmarkEntity(url="example.com",title="বাংলা",categoryId=folder),listOf("Study","study","#Android"))
      assertEquals(2,db.lifeDao().bookmarks(query="android").first().single().tags.size)
      db.lifeDao().deleteBookmarkCategory(folder)
      assertNull(db.lifeDao().bookmark(id)!!.categoryId)
      repo.saveBookmark(db.lifeDao().bookmark(id)!!.copy(isRead=true,isFavorite=true),listOf("Study"))
      assertTrue(db.lifeDao().bookmarks(filter="UNREAD").first().isEmpty())
      assertEquals(id,db.lifeDao().bookmarks(filter="FAVORITES").first().single().bookmark.id)
    }finally{db.close()}
  }
  @Test fun scopedQueriesIncludeExactBoundariesWithoutWholeHistory()=runBlocking {
    val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),FocuslyDatabase::class.java).build()
    try {
      db.dao().saveList(TaskListEntity(id=1,name="Default"))
      db.dao().saveTask(TaskEntity(title="Inside",completed=true,completedAt=100,createdAt=100))
      db.dao().saveTask(TaskEntity(title="Outside",completed=true,completedAt=200,createdAt=200))
      db.dao().saveFocusSession(FocusSessionEntity(type="WORK",plannedDurationMillis=60000,actualDurationMillis=60000,startedAt=90,completedAt=100,status="COMPLETED"))
      db.dao().saveFocusSession(FocusSessionEntity(type="SHORT_BREAK",plannedDurationMillis=60000,actualDurationMillis=60000,startedAt=90,completedAt=100,status="COMPLETED"))
      assertEquals(1,db.dao().taskPulse(100,200).first().doneToday)
      assertEquals(60000L,db.dao().focusSummary(100,200).first().millis)
      assertEquals(1,db.dao().focusSummary(100,200).first().completed)
      assertEquals(1,db.dao().reviewTaskCounts(100,200).first().created)
    }finally{db.close()}
  }
}
