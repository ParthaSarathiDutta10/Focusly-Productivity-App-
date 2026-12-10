package com.focusly.app

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.BookmarkWithDetails
import com.focusly.app.core.database.FocuslyDatabase
import com.focusly.app.core.database.TaskListEntity
import com.focusly.app.data.repository.LifeRepository
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real Compose interactions, followed by assertions against canonical Room records. */
@RunWith(AndroidJUnit4::class)
class ExtensionCoreUiTest {
  @get:Rule val ui = createAndroidComposeRule<MainActivity>()
  private lateinit var deps: TestDependencies

  private fun <T> io(block: suspend () -> T): T =
    runBlocking(Dispatchers.IO) { withTimeout(2_000) { block() } }

  private fun awaitDb(predicate: suspend (FocuslyDatabase) -> Boolean) {
    ui.waitUntil(10_000) { io { predicate(deps.db()) } }
    ui.waitForIdle()
  }

  private fun open(route: String) {
    ui.runOnUiThread {
      ui.activity.startActivity(Intent(ui.activity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("route", route))
    }
    ui.waitUntil(10_000) { ui.activity.navigationRequests.value == null }
    ui.waitForIdle()
  }

  private fun listTo(matcher: SemanticsMatcher) {
    ui.waitUntil(10_000) {
      runCatching {
        ui.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
          .performScrollToNode(matcher)
      }.isSuccess
    }
  }

  private fun field(label: String) = ui.onNode(hasSetTextAction() and hasText(label))

  private fun childField(title: String) = ui.onNode(hasSetTextAction() and hasText(title))

  private fun childCheck(index: Int) =
    ui.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))[index]

  private fun addChild(title: String) {
    field("New subtask").performScrollTo().performTextInput(title)
    ui.onNodeWithContentDescription("Add subtask").performScrollTo().performClick()
  }

  private fun saveTask() {
    ui.onNodeWithContentDescription("Save task").performScrollTo().performClick()
  }

  private fun bookmarks(kind: String = "ALL"): List<BookmarkWithDetails> =
    io { deps.db().lifeDao().bookmarks(filter = kind).first() }

  @Before fun reset() {
    deps = EntryPointAccessors.fromApplication(
      ApplicationProvider.getApplicationContext<Context>(), TestDependencies::class.java,
    )
    io {
      listOf("app", "finance", "journal", "backup").forEach {
        ui.activity.security.setProtection(it, false)
      }
      deps.focus().resetAfterRestore()
      deps.db().clearAllTables()
      deps.local().ensureLists()
      LifeRepository(deps.db()).ensureDefaults()
    }
    ui.runOnUiThread { deps.audio().stopPlayback() }
    ui.waitUntil(10_000) {
      val state = ui.activity.security.state.value
      state.loaded && !state.app && !state.finance && !state.journal && !state.backup
    }
    ui.waitForIdle()
  }

  @Test fun taskSubtaskCrudProgressPinAndParentCompletionStayIndependent() {
    open("task_add")
    ui.waitUntil(10_000) { ui.onAllNodesWithTag("task-title").fetchSemanticsNodes().isNotEmpty() }
    ui.onNodeWithTag("task-title").performTextInput("Prepare reading session")
    addChild("Gather sources")
    addChild("Read chapter")
    addChild("Discard this draft")
    addChild("Blank this later")
    addChild("Discard new draft")
    childField("Discard new draft").performScrollTo().performTextClearance()
    saveTask()
    awaitDb { db ->
      val task = db.dao().tasks().first().singleOrNull() ?: return@awaitDb false
      task.title == "Prepare reading session" &&
        db.lifeDao().subtaskSnapshot(task.id).map { it.title } ==
          listOf("Gather sources", "Read chapter", "Discard this draft", "Blank this later")
    }
    val taskId = io { deps.db().dao().tasks().first().single().id }
    ui.onNodeWithText("0/4 subtasks").assertIsDisplayed()
    ui.onNodeWithContentDescription("Pin task").performClick()
    awaitDb { it.dao().getTask(taskId)?.isPinned == true }
    ui.onNodeWithContentDescription("Unpin task").assertExists()
    ui.onNodeWithText("PINNED · 1").assertIsDisplayed()

    ui.onNode(hasText("Prepare reading session") and hasClickAction()).performClick()
    ui.onNodeWithTag("task-title").performTextClearance()
    ui.onNodeWithTag("task-title").performTextInput("Prepare focused reading")
    childField("Gather sources").performScrollTo().performTextReplacement("Collect sources")
    childField("Blank this later").performScrollTo().performTextClearance()
    childCheck(1).performScrollTo().performClick()
    ui.onAllNodesWithContentDescription("Move subtask up")[1]
      .performScrollTo().performClick()
    ui.onAllNodesWithContentDescription("Delete subtask")[2]
      .performScrollTo().performClick()
    saveTask()
    awaitDb { db ->
      val children = db.lifeDao().subtaskSnapshot(taskId)
      db.dao().getTask(taskId)?.let {
        it.title == "Prepare focused reading" && it.isPinned && !it.completed
      } == true && children.map { it.title } == listOf("Read chapter", "Collect sources") &&
        children.map { it.position } == listOf(0, 1) &&
        children.map { it.isCompleted } == listOf(true, false)
    }
    ui.onNodeWithText("1/2 subtasks").assertIsDisplayed()
    val childrenBeforeParent = io { deps.db().lifeDao().subtaskSnapshot(taskId) }
    ui.onNode(isToggleable()).performClick()
    awaitDb { it.dao().getTask(taskId)?.completed == true }
    assertEquals(childrenBeforeParent, io { deps.db().lifeDao().subtaskSnapshot(taskId) })
    assertNotNull(io { deps.db().dao().getTask(taskId)?.completedAt })

    ui.onNode(isToggleable()).performClick()
    awaitDb { it.dao().getTask(taskId)?.completed == false }
    ui.onNode(hasText("Prepare focused reading") and hasClickAction()).performClick()
    childCheck(1).performScrollTo().performClick()
    saveTask()
    awaitDb { db ->
      !db.dao().getTask(taskId)!!.completed &&
        db.lifeDao().subtaskSnapshot(taskId).let { it.size == 2 && it.all { child -> child.isCompleted } }
    }
    ui.onNodeWithText("2/2 subtasks").assertIsDisplayed()
    assertNull(io { deps.db().dao().getTask(taskId)?.completedAt })
    ui.onNodeWithContentDescription("Unpin task").performClick()
    awaitDb { it.dao().getTask(taskId)?.isPinned == false }

    ui.onNode(hasText("Prepare focused reading") and hasClickAction()).performClick()
    ui.onNodeWithText("Delete task").performScrollTo().performClick()
    ui.onNodeWithText("Delete", useUnmergedTree = true).performClick()
    awaitDb { it.dao().getTask(taskId) == null && it.lifeDao().subtaskSnapshot(taskId).isEmpty() }
  }

  @Test fun failedTaskSaveShowsEditorErrorAndRetainsDraftForRetry() {
    open("task_add")
    ui.waitUntil(10_000) { ui.onAllNodesWithTag("task-title").fetchSemanticsNodes().isNotEmpty() }
    ui.onNodeWithTag("task-title").performTextInput("Recoverable task draft")
    addChild("Keep this subtask draft")
    // Simulate a list removed while its task editor is open; the save must roll back.
    io { deps.db().dao().deleteList(1L) }
    saveTask()
    ui.waitUntil(10_000) { ui.onAllNodesWithText("Task update").fetchSemanticsNodes().isNotEmpty() }
    ui.onNodeWithText("Task update").assertIsDisplayed()
    assertTrue(io { deps.db().dao().tasks().first().isEmpty() })
    ui.onNodeWithText("OK").performClick()
    ui.onNodeWithTag("task-title").assertTextContains("Recoverable task draft")
    childField("Keep this subtask draft").assertExists()
    io { deps.db().dao().saveList(TaskListEntity(id = 1L, name = "Default")) }
    saveTask()
    awaitDb { db ->
      db.dao().tasks().first().singleOrNull()?.let {
        it.title == "Recoverable task draft" &&
          db.lifeDao().subtaskSnapshot(it.id).singleOrNull()?.title == "Keep this subtask draft"
      } == true
    }
    ui.onNodeWithText("Task update").assertDoesNotExist()
  }

  @Test fun customHabitCategoryAssignmentAndFilterSurviveNavigation() {
    open("habits")
    listTo(hasText("Manage Categories"))
    ui.onNodeWithText("Manage Categories").performScrollTo().performClick()
    field("New category").performTextInput("Quiet practice")
    ui.onNodeWithText("Add category").performClick()
    awaitDb { db -> db.lifeDao().allHabitCategories().any { it.name == "Quiet practice" } }
    val categoryId = io { deps.db().lifeDao().allHabitCategories().single { it.name == "Quiet practice" }.id }
    ui.onNodeWithText("Done").performClick()

    listTo(hasContentDescription("Create habit"))
    ui.onNodeWithContentDescription("Create habit").performClick()
    ui.onNodeWithText("Choose Yes or No").performScrollTo().performClick()
    ui.onNodeWithTag("Habit name").performTextInput("Reflect on reading")
    ui.onNodeWithText("Quiet practice").performScrollTo().performClick()
    ui.onNodeWithText("Create Habit & Start Day 1").performScrollTo().performClick()
    awaitDb { db -> db.dao().habits().first().any { it.name == "Reflect on reading" && it.categoryId == categoryId } }
    val habitId = io { deps.db().dao().habits().first().single().id }

    listTo(hasContentDescription("Create habit"))
    ui.onNodeWithContentDescription("Create habit").performClick()
    ui.onNodeWithText("Choose Yes or No").performScrollTo().performClick()
    ui.onNodeWithTag("Habit name").performTextInput("Uncategorized stretch")
    ui.onNodeWithText("Create Habit & Start Day 1").performScrollTo().performClick()
    awaitDb { db -> db.dao().habits().first().size == 2 }
    listTo(hasText("Quiet practice"))
    ui.onNodeWithText("Quiet practice").performScrollTo().performClick()
    listTo(hasTestTag("habit-detail-$habitId"))
    ui.onNodeWithTag("habit-detail-$habitId").assertIsDisplayed()
    ui.onNodeWithText("Uncategorized stretch").assertDoesNotExist()

    open("home")
    open("habits")
    listTo(hasTestTag("habit-detail-$habitId"))
    ui.onNodeWithTag("habit-detail-$habitId").assertIsDisplayed()
    ui.onNodeWithText("Uncategorized stretch").assertDoesNotExist()
    assertEquals(categoryId, io { deps.db().dao().getHabit(habitId)!!.categoryId })
    assertEquals("Quiet practice", io { deps.db().lifeDao().allHabitCategories().single { it.id == categoryId }.name })
    listTo(hasText("All Categories"))
    ui.onNodeWithText("All Categories").performScrollTo().performClick()
    listTo(hasText("Uncategorized stretch"))
    ui.onNodeWithText("Uncategorized stretch").assertIsDisplayed()
  }

  @Test fun bookmarkUrlTagsFolderReadFavoriteAndArchivePersist() {
    open("bookmarks")
    listTo(hasText("Manage"))
    ui.onNodeWithText("Manage").performScrollTo().performClick()
    field("New folder").performTextInput("Reading sources")
    ui.onNodeWithText("Add").performClick()
    awaitDb { it.lifeDao().bookmarkCategories().first().any { folder -> folder.name == "Reading sources" } }
    val folderId = io { deps.db().lifeDao().bookmarkCategories().first().single().id }
    ui.onNodeWithText("Done").performClick()
    listTo(hasText("+ Save"))
    ui.onNodeWithText("+ Save").performClick()
    listTo(hasText("Website address"))
    field("Website address").performTextInput(" example.org/read?q=compose ")
    listTo(hasText("Title"))
    field("Title").performTextInput("Compose reading")
    listTo(hasText("Notes"))
    field("Notes").performTextInput("A source to revisit")
    listTo(hasText("Tags, separated by commas"))
    field("Tags, separated by commas").performTextInput("Kotlin, #Compose, kotlin, , 研究")
    listTo(hasText("Reading sources"))
    ui.onNodeWithText("Reading sources").performScrollTo().performClick()
    listTo(hasText("Save", substring = false))
    ui.onNodeWithText("Save").performClick()
    awaitDb { db ->
      db.lifeDao().bookmarks().first().singleOrNull()?.let {
        it.bookmark.url == "https://example.org/read?q=compose" &&
          it.bookmark.title == "Compose reading" && it.bookmark.categoryId == folderId &&
          it.bookmark.description == "A source to revisit" &&
          it.tags.map { tag -> tag.normalizedName }.toSet() == setOf("kotlin", "compose", "研究") &&
          it.tags.size == 3 && !it.bookmark.isRead && !it.bookmark.isFavorite && !it.bookmark.isArchived
      } == true
    }
    val bookmarkId = bookmarks().single().bookmark.id
    listTo(hasContentDescription("Toggle favorite"))
    ui.onNodeWithContentDescription("Toggle favorite").performClick()
    awaitDb { it.lifeDao().bookmark(bookmarkId)?.isFavorite == true }
    listTo(hasContentDescription("Mark read"))
    ui.onNodeWithContentDescription("Mark read").performClick()
    awaitDb { it.lifeDao().bookmark(bookmarkId)?.isRead == true }
    listTo(hasText("Unread"))
    ui.onNodeWithText("Unread").performClick()
    ui.waitUntil(10_000) { ui.onAllNodesWithText("Compose reading").fetchSemanticsNodes().isEmpty() }
    assertTrue(bookmarks("UNREAD").isEmpty())
    listTo(hasText("Favorites"))
    ui.onNodeWithText("Favorites").performClick()
    listTo(hasContentDescription("Archive bookmark"))
    ui.onNodeWithContentDescription("Archive bookmark").performClick()
    awaitDb { it.lifeDao().bookmark(bookmarkId)?.isArchived == true }
    assertTrue(bookmarks("FAVORITES").isEmpty())
    listTo(hasText("Archived"))
    ui.onNodeWithText("Archived").performClick()
    listTo(hasContentDescription("Restore bookmark"))
    ui.onNodeWithContentDescription("Restore bookmark").performClick()
    awaitDb { it.lifeDao().bookmark(bookmarkId)?.isArchived == false }
    listTo(hasText("All", substring = false))
    ui.onNodeWithText("All").performClick()
    listTo(hasContentDescription("Edit bookmark"))
    ui.onNodeWithContentDescription("Edit bookmark").performClick()
    listTo(hasText("Title"))
    field("Title").performTextClearance()
    field("Title").performTextInput("Compose reference")
    listTo(hasText("Save", substring = false))
    ui.onNodeWithText("Save").performClick()
    awaitDb { it.lifeDao().bookmark(bookmarkId)?.title == "Compose reference" }
    open("home")
    open("bookmarks")
    listTo(hasText("Reading sources"))
    ui.onNodeWithText("Reading sources").performScrollTo().performClick()
    listTo(hasText("Compose reference"))
    ui.onNodeWithText("Compose reference").assertIsDisplayed()
    val saved = bookmarks().single()
    assertEquals(bookmarkId, saved.bookmark.id)
    assertEquals(folderId, saved.bookmark.categoryId)
    assertTrue(saved.bookmark.isRead)
    assertTrue(saved.bookmark.isFavorite)
    assertFalse(saved.bookmark.isArchived)
    assertEquals(setOf("kotlin", "compose", "研究"), saved.tags.map { it.normalizedName }.toSet())
  }
}
