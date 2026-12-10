@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.focusly.app.feature.notes

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import com.focusly.app.core.export.CsvWriter
import com.focusly.app.core.export.DocumentFiles
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun NoteTintPicker(selected: Long, onSelect: (Long) -> Unit) {
  AppCard(Modifier.fillMaxWidth(), color = CardRaised.copy(alpha = .6f)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text("Note Canvas Mood Tint", color = TextPrimary, fontSize = 12.sp)
      Text("7 dark canvases", color = TextMuted, fontSize = 10.sp)
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      NotePalette.colors.forEachIndexed { index, color ->
        Box(Modifier.size(32.dp).clip(CircleShape).background(Color(color))
          .border(if (selected == color) 2.dp else 1.dp, if (selected == color) Purple else TextMuted.copy(alpha = .3f), CircleShape)
          .clickable { onSelect(color) }, contentAlignment = Alignment.Center) {
          if (selected == color) Icon(Icons.Outlined.Check, "${NotePalette.names[index]} selected",
            tint = TextPrimary, modifier = Modifier.size(17.dp))
          else Box(Modifier.size(7.dp).background(TextMuted, CircleShape))
        }
      }
    }
  }
}

@Composable
internal fun MarkdownToolbar(value: TextFieldValue, onChange: (TextFieldValue) -> Unit) {
  Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardRaised)
    .horizontalScroll(rememberScrollState()).padding(4.dp),
    verticalAlignment = Alignment.CenterVertically) {
    listOf("H1" to MarkdownAction.HEADING_1, "H2" to MarkdownAction.HEADING_2,
      "B" to MarkdownAction.BOLD, "I" to MarkdownAction.ITALIC, "U" to MarkdownAction.UNDERLINE,
      "S" to MarkdownAction.STRIKETHROUGH, "•" to MarkdownAction.BULLET,
      "1." to MarkdownAction.NUMBERED, "☑" to MarkdownAction.CHECKBOX,
      "❞" to MarkdownAction.QUOTE, "</>" to MarkdownAction.CODE, "↗" to MarkdownAction.LINK).forEach { (label, action) ->
      TextButton({
        val changed = NoteFormatting.apply(value.text, value.selection.start, value.selection.end, action)
        onChange(TextFieldValue(changed.text, TextRange(changed.selectionStart, changed.selectionEnd)))
      }, modifier = Modifier.widthIn(min = 42.dp), contentPadding = PaddingValues(8.dp)) {
        Text(label, fontSize = 13.sp, color = Purple,
          fontWeight = if (action == MarkdownAction.BOLD) FontWeight.Bold else FontWeight.Medium,
          fontStyle = if (action == MarkdownAction.ITALIC) FontStyle.Italic else FontStyle.Normal,
          textDecoration = if (action == MarkdownAction.UNDERLINE) TextDecoration.Underline else null)
      }
    }
  }
}

internal data class MarkdownPreviewLine(val kind: String, val content: String)
internal data class MarkdownPreviewState(val lines: List<MarkdownPreviewLine>, val truncated: Boolean)

@Composable
internal fun MarkdownPreview(markdown: String, modifier: Modifier = Modifier) {
  val parsed by produceState<MarkdownPreviewState?>(null, markdown) {
    value = withContext(Dispatchers.Default) {
      var code = false
      val source = markdown.lineSequence().take(2001).toList()
      val lines = source.take(2000).map { fullLine ->
        val line = fullLine.take(4000)
        when {
          line.startsWith("```") -> { code = !code; MarkdownPreviewLine("SPACE", "") }
          code -> MarkdownPreviewLine("CODE", line)
          line.startsWith("## ") -> MarkdownPreviewLine("H2", line.removePrefix("## "))
          line.startsWith("# ") -> MarkdownPreviewLine("H1", line.removePrefix("# "))
          line.startsWith("> ") -> MarkdownPreviewLine("QUOTE", line.removePrefix("> "))
          line.startsWith("- [x] ", true) -> MarkdownPreviewLine("TEXT", "☑ ${line.substring(6)}")
          line.startsWith("- [ ] ") -> MarkdownPreviewLine("TEXT", "☐ ${line.substring(6)}")
          line.startsWith("- ") -> MarkdownPreviewLine("TEXT", "• ${line.substring(2)}")
          else -> MarkdownPreviewLine("TEXT", line)
        }
      }
      MarkdownPreviewState(lines, source.size > 2000 || source.any { it.length > 4000 })
    }
  }
  Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
    val state = parsed
    if (state == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Purple)
    else if (markdown.isEmpty()) Text("Your formatted note appears here.", color = TextMuted, fontSize = 13.sp)
    else LazyColumn(Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 420.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp)) {
      itemsIndexed(state.lines, key = { index, _ -> index }) { _, line ->
        if (line.kind == "SPACE" || line.content.isEmpty()) Spacer(Modifier.height(5.dp))
        else if (line.kind == "CODE") Text(line.content, color = Blue, fontFamily = FontFamily.Monospace,
          fontSize = 12.sp, modifier = Modifier.fillMaxWidth().background(Bg).padding(7.dp))
        else MarkdownInline(line.content, line.kind)
      }
    }
    if (state?.truncated == true) Text("Long live previews are shortened. The complete note is saved and exported.",
      color = TextMuted, fontSize = 11.sp)
  }
}

