package com.focusly.app.feature.notes

import com.focusly.app.core.database.*
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class NoteExportTest {
  private fun note() = NoteWithDetails(
    NoteEntity(id = 7, title = "আজ, \"Study\"", content = "# Plan\nKeep **calm**", backgroundColor = NotePalette.colors[1]),
    listOf(NoteChecklistItemEntity(id = 2, noteId = 7, text = "Second", position = 1),
      NoteChecklistItemEntity(id = 1, noteId = 7, text = "প্রথম কাজ", position = 0, isCompleted = true)),
    listOf(TagEntity(id = 3, name = "Study", normalizedName = "study")))

  @Test fun markdownIncludesFullUnmodifiedFormattingAndOrderedChecklist() {
    val result = NoteExport.markdown(note())
    assertTrue(result.contains("# Plan\nKeep **calm**"))
    assertTrue(result.indexOf("- [x] প্রথম কাজ") < result.indexOf("- [ ] Second"))
    assertTrue(result.endsWith("Tags: #Study\n"))
  }
  @Test fun csvPreservesBanglaEscapesQuotesCommasAndMultilineFields() {
    val bytes = ByteArrayOutputStream()
    NoteExport.csv(bytes, note())
    val output = bytes.toString("UTF-8")
    assertTrue(output.startsWith("Title,Content,Type,Tags,Pinned,Favorite,Private,Background ARGB,Checklist\r\n"))
    assertTrue(output.contains("\"আজ, \"\"Study\"\"\""))
    assertTrue(output.contains("\"# Plan\nKeep **calm**\""))
    assertTrue(output.contains("[x] প্রথম কাজ\n[ ] Second"))
    assertTrue(output.endsWith("\r\n"))
  }
}
