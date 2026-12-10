package com.focusly.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.*
import com.focusly.app.core.security.SecurityState
import com.focusly.app.feature.notes.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExtensionNotesPersistenceTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val databaseName = "qa-extension-notes.db"
  private lateinit var db: FocuslyDatabase
  private lateinit var repo: NotesRepository

  @Before fun setup() {
    context.deleteDatabase(databaseName)
    open()
  }
  private fun open() {
    db = Room.databaseBuilder(context, FocuslyDatabase::class.java, databaseName).build()
    repo = NotesRepository(db)
  }
  private fun reopen() { db.close(); open() }
  @After fun cleanup() { db.close(); context.deleteDatabase(databaseName) }

  @Test fun formatColorPinAndFavoriteSurviveReopen() = runBlocking {
    val regular = repo.saveNote(NoteEntity(title = "Regular", content = "Plain text"))
    val pinned = repo.saveNote(NoteEntity(title = "Study", content = "# Heading\n**বাংলা** _study_",
      backgroundColor = NotePalette.colors[1], isPinned = true, isFavorite = true))
    reopen()
    val detail = repo.observeNote(pinned).first()!!
    assertEquals("MARKDOWN", detail.note.contentFormat)
    assertEquals("# Heading\n**বাংলা** _study_", detail.note.content)
    assertEquals(NotePalette.colors[1], detail.note.backgroundColor)
    assertTrue(detail.note.isPinned)
    assertTrue(detail.note.isFavorite)
    assertEquals(listOf(pinned, regular), repo.observeNotes().first().map { it.id })
    assertEquals(listOf(pinned), repo.observeNotes(filter = NoteFilter.FAVORITES).first().map { it.id })
    repo.saveNote(detail.note.copy(isArchived = true))
    assertEquals(listOf(regular), repo.observeNotes().first().map { it.id })
    assertEquals(listOf(pinned), repo.observeNotes(archived = true).first().map { it.id })
  }

  @Test fun normalizedTagsAreDeduplicatedAndDeletingFolderPreservesNote() = runBlocking {
    val folder = repo.saveFolder(NoteFolderEntity(name = " Study / CCNA ", color = NotePalette.colors[2]))
    val noteId = repo.saveNote(NoteEntity(title = "Routing", content = "OSPF notes", folderId = folder),
      listOf(" Study ", "#STUDY", "বাংলা"))
    val noteTags = repo.observeNote(noteId).first()!!.tags
    assertEquals(2, noteTags.size)
    assertEquals(2, repo.tags.first().size)
    assertEquals(listOf(noteId), repo.observeNotes(query = "ccna").first().map { it.id })
    assertEquals(listOf(noteId), repo.observeNotes(query = "বাংলা").first().map { it.id })
    repo.saveFolder(repo.folders.first().single().copy(name = "Networking"))
    assertEquals("Networking", repo.observeNotes(folderId = folder).first().single().folderName)
    repo.deleteFolder(folder)
    assertNull(repo.note(noteId)!!.folderId)
    assertEquals("OSPF notes", repo.note(noteId)!!.content)
    repo.deleteNote(noteId)
    assertNull(repo.observeNote(noteId).first())
    assertTrue(db.notesDao().allNoteTags().isEmpty())
  }

  @Test fun checklistCrudOrderCompletionAndStaleReorderAreAtomic() = runBlocking {
    val noteId = repo.saveNote(NoteEntity(title = "Lab", noteType = "CHECKLIST"))
    val first = repo.saveChecklist(NoteChecklistItemEntity(noteId = noteId, text = "Configure switch"))
    val second = repo.saveChecklist(NoteChecklistItemEntity(noteId = noteId, text = "Ping router"))
    repo.reorderChecklist(noteId, listOf(second, first))
    var rows = repo.observeNote(noteId).first()!!.checklist
    assertEquals(listOf(second, first), rows.map { it.id })
    assertEquals(listOf(0, 1), rows.map { it.position })
    repo.saveChecklist(rows.first().copy(text = "Ping core router", isCompleted = true))
    val summary = repo.observeNotes(filter = NoteFilter.CHECKLIST).first().single()
    assertEquals(2, summary.checklistCount)
    assertEquals(1, summary.completedCount)
    assertEquals(listOf(noteId), repo.observeNotes(query = "core router").first().map { it.id })
    assertTrue(runCatching { repo.reorderChecklist(noteId, listOf(first)) }.isFailure)
    rows = repo.observeNote(noteId).first()!!.checklist
    assertEquals(listOf(second, first), rows.map { it.id })
    assertEquals("Ping core router", rows.first().text)
    repo.deleteChecklist(second)
    rows = repo.observeNote(noteId).first()!!.checklist
    assertEquals(1, rows.size)
    assertEquals(first, rows.single().id)
    assertEquals(0, rows.single().position)
    reopen()
    assertEquals(first, repo.observeNote(noteId).first()!!.checklist.single().id)
    repo.deleteNote(noteId)
    assertTrue(db.notesDao().allChecklist().isEmpty())
  }

  @Test fun lockedBodiesAndChecklistTextAreRedactedAndExcludedFromSearch() = runBlocking {
    val locked = repo.saveNote(NoteEntity(title = "Private finance", content = "secret-only-body", isLocked = true), listOf("Private"))
    repo.saveChecklist(NoteChecklistItemEntity(noteId = locked, text = "secret-only-checklist"))
    val public = repo.saveNote(NoteEntity(title = "Public", content = "searchable body"))
    val summaries = repo.observeNotes().first()
    assertEquals("", summaries.single { it.id == locked }.content)
    assertEquals("searchable body", summaries.single { it.id == public }.content)
    assertTrue(repo.observeNotes(query = "secret-only-body").first().isEmpty())
    assertTrue(repo.observeNotes(query = "secret-only-checklist").first().isEmpty())
    assertEquals(listOf(locked), repo.observeNotes(query = "finance").first().map { it.id })
    assertEquals(listOf(locked), repo.observeNotes(query = "Private").first().map { it.id })

  }

  @Test fun pagingAndCountApplyTheSameLiteralSearchAndFilters() = runBlocking {
    val ids = (1..5).map { index -> repo.saveNote(NoteEntity(title = "Entry $index",
      content = if (index == 3) "100% complete" else "plain", isFavorite = index % 2 == 0)) }
    val first = repo.observeNotes(limit = 2, offset = 0).first()
    val second = repo.observeNotes(limit = 2, offset = 2).first()
    val third = repo.observeNotes(limit = 2, offset = 4).first()
    assertEquals(2, first.size)
    assertEquals(2, second.size)
    assertEquals(1, third.size)
    assertEquals(ids.toSet(), (first + second + third).map { it.id }.toSet())
    assertEquals(5, repo.observeNoteCount().first())
    assertEquals(2, repo.observeNoteCount(filter = NoteFilter.FAVORITES).first())
    assertEquals(listOf(ids[2]), repo.observeNotes(query = "%").first().map { it.id })
    assertEquals(1, repo.observeNoteCount(query = "%").first())
    assertTrue(repo.observeNotes(query = "_").first().isEmpty())
  }

  @Test fun forcedPrivateGatesRequireLoadedStateAndMatchingEphemeralGrant() {
    assertFalse(SecurityState().accessible("note_7", force = true))
    val locked = SecurityState(loaded = true)
    assertFalse(locked.accessible("note_7", force = true))
    assertTrue(locked.accessible("notes"))
    val unlocked = locked.copy(unlockedAreas = setOf("note_7"))
    assertTrue(unlocked.accessible("note_7", force = true))
    assertFalse(unlocked.accessible("note_8", force = true))
    assertFalse(unlocked.copy(unlockedAreas = emptySet()).accessible("note_7", force = true))
    assertFalse(locked.copy(journal = true).accessible("journal"))
  }
}