@Composable
private fun MarkdownInline(text: String, kind: String) {
  val context = LocalContext.current
  val annotated = remember(text) {
    val pattern = Regex("\\*\\*(.+?)\\*\\*|_([^_]+)_|<u>(.*?)</u>|~~(.*?)~~|`([^`]+)`|\\[([^]]+)]\\(([^)]+)\\)")
    buildAnnotatedString {
      var offset = 0
      pattern.findAll(text).forEach { match ->
        append(text.substring(offset, match.range.first))
        val start = length
        val content = (1..6).firstNotNullOfOrNull { match.groups[it]?.value } ?: match.value
        append(content)
        val style = when {
          match.groups[1] != null -> SpanStyle(fontWeight = FontWeight.Bold)
          match.groups[2] != null -> SpanStyle(fontStyle = FontStyle.Italic)
          match.groups[3] != null -> SpanStyle(textDecoration = TextDecoration.Underline)
          match.groups[4] != null -> SpanStyle(textDecoration = TextDecoration.LineThrough)
          match.groups[5] != null -> SpanStyle(color = Blue, fontFamily = FontFamily.Monospace, background = Bg)
          else -> SpanStyle(color = Purple, textDecoration = TextDecoration.Underline)
        }
        addStyle(style, start, length)
        match.groups[7]?.value?.let { addStringAnnotation("URL", it, start, length) }
        offset = match.range.last + 1
      }
      append(text.substring(offset))
    }
  }
  ClickableText(annotated,
    modifier = Modifier.fillMaxWidth().then(if (kind == "QUOTE")
      Modifier.border(1.dp, Purple.copy(alpha = .35f), RoundedCornerShape(8.dp)).padding(10.dp) else Modifier),
    style = MaterialTheme.typography.bodyMedium.copy(color = if (kind == "QUOTE") TextMuted else TextPrimary,
      fontSize = when (kind) { "H1" -> 22.sp; "H2" -> 18.sp; else -> 14.sp },
      fontWeight = if (kind == "H1" || kind == "H2") FontWeight.SemiBold else FontWeight.Normal),
    onClick = { position ->
      annotated.getStringAnnotations("URL", position, position).firstOrNull()?.item?.let { url ->
        val uri = Uri.parse(url)
        if (uri.scheme?.lowercase() in setOf("http", "https"))
          runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
      }
    })
}

@Composable
internal fun NotesError(error: String?, onDismiss: () -> Unit) {
  if (error != null) AlertDialog(onDismissRequest = onDismiss, title = { Text("Could not save") },
    text = { Text(error) }, confirmButton = { TextButton(onDismiss) { Text("OK") } })
}

