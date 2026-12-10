package com.focusly.app.feature.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusly.app.core.database.NoteSummary
import com.focusly.app.core.designsystem.*
import com.focusly.app.core.security.SecurityGate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun NotesScreen(onBack: () -> Unit, quickCreate: Boolean = false,
  viewModel: NotesViewModel = hiltViewModel(), onQuickConsumed:()->Unit={}) {
  val page by viewModel.page.collectAsStateWithLifecycle()
  val query by viewModel.query.collectAsStateWithLifecycle()
  val folders by viewModel.folders.collectAsStateWithLifecycle()
  val error by viewModel.error.collectAsStateWithLifecycle()
  val busy by viewModel.busy.collectAsStateWithLifecycle()
  var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
  var selectedPrivate by rememberSaveable { mutableStateOf(false) }
  var foldersOpen by remember { mutableStateOf(false) }
  var createMenu by remember { mutableStateOf(false) }
  var defaultColor by rememberSaveable { mutableLongStateOf(NotePalette.colors.first()) }
  var quickConsumed by rememberSaveable { mutableStateOf(false) }
  fun closeEditor() {
    selectedId?.let(viewModel::lockEntry)
    selectedId = null
    selectedPrivate = false
  }
  fun open(note: NoteSummary) { selectedId = note.id; selectedPrivate = note.isLocked }
  LaunchedEffect(quickCreate) {
    if(!quickCreate) quickConsumed=false
    if (quickCreate && !quickConsumed) {
      quickConsumed = true
      viewModel.create("TEXT", defaultColor) { selectedId = it; selectedPrivate = false;onQuickConsumed() }
    }
  }
  LaunchedEffect(page.total, page.loaded) {
    if (page.loaded && query.page > 0 && query.page * NOTE_PAGE_SIZE >= page.total)
      viewModel.page(((page.total - 1).coerceAtLeast(0)) / NOTE_PAGE_SIZE)
  }
  BackHandler(selectedId != null) { closeEditor() }
  val id = selectedId
  if (id != null) {
    DisposableEffect(id) { onDispose { viewModel.lockEntry(id) } }
    if (selectedPrivate) SecurityGate("note_$id", force = true, onBack = ::closeEditor) {
      NoteEditor(id, viewModel, ::closeEditor)
    } else NoteEditor(id, viewModel, ::closeEditor)
    NotesError(error, viewModel::dismissError)
    return
  }
  Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().testTag("notes-list"),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 95.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)) {
      item("header") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to Home") }
          Column(Modifier.weight(1f)) {
            Text("Notes", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            Text("Your thoughts, kept on your device", fontSize = 11.sp, color = TextMuted)
          }
          IconButton({ foldersOpen = true }) { Icon(Icons.Outlined.CreateNewFolder, "Manage folders", tint = Purple) }
        }
      }
      item("tabs") {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(5.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Pill("Notes", selected = true)
          Pill("Checklists", selected = query.filter == NoteFilter.CHECKLIST,
            onClick = { viewModel.filter(if (query.filter == NoteFilter.CHECKLIST) NoteFilter.ALL else NoteFilter.CHECKLIST) })
        }
      }
      item("search") {
        OutlinedTextField(query.text, viewModel::search, Modifier.fillMaxWidth().testTag("notes-search"),
          placeholder = { Text("Search notes, tags, checklists, folders…", fontSize = 12.sp) },
          singleLine = true, shape = RoundedCornerShape(18.dp),
          leadingIcon = { Icon(Icons.Outlined.Search, null, tint = TextMuted) },
          trailingIcon = { if (query.text.isNotBlank()) IconButton({ viewModel.search("") }) { Icon(Icons.Outlined.Close, "Clear search") } })
      }
      item("filters") {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
          Pill("All Notes", selected = query.filter == NoteFilter.ALL && query.folderId == null && !query.archived,
            onClick = { viewModel.filter(NoteFilter.ALL); viewModel.folder(null); viewModel.archived(false) })
          Pill("Pinned", selected = query.filter == NoteFilter.PINNED,
            onClick = { viewModel.filter(if (query.filter == NoteFilter.PINNED) NoteFilter.ALL else NoteFilter.PINNED) })
          Pill("Favorites", selected = query.filter == NoteFilter.FAVORITES,
            onClick = { viewModel.filter(if (query.filter == NoteFilter.FAVORITES) NoteFilter.ALL else NoteFilter.FAVORITES) })
          folders.forEach { folder ->
            Pill(folder.name, selected = query.folderId == folder.id,
              onClick = { viewModel.folder(if (query.folderId == folder.id) null else folder.id) })
          }
          Pill("Archived", selected = query.archived, onClick = { viewModel.archived(!query.archived) })
        }
      }
      item("tints") { NoteTintPicker(defaultColor) { defaultColor = it } }
      item("count") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text(if (query.archived) "ARCHIVED" else if (query.filter == NoteFilter.PINNED) "PINNED" else "YOUR NOTES",
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          Text("${page.total} ${if (page.total == 1) "note" else "notes"} · Updated recently", fontSize = 10.sp, color = TextMuted)
        }
      }
      if (!page.loaded) item("loading") { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Purple) }
      if (page.loaded && page.total == 0) item("empty") {
        EmptyState(if (query.text.isBlank()) "Make space for your ideas" else "No matching notes",
          if (query.text.isBlank()) "Write a quick note or keep a checklist." else "Try another title, tag, folder or phrase.",
          "New note", { viewModel.create("TEXT", defaultColor) { selectedId = it } })
      }
      items(page.rows, key = { "note-${it.summary.id}" }) { row ->
        NoteListCard(row, { open(row.summary) },
          { viewModel.update(row.summary.id) { it.copy(isPinned = !it.isPinned) } },
          { viewModel.update(row.summary.id) { it.copy(isFavorite = !it.isFavorite) } },
          { viewModel.update(row.summary.id) { it.copy(isArchived = !it.isArchived) } })
      }
      if (page.total > NOTE_PAGE_SIZE) item("paging") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          TextButton({ viewModel.page(query.page - 1) }, enabled = query.page > 0) { Text("Previous") }
          Text("${query.page * NOTE_PAGE_SIZE + 1}–${minOf((query.page + 1) * NOTE_PAGE_SIZE, page.total)} / ${page.total}",
            color = TextMuted, fontSize = 11.sp)
          TextButton({ viewModel.page(query.page + 1) }, enabled = (query.page + 1) * NOTE_PAGE_SIZE < page.total) { Text("Load next") }
        }
      }
    }
    Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
      Button({ createMenu = true }, enabled = !busy, modifier = Modifier.widthIn(min = 200.dp).height(52.dp),
        shape = RoundedCornerShape(28.dp), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
        Icon(Icons.Outlined.EditNote, null); Text("  New Note", fontWeight = FontWeight.SemiBold)
      }
      DropdownMenu(createMenu, { createMenu = false }) {
        DropdownMenuItem(text = { Text("Quick note") }, leadingIcon = { Icon(Icons.Outlined.Description, null) },
          onClick = { createMenu = false; viewModel.create("TEXT", defaultColor) { selectedId = it } })
        DropdownMenuItem(text = { Text("Checklist") }, leadingIcon = { Icon(Icons.Outlined.Checklist, null) },
          onClick = { createMenu = false; viewModel.create("CHECKLIST", defaultColor) { selectedId = it } })
      }
    }
    if (foldersOpen) FolderManager(folders, viewModel) { foldersOpen = false }
    NotesError(error, viewModel::dismissError)
  }
}

