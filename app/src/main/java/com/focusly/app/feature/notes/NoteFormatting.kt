package com.focusly.app.feature.notes

enum class MarkdownAction { HEADING_1, HEADING_2, BOLD, ITALIC, UNDERLINE, STRIKETHROUGH,
  BULLET, NUMBERED, QUOTE, CODE, LINK, CHECKBOX }

data class FormattedNoteText(val text: String, val selectionStart: Int, val selectionEnd: Int)

/** Selection offsets are UTF-16, matching Android/Compose text fields, including Bangla text. */
object NoteFormatting {
  fun apply(text: String, selectionStart: Int, selectionEnd: Int, action: MarkdownAction): FormattedNoteText {
    val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
    val end = maxOf(selectionStart, selectionEnd).coerceIn(start, text.length)
    return when (action) {
      MarkdownAction.BOLD -> wrap(text, start, end, "**", "**")
      MarkdownAction.ITALIC -> wrap(text, start, end, "_", "_")
      MarkdownAction.UNDERLINE -> wrap(text, start, end, "<u>", "</u>")
      MarkdownAction.STRIKETHROUGH -> wrap(text, start, end, "~~", "~~")
      MarkdownAction.CODE -> wrap(text, start, end, "`", "`")
      MarkdownAction.LINK -> {
        val label = text.substring(start, end).ifEmpty { "link text" }
        val inserted = "[$label](https://)"
        val destinationStart = start + label.length + 3
        FormattedNoteText(text.replaceRange(start, end, inserted), destinationStart, destinationStart + 8)
      }
      else -> block(text, start, end, action)
    }
  }

  private fun wrap(text: String, start: Int, end: Int, prefix: String, suffix: String): FormattedNoteText {
    val selected = text.substring(start, end)
    // Toggle a complete marked selection or the markers immediately surrounding the selection.
    if (selected.length >= prefix.length + suffix.length && selected.startsWith(prefix) && selected.endsWith(suffix)) {
      val plain = selected.substring(prefix.length, selected.length - suffix.length)
      return FormattedNoteText(text.replaceRange(start, end, plain), start, start + plain.length)
    }
    if (start >= prefix.length && end + suffix.length <= text.length &&
      text.substring(start - prefix.length, start) == prefix && text.substring(end, end + suffix.length) == suffix) {
      val outerStart = start - prefix.length
      return FormattedNoteText(text.replaceRange(outerStart, end + suffix.length, selected),
        outerStart, outerStart + selected.length)
    }
    val plain = selected.ifEmpty { "text" }
    return FormattedNoteText(text.replaceRange(start, end, prefix + plain + suffix),
      start + prefix.length, start + prefix.length + plain.length)
  }

  private fun block(text: String, start: Int, end: Int, action: MarkdownAction): FormattedNoteText {
    val lineStart = text.lastIndexOf('\n', start - 1).let { if (it < 0) 0 else it + 1 }
    // A trailing selected newline belongs to the last selected line, rather than the following one.
    val endAnchor = if (end > start && text[end - 1] == '\n') end - 1 else end
    val lineEnd = text.indexOf('\n', endAnchor).let { if (it < 0) text.length else it }
    val lines = text.substring(lineStart, lineEnd).split('\n')
    val matcher = when (action) {
      MarkdownAction.HEADING_1 -> Regex("^# ")
      MarkdownAction.HEADING_2 -> Regex("^## ")
      MarkdownAction.BULLET -> Regex("^[-*+] ")
      MarkdownAction.NUMBERED -> Regex("^\\d+\\. ")
      MarkdownAction.QUOTE -> Regex("^> ")
      MarkdownAction.CHECKBOX -> Regex("^- \\[[ xX]] ")
      else -> error("Inline action cannot format a block")
    }
    val toggleOff = lines.all { matcher.containsMatchIn(it) }
    val replacement = lines.mapIndexed { index, line ->
      if (toggleOff) line.replaceFirst(matcher, "") else {
        val plain = when (action) {
          MarkdownAction.HEADING_1, MarkdownAction.HEADING_2 -> line.replaceFirst(Regex("^#{1,6} "), "")
          MarkdownAction.BULLET, MarkdownAction.NUMBERED, MarkdownAction.CHECKBOX ->
            line.replaceFirst(Regex("^(?:- \\[[ xX]] |[-*+] |\\d+\\. )"), "")
          else -> line
        }
        val prefix = when (action) {
          MarkdownAction.HEADING_1 -> "# "
          MarkdownAction.HEADING_2 -> "## "
          MarkdownAction.BULLET -> "- "
          MarkdownAction.NUMBERED -> "${index + 1}. "
          MarkdownAction.QUOTE -> "> "
          MarkdownAction.CHECKBOX -> "- [ ] "
          else -> error("Inline action cannot format a block")
        }
        prefix + plain
      }
    }.joinToString("\n")
    return FormattedNoteText(text.replaceRange(lineStart, lineEnd, replacement),
      lineStart, lineStart + replacement.length)
  }

  fun preview(markdown: String): String = markdown
    .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
    .replace(Regex("(?m)^#{1,6}\\s+"), "")
    .replace(Regex("(?m)^- \\[[ xX]]\\s+"), "")
    .replace(Regex("(?m)^(?:[-*+]|\\d+\\.)\\s+"), "")
    .replace(Regex("(?m)^>\\s*"), "")
    .replace("<u>", "").replace("</u>", "")
    .replace("**", "").replace("~~", "").replace("`", "")
    .replace(Regex("_([^_]+)_"), "$1")
    .replace(Regex("\\s+"), " ").trim()

  fun wordCount(markdown: String): Int =
    Regex("[\\p{L}\\p{N}][\\p{L}\\p{N}\\p{M}'’_-]*").findAll(preview(markdown)).count()
}

/** ARGB colors are saved on each note; these dark canvases apply to cards and the editor. */
object NotePalette {
  val colors: List<Long> = listOf(0xFF1B1E27, 0xFF102E53, 0xFF202C46, 0xFF302847,
    0xFF3F2C20, 0xFF17362D, 0xFF2E2635)
  val names: List<String> = listOf("Graphite", "Deep Navy", "Ice Blue", "Violet", "Amber", "Forest", "Rose")
}