@Composable
internal fun FolderManager(folders: List<NoteFolderEntity>, vm: NotesViewModel, onClose: () -> Unit) {
  var editing by remember { mutableStateOf<NoteFolderEntity?>(null) }
  var name by remember { mutableStateOf("") }
  var deleting by remember { mutableStateOf<NoteFolderEntity?>(null) }
  AlertDialog(onDismissRequest = onClose, title = { Text("Note folders") }, text = {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Deleting a folder keeps its notes in All Notes.", color = TextMuted, fontSize = 12.sp)
      LazyColumn(Modifier.heightIn(max = 260.dp)) {
        items(folders, key = { it.id }) { folder ->
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Folder, null, tint = folder.color?.let { Color(it) } ?: Purple)
            Text(folder.name, Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 13.sp)
            IconButton({ editing = folder; name = folder.name }) { Icon(Icons.Outlined.Edit, "Rename ${folder.name}", modifier = Modifier.size(18.dp)) }
            IconButton({ deleting = folder }) { Icon(Icons.Outlined.DeleteOutline, "Delete ${folder.name}", modifier = Modifier.size(18.dp), tint = Rose) }
          }
        }
      }
      OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(if (editing == null) "New folder" else "Rename folder") })
      Row {
        if (editing != null) TextButton({ editing = null; name = "" }) { Text("Cancel edit") }
        TextButton({ vm.saveFolder((editing ?: NoteFolderEntity(name = "")).copy(name = name)) {
          name = ""; editing = null
        } }, enabled = name.isNotBlank()) { Text(if (editing == null) "Add folder" else "Save name") }
      }
    }
  }, confirmButton = { TextButton(onClose) { Text("Done") } })
  deleting?.let { folder ->
    AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete ${folder.name}?") },
      text = { Text("Its notes will remain available in All Notes.") },
      confirmButton = { TextButton({ vm.deleteFolder(folder.id); deleting = null }) { Text("Delete folder", color = Rose) } },
      dismissButton = { TextButton({ deleting = null }) { Text("Cancel") } })
  }
}

object NoteExport {
  fun markdown(detail: NoteWithDetails): String = buildString {
    append("# ").append(detail.note.title).append("\n\n").append(detail.note.content)
    if (detail.checklist.isNotEmpty()) {
      append("\n\n## Checklist\n")
      detail.checklist.sortedBy { it.position }.forEach {
        append(if (it.isCompleted) "- [x] " else "- [ ] ").append(it.text).append('\n')
      }
    }
    if (detail.tags.isNotEmpty()) append("\n\nTags: ").append(detail.tags.joinToString(" ") { "#${it.name}" })
    append('\n')
  }
  fun csv(output: OutputStream, detail: NoteWithDetails) = CsvWriter.write(output,
    listOf("Title", "Content", "Type", "Tags", "Pinned", "Favorite", "Private", "Background ARGB", "Checklist"),
    sequenceOf(listOf<Any?>(detail.note.title, detail.note.content, detail.note.noteType,
      detail.tags.joinToString("; ") { it.name }, detail.note.isPinned, detail.note.isFavorite,
      detail.note.isLocked, detail.note.backgroundColor.toString(16),
      detail.checklist.sortedBy { it.position }.joinToString("\n") { "[${if (it.isCompleted) "x" else " "}] ${it.text}" })))
}

@Composable
internal fun NoteExportActions(title: String, markdown: () -> String, csv: (OutputStream) -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var exporting by remember { mutableStateOf(false) }
  var result by remember { mutableStateOf<Pair<Uri, String>?>(null) }
  var error by remember { mutableStateOf<String?>(null) }
  fun write(uri: Uri?, mime: String, writer: (OutputStream) -> Unit) {
    if (uri == null) return
    scope.launch {
      exporting = true
      try { DocumentFiles.write(context, uri, writer); result = uri to mime }
      catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; error = e.message ?: "Export failed" }
      finally { exporting = false }
    }
  }
  val mdLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
    write(uri, "text/markdown") { output -> output.write(markdown().toByteArray(Charsets.UTF_8)) }
  }
  val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
    write(uri, "text/csv", csv)
  }
  val safeName = title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(70).ifEmpty { "Focusly-note" }
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedButton({ mdLauncher.launch("$safeName.md") }, enabled = !exporting, modifier = Modifier.weight(1f)) {
      Icon(Icons.Outlined.Description, null, Modifier.size(17.dp)); Text(" Markdown", fontSize = 12.sp)
    }
    OutlinedButton({ csvLauncher.launch("$safeName.csv") }, enabled = !exporting, modifier = Modifier.weight(1f)) {
      Icon(Icons.Outlined.FileDownload, null, Modifier.size(17.dp)); Text(" CSV", fontSize = 12.sp)
    }
  }
  if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Purple)
  NotesError(error) { error = null }
  result?.let { (uri, mime) ->
    AlertDialog(onDismissRequest = { result = null }, title = { Text("Export saved") }, text = { Text("Your document is ready in the destination you selected.") },
      confirmButton = { TextButton({ result = null }) { Text("Done") } },
      dismissButton = { Row {
        TextButton({ if (!DocumentFiles.open(context, uri, mime)) error = "No app is available to open this format." }) { Text("Open") }
        TextButton({ runCatching { DocumentFiles.share(context, uri, mime) }.onFailure { error = "Sharing is unavailable on this device." } }) { Text("Share") }
      } })
  }
}