@Composable
private fun NoteListCard(row: NoteListRow, onOpen: () -> Unit, onPin: () -> Unit,
  onFavorite: () -> Unit, onArchive: () -> Unit) {
  val note = row.summary
  var menu by remember(note.id) { mutableStateOf(false) }
  AppCard(Modifier.fillMaxWidth().clickable(onClick = onOpen).testTag("note-${note.id}"), Color(note.backgroundColor)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Purple.copy(alpha = .15f)), contentAlignment = Alignment.Center) {
        Icon(if (note.isLocked) Icons.Outlined.Lock else if (note.noteType == "CHECKLIST") Icons.Outlined.Checklist else Icons.Outlined.Description,
          null, tint = Purple, modifier = Modifier.size(21.dp))
      }
      Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
        if (note.folderName != null) Text(note.folderName, color = Blue, fontSize = 10.sp, maxLines = 1)
        Text(note.title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
      if (note.isPinned) Icon(Icons.Outlined.PushPin, "Pinned", tint = Peach, modifier = Modifier.size(17.dp))
      if (note.isFavorite) Icon(Icons.Outlined.Star, "Favorite", tint = Peach, modifier = Modifier.size(17.dp))
      Box {
        IconButton({ menu = true }, Modifier.size(28.dp)) { Icon(Icons.Outlined.MoreVert, "Note options", tint = TextMuted) }
        DropdownMenu(menu, { menu = false }) {
          DropdownMenuItem(text = { Text(if (note.isPinned) "Unpin" else "Pin note") }, onClick = { menu = false; onPin() })
          DropdownMenuItem(text = { Text(if (note.isFavorite) "Remove favorite" else "Favorite") }, onClick = { menu = false; onFavorite() })
          DropdownMenuItem(text = { Text(if (note.isArchived) "Restore to notes" else "Archive") }, onClick = { menu = false; onArchive() })
          DropdownMenuItem(text = { Text(if (note.isLocked) "Unlock and edit" else "Open and edit") }, onClick = { menu = false; onOpen() })
        }
      }
    }
    if (note.isLocked) {
      Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bg.copy(alpha = .3f)).padding(13.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Outlined.Fingerprint, null, tint = Purple)
        Text("Private note", fontWeight = FontWeight.Medium, fontSize = 12.sp)
        Text("Unlock with device authentication", color = TextMuted, fontSize = 11.sp)
      }
    } else {
      if (row.preview.isNotBlank()) Text(row.preview, color = TextMuted, fontSize = 13.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
      if (note.checklistCount > 0) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Checklist progress", color = TextMuted, fontSize = 10.sp)
          Text("${note.completedCount}/${note.checklistCount}", color = Blue, fontSize = 11.sp)
        }
        LinearProgressIndicator(progress = { note.completedCount.toFloat() / note.checklistCount },
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)), color = Blue, trackColor = Bg)
      }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(note.tagNames?.takeIf { it.isNotBlank() }?.let { "#${it.replace(", ", "  #")}" } ?: "Saved locally",
        color = Purple, fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(noteRelativeTime(note.updatedAt), color = TextMuted, fontSize = 10.sp)
    }
  }
}

internal fun noteRelativeTime(timestamp: Long): String {
  val time = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
  return when (time.toLocalDate()) {
    LocalDate.now() -> "Today, ${time.format(DateTimeFormatter.ofPattern("h:mm a"))}"
    LocalDate.now().minusDays(1) -> "Yesterday"
    else -> time.format(DateTimeFormatter.ofPattern("MMM d"))
  }
}
