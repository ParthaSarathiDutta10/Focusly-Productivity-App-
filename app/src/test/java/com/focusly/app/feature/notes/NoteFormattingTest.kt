package com.focusly.app.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteFormattingTest {
  @Test fun boldRoundTripPreservesBanglaAndSelection() {
    val input = "আজ কাজ শুরু"
    val formatted = NoteFormatting.apply(input, 3, 6, MarkdownAction.BOLD)
    assertEquals("আজ **কাজ** শুরু", formatted.text)
    val restored = NoteFormatting.apply(formatted.text, formatted.selectionStart,
      formatted.selectionEnd, MarkdownAction.BOLD)
    assertEquals(input, restored.text)
    assertEquals(3, restored.selectionStart)
    assertEquals(6, restored.selectionEnd)
  }

  @Test fun reversedSelectionAndEntireWrapperToggle() {
    val formatted = NoteFormatting.apply("hello world", 5, 0, MarkdownAction.BOLD)
    assertEquals("**hello** world", formatted.text)
    assertEquals("hello world", NoteFormatting.apply(formatted.text, 0, 9, MarkdownAction.BOLD).text)
  }

  @Test fun emptySelectionAddsEditablePlaceholder() {
    val formatted = NoteFormatting.apply("", 0, 0, MarkdownAction.UNDERLINE)
    assertEquals("<u>text</u>", formatted.text)
    assertEquals("text", formatted.text.substring(formatted.selectionStart, formatted.selectionEnd))
  }

  @Test fun headingReplacesLevelWithoutDuplicatingPrefixes() {
    val formatted = NoteFormatting.apply("# Plan\nNext", 2, 4, MarkdownAction.HEADING_2)
    assertEquals("## Plan\nNext", formatted.text)
    assertEquals("Plan\nNext", NoteFormatting.apply(formatted.text, formatted.selectionStart,
      formatted.selectionEnd, MarkdownAction.HEADING_2).text)
  }

  @Test fun numberedListUsesSelectedLinesAndIgnoresTrailingNewline() {
    val input = "before\nfirst\nsecond\nafter"
    val formatted = NoteFormatting.apply(input, 7, 20, MarkdownAction.NUMBERED)
    assertEquals("before\n1. first\n2. second\nafter", formatted.text)
    assertEquals(input, NoteFormatting.apply(formatted.text, formatted.selectionStart,
      formatted.selectionEnd, MarkdownAction.NUMBERED).text)
  }

  @Test fun checklistConversionAndTogglePreserveText() {
    val formatted = NoteFormatting.apply("- one\n- two", 0, 11, MarkdownAction.CHECKBOX)
    assertEquals("- [ ] one\n- [ ] two", formatted.text)
    assertEquals("one\ntwo", NoteFormatting.apply("- [x] one\n- [ ] two", 0, 19, MarkdownAction.CHECKBOX).text)
  }

  @Test fun linkSelectsDestinationForEditing() {
    val formatted = NoteFormatting.apply("Read docs", 5, 9, MarkdownAction.LINK)
    assertEquals("Read [docs](https://)", formatted.text)
    assertEquals("https://", formatted.text.substring(formatted.selectionStart, formatted.selectionEnd))
  }

  @Test fun previewRemovesSupportedFormattingAndCountsUnicodeWords() {
    val input = "## আজকের কাজ\n- [x] **Read** [notes](https://example.com)\n> _শান্ত থাকি_"
    assertEquals("আজকের কাজ Read notes শান্ত থাকি", NoteFormatting.preview(input))
    assertEquals(6, NoteFormatting.wordCount(input))
  }
}
