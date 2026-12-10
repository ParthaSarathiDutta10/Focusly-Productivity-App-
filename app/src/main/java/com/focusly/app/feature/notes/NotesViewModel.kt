package com.focusly.app.feature.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusly.app.core.database.*
import com.focusly.app.core.security.SecurityController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class NotesQuery(val text: String = "", val folderId: Long? = null,
  val filter: NoteFilter = NoteFilter.ALL, val archived: Boolean = false, val page: Int = 0)
data class NoteListRow(val summary: NoteSummary, val preview: String)
data class NotesPage(val rows: List<NoteListRow> = emptyList(), val total: Int = 0, val loaded: Boolean = false)
const val NOTE_PAGE_SIZE = 60

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class NotesViewModel @Inject constructor(val repository: NotesRepository,
  private val security: SecurityController) : ViewModel() {
  private val queryState = MutableStateFlow(NotesQuery())
  val query = queryState.asStateFlow()
  val page = queryState.debounce(180).distinctUntilChanged().flatMapLatest { query ->
    combine(repository.observeNotes(query.text, query.folderId, query.filter, query.archived,
      NOTE_PAGE_SIZE, query.page * NOTE_PAGE_SIZE),
      repository.observeNoteCount(query.text, query.folderId, query.filter, query.archived)) { rows, total ->
      NotesPage(rows.map { NoteListRow(it, NoteFormatting.preview(it.content)) }, total, true)
    }
  }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NotesPage())
  val folders = repository.folders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  private val errorState = MutableStateFlow<String?>(null)
  val error = errorState.asStateFlow()
  private val busyState = MutableStateFlow(false)
  val busy = busyState.asStateFlow()

  fun search(text: String) { queryState.update { it.copy(text = text, page = 0) } }
  fun filter(filter: NoteFilter) { queryState.update { it.copy(filter = filter, page = 0) } }
  fun folder(id: Long?) { queryState.update { it.copy(folderId = id, page = 0) } }
  fun archived(value: Boolean) { queryState.update { it.copy(archived = value, page = 0) } }
  fun page(value: Int) { queryState.update { it.copy(page = value.coerceAtLeast(0)) } }
  fun dismissError() { errorState.value = null }
  fun lockEntry(id: Long) = security.lockArea("note_$id")

  fun create(type: String, color: Long = NotePalette.colors.first(), onCreated: (Long) -> Unit) = action {
    onCreated(repository.saveNote(NoteEntity(noteType = type, backgroundColor = color)))
  }
  fun save(note: NoteEntity, tags: List<String>, onSaved: () -> Unit) = action {
    if (note.isLocked) require(security.canAuthenticate()) { "Set up a device screen lock before making a note private." }
    repository.saveNote(note, tags)
    onSaved()
  }
  fun update(id: Long, change: (NoteEntity) -> NoteEntity) = action {
    repository.note(id)?.let { repository.saveNote(change(it)) }
  }
  fun delete(id: Long, onDeleted: () -> Unit) = action { repository.deleteNote(id); onDeleted() }
  fun saveChecklist(item: NoteChecklistItemEntity, onSaved: () -> Unit = {}) = action {
    repository.saveChecklist(item); onSaved()
  }
  fun deleteChecklist(id: Long) = action { repository.deleteChecklist(id) }
  fun moveChecklist(noteId: Long, rows: List<NoteChecklistItemEntity>, index: Int, offset: Int) = action {
    val target = index + offset
    if (index in rows.indices && target in rows.indices) {
      val ids = rows.map { it.id }.toMutableList()
      val moved = ids.removeAt(index)
      ids.add(target, moved)
      repository.reorderChecklist(noteId, ids)
    }
  }
  fun saveFolder(folder: NoteFolderEntity, onSaved: () -> Unit = {}) = action {
    repository.saveFolder(folder); onSaved()
  }
  fun deleteFolder(id: Long) = action {
    repository.deleteFolder(id)
    if (queryState.value.folderId == id) folder(null)
  }
  private fun action(block: suspend () -> Unit) {
    if (busyState.value) return
    viewModelScope.launch {
      busyState.value = true
      errorState.value = null
      try { block() } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        errorState.value = e.message ?: "Could not update notes. Try again."
      } finally { busyState.value = false }
    }
  }
}
