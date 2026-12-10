package com.focusly.app.core.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.time.LocalDate

/** Canonical note content is local Markdown; checklist rows have their own stable identities. */
@Entity(
  tableName = "notes",
  foreignKeys = [ForeignKey(entity = NoteFolderEntity::class, parentColumns = ["id"],
    childColumns = ["folderId"], onDelete = ForeignKey.SET_NULL)],
  indices = [Index("folderId"), Index(value = ["isArchived", "isPinned", "updatedAt"])],
)
data class NoteEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String = "",
  val content: String = "",
  val contentFormat: String = "MARKDOWN",
  val noteType: String = "TEXT",
  val backgroundColor: Long = 0xFF1B1E27,
  val folderId: Long? = null,
  val isPinned: Boolean = false,
  val isFavorite: Boolean = false,
  val isLocked: Boolean = false,
  val isArchived: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "note_checklist_items",
  foreignKeys = [ForeignKey(entity = NoteEntity::class, parentColumns = ["id"],
    childColumns = ["noteId"], onDelete = ForeignKey.CASCADE)],
  indices = [Index(value = ["noteId", "position"])],
)
data class NoteChecklistItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val noteId: Long,
  val text: String,
  val isCompleted: Boolean = false,
  val position: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "note_folders")
data class NoteFolderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val color: Long? = null,
  val createdAt: Long = System.currentTimeMillis(),
)

/** Shared with bookmarks. normalizedName is the locale-independent, case-insensitive identity. */
@Entity(tableName = "tags", indices = [Index(value = ["normalizedName"], unique = true)])
data class TagEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val normalizedName: String,
)

@Entity(
  tableName = "note_tags", primaryKeys = ["noteId", "tagId"],
  foreignKeys = [
    ForeignKey(entity = NoteEntity::class, parentColumns = ["id"], childColumns = ["noteId"],
      onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"],
      onDelete = ForeignKey.CASCADE),
  ], indices = [Index("tagId")],
)
data class NoteTagCrossRef(val noteId: Long, val tagId: Long)

@Entity(tableName = "journal_entries", indices = [Index("date")])
data class JournalEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val date: String = LocalDate.now().toString(),
  val title: String? = null,
  val content: String = "",
  val mood: String = "NEUTRAL",
  val isFavorite: Boolean = false,
  val isLocked: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "journal_tags", primaryKeys = ["journalId", "tagId"],
  foreignKeys = [
    ForeignKey(entity = JournalEntryEntity::class, parentColumns = ["id"],
      childColumns = ["journalId"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"],
      onDelete = ForeignKey.CASCADE),
  ], indices = [Index("tagId")],
)
data class JournalTagCrossRef(val journalId: Long, val tagId: Long)

data class NoteWithDetails(
  @Embedded val note: NoteEntity,
  @Relation(parentColumn = "id", entityColumn = "noteId")
  val checklist: List<NoteChecklistItemEntity>,
  @Relation(parentColumn = "id", entityColumn = "id",
    associateBy = Junction(NoteTagCrossRef::class, parentColumn = "noteId", entityColumn = "tagId"))
  val tags: List<TagEntity>,
)

data class JournalWithTags(
  @Embedded val entry: JournalEntryEntity,
  @Relation(parentColumn = "id", entityColumn = "id",
    associateBy = Junction(JournalTagCrossRef::class, parentColumn = "journalId", entityColumn = "tagId"))
  val tags: List<TagEntity>,
)

/** List projections never contain locked body or checklist text. */
data class NoteSummary(
  val id: Long,
  val title: String,
  val content: String,
  val noteType: String,
  val backgroundColor: Long,
  val folderId: Long?,
  val folderName: String?,
  val isPinned: Boolean,
  val isFavorite: Boolean,
  val isLocked: Boolean,
  val isArchived: Boolean,
  val createdAt: Long,
  val updatedAt: Long,
  val checklistCount: Int,
  val completedCount: Int,
  val tagNames: String?,
)

data class JournalSummary(
  val id: Long,
  val date: String,
  val title: String?,
  val content: String,
  val mood: String,
  val isFavorite: Boolean,
  val isLocked: Boolean,
  val createdAt: Long,
  val updatedAt: Long,
  val tagNames: String?,
)
