package com.focusly.app.feature.notes

import androidx.room.withTransaction
import com.focusly.app.core.database.*
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class NoteFilter { ALL, PINNED, FAVORITES, CHECKLIST }

@Singleton
class NotesRepository @Inject constructor(private val db: FocuslyDatabase) {
  private val dao get() = db.notesDao()
  val folders: Flow<List<NoteFolderEntity>> get() = dao.observeFolders()
  val tags: Flow<List<TagEntity>> get() = dao.observeTags()

  fun observeNotes(query: String = "", folderId: Long? = null, filter: NoteFilter = NoteFilter.ALL,
    archived: Boolean = false, limit: Int = 80, offset: Int = 0): Flow<List<NoteSummary>> =
    dao.observeNotes(escapeSearch(query.trim()), folderId, filter.name, archived,
      limit.coerceIn(1, 1000), offset.coerceAtLeast(0))

  fun observeNoteCount(query: String = "", folderId: Long? = null, filter: NoteFilter = NoteFilter.ALL,
    archived: Boolean = false): Flow<Int> =
    dao.observeNoteCount(escapeSearch(query.trim()), folderId, filter.name, archived)

  /** The caller must authenticate before collecting details for a locked note. */
  fun observeNote(id: Long): Flow<NoteWithDetails?> = dao.observeNote(id).map { detail ->
    detail?.copy(checklist = detail.checklist.sortedWith(compareBy({ it.position }, { it.id })),
      tags = detail.tags.sortedBy { it.normalizedName })
  }

  suspend fun note(id: Long): NoteEntity? = dao.note(id)

  suspend fun saveNote(note: NoteEntity, tagNames: List<String>? = null): Long = db.withTransaction {
    require(note.noteType in setOf("TEXT", "CHECKLIST")) { "Choose a supported note type" }
    require(note.contentFormat == "MARKDOWN") { "Unsupported note format" }
    note.folderId?.let { require(dao.folder(it) != null) { "Folder no longer exists" } }
    val existing = if (note.id > 0) dao.note(note.id) else null
    require(note.id == 0L || existing != null) { "Note no longer exists" }
    val saved = note.copy(title = note.title.trim().ifEmpty { "Untitled note" },
      createdAt = existing?.createdAt ?: note.createdAt, updatedAt = System.currentTimeMillis())
    val insertedId = dao.saveNote(saved)
    val id = if (note.id == 0L) insertedId else note.id
    if (tagNames != null) {
      val tagIds = resolveTags(tagNames)
      dao.clearNoteTags(id)
      dao.addNoteTags(tagIds.map { NoteTagCrossRef(id, it) })
    }
    id
  }

  suspend fun deleteNote(id: Long) = dao.deleteNote(id)

  suspend fun saveChecklist(item: NoteChecklistItemEntity): Long = db.withTransaction {
    require(item.text.isNotBlank()) { "Checklist text cannot be empty" }
    require(dao.note(item.noteId) != null) { "Note no longer exists" }
    val existing = if (item.id > 0) dao.checklistItem(item.id) else null
    require(item.id == 0L || existing?.noteId == item.noteId) { "Checklist item no longer exists" }
    val now = System.currentTimeMillis()
    val position = if (item.id == 0L) (dao.checklist(item.noteId).maxOfOrNull { it.position } ?: -1) + 1
      else item.position.coerceAtLeast(0)
    val insertedId = dao.saveChecklist(item.copy(text = item.text.trim(), position = position,
      createdAt = existing?.createdAt ?: item.createdAt, updatedAt = now))
    dao.touchNote(item.noteId, now)
    if (item.id == 0L) insertedId else item.id
  }

  suspend fun deleteChecklist(id: Long) = db.withTransaction {
    val item = dao.checklistItem(id) ?: return@withTransaction
    dao.deleteChecklist(id)
    compactChecklist(item.noteId)
    dao.touchNote(item.noteId, System.currentTimeMillis())
  }

  /** Reorder the complete current set atomically; stale editors cannot lose newly added items. */
  suspend fun reorderChecklist(noteId: Long, orderedIds: List<Long>) = db.withTransaction {
    val current = dao.checklist(noteId)
    require(orderedIds.size == current.size && orderedIds.toSet() == current.map { it.id }.toSet()) {
      "Checklist changed. Refresh before reordering."
    }
    val byId = current.associateBy { it.id }
    val now = System.currentTimeMillis()
    orderedIds.forEachIndexed { position, id ->
      dao.saveChecklist(byId.getValue(id).copy(position = position, updatedAt = now))
    }
    dao.touchNote(noteId, now)
  }

  private suspend fun compactChecklist(noteId: Long) {
    dao.checklist(noteId).forEachIndexed { position, item ->
      if (item.position != position) dao.saveChecklist(item.copy(position = position))
    }
  }

  suspend fun saveFolder(folder: NoteFolderEntity): Long = db.withTransaction {
    val name = folder.name.trim()
    require(name.isNotBlank()) { "Folder name cannot be empty" }
    val existing = if (folder.id > 0) dao.folder(folder.id) else null
    require(folder.id == 0L || existing != null) { "Folder no longer exists" }
    val insertedId = dao.saveFolder(folder.copy(name = name,
      createdAt = existing?.createdAt ?: folder.createdAt))
    if (folder.id == 0L) insertedId else folder.id
  }

  suspend fun deleteFolder(id: Long) = dao.deleteFolder(id)

  private suspend fun resolveTags(names: List<String>): List<Long> = names.mapNotNull { raw ->
    raw.trim().removePrefix("#").trim().takeIf { it.isNotBlank() }
  }.distinctBy { it.lowercase(Locale.ROOT) }.map { name ->
    require(name.length <= 80) { "Tag names must be 80 characters or fewer" }
    val normalizedName = name.lowercase(Locale.ROOT)
    dao.tagByName(normalizedName)?.id ?: run {
      val insertedId = dao.insertTag(TagEntity(name = name, normalizedName = normalizedName))
      if (insertedId > 0) insertedId else requireNotNull(dao.tagByName(normalizedName)).id
    }
  }

  private fun escapeSearch(query: String): String =
    query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
}
