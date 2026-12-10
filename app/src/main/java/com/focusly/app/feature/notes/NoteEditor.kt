package com.focusly.app.feature.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map

@Composable
internal fun NoteEditor(id: Long, vm: NotesViewModel, onBack: () -> Unit) {
  val flow = remember(id, vm) { vm.repository.observeNote(id).map { true to it } }
  val state by flow.collectAsStateWithLifecycle(initialValue = false to null)
  val current = state.second
  if (!state.first) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(color = Purple)
  } else if (current == null) Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
    EmptyState("Note no longer exists", "Return to your notes to open another item.", "Back to notes", onBack)
  } else key(id) { NoteEditorContent(current, vm, onBack) }
}

@Composable
private fun NoteEditorContent(detail: NoteWithDetails, vm: NotesViewModel, onBack: () -> Unit) {
  val id = detail.note.id
  val original = remember(id) { detail.note }
  val originalTags = remember(id) { detail.tags.map { it.name }.joinToString(", ") }
  var title by rememberSaveable(id) { mutableStateOf(original.title) }
  var body by rememberSaveable(id, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(original.content)) }
  var tagText by rememberSaveable(id) { mutableStateOf(originalTags) }
  var folderId by rememberSaveable(id) { mutableStateOf(original.folderId) }
  var color by rememberSaveable(id) { mutableLongStateOf(original.backgroundColor) }
  var pinned by rememberSaveable(id) { mutableStateOf(original.isPinned) }
  var favorite by rememberSaveable(id) { mutableStateOf(original.isFavorite) }
  var locked by rememberSaveable(id) { mutableStateOf(original.isLocked) }
  var archived by rememberSaveable(id) { mutableStateOf(original.isArchived) }
  var type by rememberSaveable(id) { mutableStateOf(original.noteType) }
  var preview by rememberSaveable(id) { mutableStateOf(false) }
  var folderMenu by remember { mutableStateOf(false) }
  var foldersOpen by remember { mutableStateOf(false) }
  var checklistDialog by remember { mutableStateOf(false) }
  var checklistEditing by remember { mutableStateOf<NoteChecklistItemEntity?>(null) }
  var checklistText by remember { mutableStateOf("") }
  var deleting by remember { mutableStateOf(false) }
  var discard by remember { mutableStateOf(false) }
  val folders by vm.folders.collectAsStateWithLifecycle()
  val busy by vm.busy.collectAsStateWithLifecycle()
  val dirty by remember { derivedStateOf {
    title != original.title || body.text != original.content || tagText != originalTags ||
      folderId != original.folderId || color != original.backgroundColor || pinned != original.isPinned ||
      favorite != original.isFavorite || locked != original.isLocked || archived != original.isArchived || type != original.noteType
  } }
  val words by produceState(0, body.text) { value = withContext(Dispatchers.Default) { NoteFormatting.wordCount(body.text) } }
  LaunchedEffect(detail.note.folderId) {
    if (detail.note.folderId == null && original.folderId != null && folderId == original.folderId)
      folderId = null
  }
  fun currentNote() = original.copy(title = title, content = body.text, folderId = folderId,
    backgroundColor = color, isPinned = pinned, isFavorite = favorite, isLocked = locked,
    isArchived = archived, noteType = type)
  fun tags() = tagText.split(',').map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }
  fun save() { vm.save(currentNote(), tags(), onBack) }
  fun requestBack() { if (dirty) discard = true else onBack() }
  BackHandler { requestBack() }

  LazyColumn(Modifier.fillMaxSize().testTag("note-editor"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 25.dp),
    verticalArrangement = Arrangement.spacedBy(13.dp)) {
    item("header") {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(::requestBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to notes") }
        Column(Modifier.weight(1f)) {
          Text(if (locked) "Private Note" else "Note editor", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
          Text(if (dirty) "Unsaved changes" else "Saved on your device", color = TextMuted, fontSize = 10.sp)
        }
        IconButton({ pinned = !pinned }) { Icon(Icons.Outlined.PushPin, if (pinned) "Unpin note" else "Pin note", tint = if (pinned) Peach else TextMuted) }
        TextButton(::save, enabled = !busy, modifier = Modifier.testTag("note-save")) { Text("Done", color = Purple) }
      }
    }
    item("tint") { NoteTintPicker(color) { color = it } }
    item("folder") {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
          OutlinedButton({ folderMenu = true }, shape = RoundedCornerShape(22.dp)) {
            Icon(Icons.Outlined.Folder, null, Modifier.size(17.dp), tint = Peach)
            Text(" ${folders.find { it.id == folderId }?.name ?: "Unfiled"}", fontSize = 12.sp)
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(16.dp))
          }
          DropdownMenu(folderMenu, { folderMenu = false }) {
            DropdownMenuItem(text = { Text("Unfiled") }, onClick = { folderId = null; folderMenu = false })
            folders.forEach { folder ->
              DropdownMenuItem(text = { Text(folder.name) }, onClick = { folderId = folder.id; folderMenu = false })
            }
            DropdownMenuItem(text = { Text("Manage folders…") }, onClick = { folderMenu = false; foldersOpen = true })
          }
        }
        Text(noteRelativeTime(detail.note.updatedAt), color = TextMuted, fontSize = 10.sp)
      }
      OutlinedTextField(tagText, { tagText = it }, Modifier.fillMaxWidth().testTag("note-tags"),
        label = { Text("Tags", fontSize = 12.sp) }, placeholder = { Text("Study, Work, Ideas") },
        supportingText = { Text("Separate tags with commas", fontSize = 10.sp) }, singleLine = true,
        shape = RoundedCornerShape(14.dp))
    }
    item("title") {
      OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth().testTag("note-title"),
        placeholder = { Text("Note title") }, textStyle = MaterialTheme.typography.titleLarge,
        shape = RoundedCornerShape(14.dp))
    }
    item("mode") {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Write", selected = !preview, onClick = { preview = false })
        Pill("Live preview", selected = preview, onClick = { preview = true })
        Pill("Checklist", selected = type == "CHECKLIST", onClick = { type = if (type == "CHECKLIST") "TEXT" else "CHECKLIST" })
      }
    }
    item("body") {
      AppCard(Modifier.fillMaxWidth(), Color(color)) {
        if (preview) MarkdownPreview(body.text, Modifier.fillMaxWidth())
        else {
          OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth().testTag("note-content"),
            placeholder = { Text("Write thoughts, protocols, or commands…", fontSize = 13.sp) },
            minLines = 8, maxLines = 18, shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp))
          MarkdownToolbar(body) { body = it }
        }
        Text("$words words  |  ${body.text.length} characters  ·  Markdown", fontSize = 10.sp, color = TextMuted)
      }
    }
    if (type == "CHECKLIST" || detail.checklist.isNotEmpty()) item("checklist-header") {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Checklist", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Pill("${detail.checklist.count { it.isCompleted }} / ${detail.checklist.size}", color = Peach)
      }
    }
    itemsIndexed(detail.checklist, key = { _, item -> "check-${item.id}" }) { index, item ->
      Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Card).padding(horizontal = 5.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(item.isCompleted, { vm.saveChecklist(item.copy(isCompleted = it)) }, enabled = !busy)
        Text(item.text, color = if (item.isCompleted) TextMuted else TextPrimary, fontSize = 13.sp,
          textDecoration = if (item.isCompleted) TextDecoration.LineThrough else null,
          modifier = Modifier.weight(1f).clickable {
            checklistEditing = item; checklistText = item.text; checklistDialog = true
          }.padding(vertical = 7.dp))
        Column {
          IconButton({ vm.moveChecklist(id, detail.checklist, index, -1) }, enabled = !busy && index > 0,
            modifier = Modifier.size(26.dp)) { Icon(Icons.Outlined.KeyboardArrowUp, "Move checklist item up", modifier = Modifier.size(20.dp)) }
          IconButton({ vm.moveChecklist(id, detail.checklist, index, 1) }, enabled = !busy && index < detail.checklist.lastIndex,
            modifier = Modifier.size(26.dp)) { Icon(Icons.Outlined.KeyboardArrowDown, "Move checklist item down", modifier = Modifier.size(20.dp)) }
        }
        IconButton({ vm.deleteChecklist(item.id) }, enabled = !busy, modifier = Modifier.size(30.dp)) {
          Icon(Icons.Outlined.DeleteOutline, "Delete checklist item", tint = TextMuted, modifier = Modifier.size(18.dp))
        }
      }
    }
    item("checklist-add") {
      TextButton({ checklistEditing = null; checklistText = ""; checklistDialog = true }) {
        Icon(Icons.Outlined.AddCircleOutline, null, Modifier.size(18.dp)); Text("  Add checklist item", fontSize = 13.sp)
      }
    }
    item("settings") {
      AppCard(Modifier.fillMaxWidth()) {
        ToggleRow("Favorite", "Keep this note in your Favorites filter", favorite) { favorite = it }
        ToggleRow("Private note", "Require device authentication before opening", locked) { locked = it }
        ToggleRow("Archive", "Keep the note out of the active list", archived) { archived = it }
      }
    }
    item("export") {
      Text("EXPORT CURRENT NOTE", color = TextMuted, fontSize = 11.sp)
      val exportDetail = detail.copy(note = currentNote(), tags = tags().map { TagEntity(name = it, normalizedName = it.lowercase(Locale.ROOT)) })
      NoteExportActions(title, { NoteExport.markdown(exportDetail) }, { NoteExport.csv(it, exportDetail) })
    }
    item("save") {
      PrimaryButton(if (busy) "Saving…" else "Save note", ::save, enabled = !busy, modifier = Modifier.testTag("note-save-button"))
      TextButton({ deleting = true }, Modifier.fillMaxWidth()) { Text("Delete note", color = Rose) }
    }
  }
  if (foldersOpen) FolderManager(folders, vm) { foldersOpen = false }
  if (checklistDialog) AlertDialog(onDismissRequest = { checklistDialog = false },
    title = { Text(if (checklistEditing == null) "New checklist item" else "Edit checklist item") },
    text = { OutlinedTextField(checklistText, { checklistText = it }, Modifier.fillMaxWidth().testTag("note-checklist-text"), label = { Text("Item") }) },
    confirmButton = { TextButton({
      vm.saveChecklist((checklistEditing ?: NoteChecklistItemEntity(noteId = id, text = "")).copy(text = checklistText)) { checklistDialog = false }
    }, enabled = checklistText.isNotBlank() && !busy) { Text("Save item") } },
    dismissButton = { TextButton({ checklistDialog = false }) { Text("Cancel") } })
  if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete this note?") },
    text = { Text("The note and its checklist will be permanently removed from this device.") },
    confirmButton = { TextButton({ vm.delete(id, onBack) }, enabled = !busy) { Text("Delete", color = Rose) } },
    dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
  if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Save your changes?") },
    text = { Text("Your title, body, tags and note settings have unsaved changes. Checklist changes are already saved.") },
    confirmButton = { TextButton({ discard = false; save() }, enabled = !busy) { Text("Save") } },
    dismissButton = { Row {
      TextButton({ discard = false }) { Text("Keep editing") }
      TextButton({ discard = false; onBack() }) { Text("Discard", color = Rose) }
    } })
}
