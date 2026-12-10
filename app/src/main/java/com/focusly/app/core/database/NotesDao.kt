package com.focusly.app.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NotesDao {
  @Query("""
    SELECT n.id,n.title,CASE WHEN n.isLocked THEN '' ELSE substr(n.content,1,320) END AS content,
      n.noteType,n.backgroundColor,n.folderId,f.name AS folderName,n.isPinned,n.isFavorite,
      n.isLocked,n.isArchived,n.createdAt,n.updatedAt,
      (SELECT COUNT(*) FROM note_checklist_items c WHERE c.noteId=n.id) AS checklistCount,
      (SELECT COUNT(*) FROM note_checklist_items c WHERE c.noteId=n.id AND c.isCompleted=1) AS completedCount,
      (SELECT group_concat(t.name, ', ') FROM tags t JOIN note_tags nt ON nt.tagId=t.id
        WHERE nt.noteId=n.id) AS tagNames
    FROM notes n LEFT JOIN note_folders f ON f.id=n.folderId
    WHERE n.isArchived=:archived AND (:folderId IS NULL OR n.folderId=:folderId)
      AND (:filter='ALL' OR (:filter='PINNED' AND n.isPinned=1)
        OR (:filter='FAVORITES' AND n.isFavorite=1) OR (:filter='CHECKLIST' AND
          (n.noteType='CHECKLIST' OR EXISTS(SELECT 1 FROM note_checklist_items c WHERE c.noteId=n.id))))
      AND (:query='' OR n.title LIKE '%' || :query || '%' ESCAPE '\'
        OR (n.isLocked=0 AND n.content LIKE '%' || :query || '%' ESCAPE '\')
        OR f.name LIKE '%' || :query || '%' ESCAPE '\'
        OR EXISTS(SELECT 1 FROM tags t JOIN note_tags nt ON nt.tagId=t.id
          WHERE nt.noteId=n.id AND t.name LIKE '%' || :query || '%' ESCAPE '\')
        OR (n.isLocked=0 AND EXISTS(SELECT 1 FROM note_checklist_items c WHERE c.noteId=n.id
          AND c.text LIKE '%' || :query || '%' ESCAPE '\')))
    ORDER BY n.isPinned DESC,n.updatedAt DESC,n.id DESC
    LIMIT :limit OFFSET :offset
  """)
  fun observeNotes(query: String, folderId: Long?, filter: String, archived: Boolean,
    limit: Int = 80, offset: Int = 0): Flow<List<NoteSummary>>

  @Query("""
    SELECT COUNT(*) FROM notes n LEFT JOIN note_folders f ON f.id=n.folderId
    WHERE n.isArchived=:archived AND (:folderId IS NULL OR n.folderId=:folderId)
      AND (:filter='ALL' OR (:filter='PINNED' AND n.isPinned=1)
        OR (:filter='FAVORITES' AND n.isFavorite=1) OR (:filter='CHECKLIST' AND
          (n.noteType='CHECKLIST' OR EXISTS(SELECT 1 FROM note_checklist_items c WHERE c.noteId=n.id))))
      AND (:query='' OR n.title LIKE '%' || :query || '%' ESCAPE '\'
        OR (n.isLocked=0 AND n.content LIKE '%' || :query || '%' ESCAPE '\')
        OR f.name LIKE '%' || :query || '%' ESCAPE '\'
        OR EXISTS(SELECT 1 FROM tags t JOIN note_tags nt ON nt.tagId=t.id
          WHERE nt.noteId=n.id AND t.name LIKE '%' || :query || '%' ESCAPE '\')
        OR (n.isLocked=0 AND EXISTS(SELECT 1 FROM note_checklist_items c WHERE c.noteId=n.id
          AND c.text LIKE '%' || :query || '%' ESCAPE '\')))
  """)
  fun observeNoteCount(query: String, folderId: Long?, filter: String, archived: Boolean): Flow<Int>

  @Transaction
  @Query("SELECT * FROM notes WHERE id=:id")
  fun observeNote(id: Long): Flow<NoteWithDetails?>

  @Query("SELECT * FROM notes WHERE id=:id") suspend fun note(id: Long): NoteEntity?
  @Query("SELECT * FROM notes ORDER BY id") suspend fun allNotes(): List<NoteEntity>
  @Upsert suspend fun saveNote(note: NoteEntity): Long
  @Query("DELETE FROM notes WHERE id=:id") suspend fun deleteNote(id: Long)
  @Query("UPDATE notes SET updatedAt=:updatedAt WHERE id=:id")
  suspend fun touchNote(id: Long, updatedAt: Long)

  @Query("SELECT * FROM note_checklist_items WHERE noteId=:noteId ORDER BY position,id")
  suspend fun checklist(noteId: Long): List<NoteChecklistItemEntity>
  @Query("SELECT * FROM note_checklist_items WHERE id=:id")
  suspend fun checklistItem(id: Long): NoteChecklistItemEntity?
  @Query("SELECT * FROM note_checklist_items ORDER BY noteId,position,id")
  suspend fun allChecklist(): List<NoteChecklistItemEntity>
  @Upsert suspend fun saveChecklist(item: NoteChecklistItemEntity): Long
  @Query("DELETE FROM note_checklist_items WHERE id=:id") suspend fun deleteChecklist(id: Long)

  @Query("SELECT * FROM note_folders ORDER BY name COLLATE NOCASE,id")
  fun observeFolders(): Flow<List<NoteFolderEntity>>
  @Query("SELECT * FROM note_folders WHERE id=:id") suspend fun folder(id: Long): NoteFolderEntity?
  @Query("SELECT * FROM note_folders ORDER BY id") suspend fun allFolders(): List<NoteFolderEntity>
  @Upsert suspend fun saveFolder(folder: NoteFolderEntity): Long
  // SET NULL preserves notes and their body when a folder is removed.
  @Query("DELETE FROM note_folders WHERE id=:id") suspend fun deleteFolder(id: Long)

  @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE,id") fun observeTags(): Flow<List<TagEntity>>
  @Query("SELECT * FROM tags ORDER BY id") suspend fun allTags(): List<TagEntity>
  @Query("SELECT * FROM tags WHERE normalizedName=:normalizedName LIMIT 1")
  suspend fun tagByName(normalizedName: String): TagEntity?
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertTag(tag: TagEntity): Long
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addNoteTags(tags: List<NoteTagCrossRef>)
  @Query("DELETE FROM note_tags WHERE noteId=:noteId") suspend fun clearNoteTags(noteId: Long)
  @Query("SELECT * FROM note_tags ORDER BY noteId,tagId") suspend fun allNoteTags(): List<NoteTagCrossRef>

  @Query("""
    SELECT j.id,j.date,j.title,CASE WHEN j.isLocked THEN '' ELSE substr(j.content,1,640) END AS content,
      j.mood,j.isFavorite,j.isLocked,j.createdAt,j.updatedAt,
      (SELECT group_concat(t.name, ', ') FROM tags t JOIN journal_tags jt ON jt.tagId=t.id
        WHERE jt.journalId=j.id) AS tagNames
    FROM journal_entries j
    WHERE j.date>=:from AND j.date<=:to AND (:favoritesOnly=0 OR j.isFavorite=1)
      AND (:query='' OR j.title LIKE '%' || :query || '%' ESCAPE '\'
        OR (j.isLocked=0 AND j.content LIKE '%' || :query || '%' ESCAPE '\')
        OR EXISTS(SELECT 1 FROM tags t JOIN journal_tags jt ON jt.tagId=t.id
          WHERE jt.journalId=j.id AND t.name LIKE '%' || :query || '%' ESCAPE '\'))
    ORDER BY j.date DESC,j.updatedAt DESC,j.id DESC
    LIMIT :limit OFFSET :offset
  """)
  fun observeJournal(from: String, to: String, query: String, favoritesOnly: Boolean,
    limit: Int = 80, offset: Int = 0): Flow<List<JournalSummary>>

  @Query("""
    SELECT COUNT(*) FROM journal_entries j
    WHERE j.date>=:from AND j.date<=:to AND (:favoritesOnly=0 OR j.isFavorite=1)
      AND (:query='' OR j.title LIKE '%' || :query || '%' ESCAPE '\'
        OR (j.isLocked=0 AND j.content LIKE '%' || :query || '%' ESCAPE '\')
        OR EXISTS(SELECT 1 FROM tags t JOIN journal_tags jt ON jt.tagId=t.id
          WHERE jt.journalId=j.id AND t.name LIKE '%' || :query || '%' ESCAPE '\'))
  """)
  fun observeJournalCount(from: String, to: String, query: String, favoritesOnly: Boolean): Flow<Int>

  @Query("""SELECT j.date,j.mood,(SELECT COUNT(*) FROM journal_entries c WHERE c.date=j.date) AS entryCount
    FROM journal_entries j WHERE j.date>=:from AND j.date<=:to AND j.id=(
      SELECT latest.id FROM journal_entries latest WHERE latest.date=j.date ORDER BY latest.updatedAt DESC,latest.id DESC LIMIT 1)
    ORDER BY j.date""")
  fun observeJournalDays(from: String, to: String): Flow<List<JournalDayMood>>

  @Query("SELECT mood,COUNT(*) AS count FROM journal_entries WHERE date>=:from AND date<=:to GROUP BY mood")
  fun observeMoodCounts(from: String, to: String): Flow<List<JournalMoodCount>>

  @Transaction
  @Query("SELECT * FROM journal_entries WHERE id=:id")
  fun observeJournalEntry(id: Long): Flow<JournalWithTags?>
  @Query("SELECT * FROM journal_entries WHERE id=:id") suspend fun journalEntry(id: Long): JournalEntryEntity?
  @Query("SELECT * FROM journal_entries ORDER BY id") suspend fun allJournal(): List<JournalEntryEntity>
  @Upsert suspend fun saveJournal(entry: JournalEntryEntity): Long
  @Query("DELETE FROM journal_entries WHERE id=:id") suspend fun deleteJournal(id: Long)
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addJournalTags(tags: List<JournalTagCrossRef>)
  @Query("DELETE FROM journal_tags WHERE journalId=:journalId") suspend fun clearJournalTags(journalId: Long)
  @Query("SELECT * FROM journal_tags ORDER BY journalId,tagId")
  suspend fun allJournalTags(): List<JournalTagCrossRef>
}

data class JournalDayMood(val date: String, val mood: String, val entryCount: Int)
data class JournalMoodCount(val mood: String, val count: Int)
