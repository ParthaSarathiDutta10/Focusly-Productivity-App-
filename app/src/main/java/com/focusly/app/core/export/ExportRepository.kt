package com.focusly.app.core.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.focusly.app.core.database.FocuslyDatabase
import com.focusly.app.core.security.SecurityController
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ExportKind(val title: String, val extension: String = "csv") {
  HABITS("Habit History CSV"), FOCUS("Focus Sessions CSV"), FINANCE("Finance CSV"),
  FINANCE_PDF("Finance PDF", "pdf"), TASKS("Tasks CSV"), NOTES("Notes CSV"),
  GOALS("Goals CSV"), BOOKMARKS("Bookmarks CSV"), SUBTASKS("Task Subtasks CSV"),
  HABIT_DEFINITIONS("Habit Definitions CSV"), HABIT_CATEGORIES("Habit Categories CSV"),
  NOTE_CHECKLISTS("Note Checklists CSV"), NOTE_FOLDERS("Note Folders CSV"), BOOKMARK_CATEGORIES("Bookmark Categories CSV"),
  PLANNER("Planner Entries CSV"), MILESTONES("Goal Milestones CSV"), GOAL_HISTORY("Goal Progress CSV")
}

object ExportAccessPolicy {
  fun area(kind: ExportKind): String = when (kind) {
    ExportKind.FINANCE, ExportKind.FINANCE_PDF -> "finance"
    ExportKind.NOTES, ExportKind.NOTE_CHECKLISTS, ExportKind.NOTE_FOLDERS -> "notes_export"
    else -> "backup"
  }
}

@Singleton
class ExportRepository @Inject constructor(private val db: FocuslyDatabase, private val security: SecurityController) {
  suspend fun hasPrivateRecords(kind: ExportKind): Boolean = withContext(Dispatchers.IO) {
    val table = when (kind) { ExportKind.NOTES, ExportKind.NOTE_CHECKLISTS, ExportKind.NOTE_FOLDERS -> "notes"; else -> return@withContext false }
    db.openHelper.writableDatabase.query("SELECT 1 FROM `$table` WHERE isLocked=1 LIMIT 1").use { it.moveToFirst() }
  }

  suspend fun write(kind: ExportKind, from: LocalDate, through: LocalDate, habitId: Long?, output: OutputStream) = withContext(Dispatchers.IO) {
    require(!through.isBefore(from)) { "End date must follow the start date." }
    require(security.state.value.accessible(ExportAccessPolicy.area(kind), hasPrivateRecords(kind))) { "Unlock the protected export first." }
    if (kind == ExportKind.FINANCE_PDF) { writePdf(from, through, output); return@withContext }
    val writer = OutputStreamWriter(output, Charsets.UTF_8)
    if (kind == ExportKind.FINANCE) {
      writer.write(CsvWriter.row(listOf("Date", "Time", "Type", "Category", "Amount", "Note", "Recurring")))
      var offset = 0
      while (true) {
        val page = db.financeDao().getTransactions(from.toString(), through.toString(), limit = 500, offset = offset)
        if (page.isEmpty()) break
        page.forEach { record -> val row = record.transaction
          writer.write(CsvWriter.row(listOf(row.date, row.timeMinutes?.let(::clock), row.type, record.categoryName,
            CsvWriter.money(row.amountMinor), row.note, row.isRecurringGenerated)))
        }
        offset += page.size
      }
    } else {
      val (query, headers, args) = when (kind) {
        ExportKind.HABITS -> Triple("""SELECT e.localDate,h.name,COALESCE(c.name,''),h.type,h.unit,h.targetValue,h.targetType,e.numericValue,e.booleanValue,
          CASE WHEN h.type='YES_NO' AND e.booleanValue=1 OR h.type='MEASURABLE' AND e.numericValue IS NOT NULL AND
          (h.targetType='AT_LEAST' AND e.numericValue>=h.targetValue OR h.targetType='AT_MOST' AND e.numericValue<=h.targetValue OR h.targetType='EXACTLY' AND ABS(e.numericValue-h.targetValue)<0.0000001) THEN 'SUCCESS' ELSE 'MISSED' END,e.note
          FROM habit_entries e JOIN habits h ON h.id=e.habitId LEFT JOIN habit_categories c ON c.id=h.categoryId
          WHERE e.localDate BETWEEN ? AND ? AND (? IS NULL OR h.id=?) ORDER BY e.localDate,h.name""",
          listOf("Date", "Habit Name", "Category", "Type", "Unit", "Target", "Target Type", "Actual Value", "Boolean State", "Success Status", "Entry Note"),
          arrayOf<Any?>(from.toString(), through.toString(), habitId, habitId))
        ExportKind.FOCUS -> Triple("SELECT startedAt,completedAt,plannedDurationMillis,actualDurationMillis,type,status,'' AS linkedTask,'' AS interruptions FROM focus_sessions WHERE completedAt>=? AND completedAt<? ORDER BY startedAt",
          listOf("Date", "Start Time", "End Time", "Planned Duration", "Actual Duration", "Session Type", "Completion Status", "Linked Task", "Interruptions"),
          arrayOf<Any?>(from.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), through.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()))
        ExportKind.TASKS -> Triple("SELECT title,notes,scheduledAt,completed,isPinned,createdAt FROM tasks WHERE createdAt>=? AND createdAt<? ORDER BY createdAt",
          listOf("Title", "Notes", "Scheduled Timestamp", "Completed", "Pinned", "Created Timestamp"), momentArgs(from, through))
        ExportKind.NOTES -> Triple("SELECT n.title,n.content,n.noteType,n.backgroundColor,n.isPinned,n.isFavorite,n.isLocked,n.createdAt,n.updatedAt,COALESCE(f.name,''),(SELECT GROUP_CONCAT(t.name,'; ') FROM note_tags nt JOIN tags t ON t.id=nt.tagId WHERE nt.noteId=n.id) FROM notes n LEFT JOIN note_folders f ON f.id=n.folderId WHERE n.updatedAt>=? AND n.updatedAt<? ORDER BY n.updatedAt",
          listOf("Title", "Markdown", "Type", "Background ARGB", "Pinned", "Favorite", "Private", "Created Timestamp", "Updated Timestamp", "Folder", "Tags"), momentArgs(from, through))
        ExportKind.GOALS -> Triple("SELECT name,description,goalType,currentValue,targetValue,startDate,deadline,isCompleted,notes FROM goals WHERE startDate BETWEEN ? AND ? ORDER BY startDate",
          listOf("Name", "Description", "Type", "Current Value", "Target Value", "Start Date", "Deadline", "Completed", "Notes"), arrayOf<Any?>(from.toString(), through.toString()))
        ExportKind.BOOKMARKS -> Triple("SELECT b.url,b.title,b.description,b.isRead,b.isFavorite,b.isArchived,b.createdAt,COALESCE(c.name,''),(SELECT GROUP_CONCAT(t.name,'; ') FROM bookmark_tags bt JOIN tags t ON t.id=bt.tagId WHERE bt.bookmarkId=b.id) FROM bookmarks b LEFT JOIN bookmark_categories c ON c.id=b.categoryId WHERE b.createdAt>=? AND b.createdAt<? ORDER BY b.createdAt",
          listOf("URL", "Title", "Description", "Read", "Favorite", "Archived", "Created Timestamp", "Category", "Tags"), momentArgs(from, through))
        ExportKind.SUBTASKS -> Triple("SELECT t.title,s.title,s.isCompleted,s.position,s.createdAt,s.updatedAt FROM task_subtasks s JOIN tasks t ON t.id=s.taskId WHERE s.createdAt>=? AND s.createdAt<? ORDER BY s.taskId,s.position",
          listOf("Parent Task", "Subtask", "Completed", "Position", "Created Timestamp", "Updated Timestamp"), momentArgs(from, through))
        ExportKind.HABIT_DEFINITIONS -> Triple("SELECT h.name,COALESCE(c.name,''),h.type,h.unit,h.targetValue,h.targetType,h.frequencyType,h.weekdays,h.reminderMinutes,h.reminderDays,h.colorArgb,h.startDate,h.notes FROM habits h LEFT JOIN habit_categories c ON c.id=h.categoryId ORDER BY h.name",
          listOf("Habit", "Category", "Type", "Unit", "Target", "Target Type", "Frequency", "Weekdays", "Reminder Minutes", "Reminder Days", "Color ARGB", "Start Date", "Notes"), emptyArray<Any?>())
        ExportKind.HABIT_CATEGORIES -> Triple("SELECT name,color FROM habit_categories ORDER BY name", listOf("Category", "Color ARGB"), emptyArray<Any?>())
        ExportKind.NOTE_CHECKLISTS -> Triple("SELECT n.title,i.text,i.isCompleted,i.position FROM note_checklist_items i JOIN notes n ON n.id=i.noteId WHERE i.updatedAt>=? AND i.updatedAt<? ORDER BY i.noteId,i.position", listOf("Note", "Item", "Completed", "Position"), momentArgs(from, through))
        ExportKind.NOTE_FOLDERS -> Triple("SELECT name,color,createdAt FROM note_folders ORDER BY name", listOf("Folder", "Color ARGB", "Created Timestamp"), emptyArray<Any?>())
        ExportKind.BOOKMARK_CATEGORIES -> Triple("SELECT name,color FROM bookmark_categories ORDER BY name", listOf("Category", "Color ARGB"), emptyArray<Any?>())
        ExportKind.PLANNER -> Triple("SELECT title,date,timeMinutes,durationMinutes,notes,isCompleted FROM planner_entries WHERE date BETWEEN ? AND ? ORDER BY date,timeMinutes", listOf("Title", "Date", "Time Minutes", "Duration Minutes", "Notes", "Completed"), arrayOf<Any?>(from.toString(), through.toString()))
        ExportKind.MILESTONES -> Triple("SELECT g.name,m.title,m.description,m.dueDate,m.isCompleted,m.position,m.completedAt FROM goal_milestones m JOIN goals g ON g.id=m.goalId WHERE m.createdAt>=? AND m.createdAt<? ORDER BY m.goalId,m.position", listOf("Goal", "Milestone", "Description", "Due Date", "Completed", "Position", "Completed Timestamp"), momentArgs(from, through))
        ExportKind.GOAL_HISTORY -> Triple("SELECT g.name,p.localDate,p.value,p.note,p.recordedAt FROM goal_progress_entries p JOIN goals g ON g.id=p.goalId WHERE p.localDate BETWEEN ? AND ? ORDER BY p.recordedAt", listOf("Goal", "Date", "Value", "Note", "Recorded Timestamp"), arrayOf<Any?>(from.toString(), through.toString()))
        else -> error("Unsupported export.")
      }
      writer.write(CsvWriter.row(headers))
      db.openHelper.writableDatabase.query(query, args).use { cursor ->
        while (cursor.moveToNext()) {
          val values: List<Any?> = if (kind == ExportKind.FOCUS) {
            val start = Instant.ofEpochMilli(cursor.getLong(0)).atZone(ZoneId.systemDefault())
            val end = Instant.ofEpochMilli(cursor.getLong(1)).atZone(ZoneId.systemDefault())
            listOf(start.toLocalDate(), start.toLocalTime(), end.toLocalTime(), cursor.getLong(2), cursor.getLong(3), cursor.getString(4), cursor.getString(5), "", "")
          } else (0 until cursor.columnCount).map { index -> if (cursor.isNull(index)) null else cursor.getString(index) }
          writer.write(CsvWriter.row(values))
        }
      }
    }
    writer.flush()
  }

  private suspend fun writePdf(from: LocalDate, through: LocalDate, output: OutputStream) {
    val totals = db.financeDao().getTotals(from.toString(), through.toString())
    val categories = db.financeDao().getCategoryTotals(from.toString(), through.toString())
    val budgets = db.financeDao().getBudgets(YearMonth.from(through).toString())
    val pdf = PdfDocument()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var page: PdfDocument.Page? = null
    var pageNumber = 0
    var y = 0f
    fun newPage() {
      page?.let(pdf::finishPage)
      page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
      page!!.canvas.drawColor(Color.rgb(16, 18, 26))
      paint.color = Color.rgb(204, 185, 255); paint.textSize = 20f
      page!!.canvas.drawText("FOCUSLY · Finance Report", 36f, 46f, paint)
      paint.color = Color.LTGRAY; paint.textSize = 10f
      page!!.canvas.drawText("$from — $through · BDT · Page $pageNumber", 36f, 67f, paint)
      y = 104f
    }
    fun line(text: String, heading: Boolean = false) {
      if (page == null || y > 794f) newPage()
      paint.color = if (heading) Color.rgb(204,185,255) else Color.WHITE
      paint.textSize = if (heading) 13f else 10f
      val chunks = text.chunked(88).ifEmpty { listOf("") }
      chunks.forEach { part ->
        if (y > 794f) newPage()
        page!!.canvas.drawText(part, 36f, y, paint); y += if (heading) 25f else 18f
      }
    }
    try {
      line("Period overview", true)
      line("Income: ${CsvWriter.money(totals.incomeMinor)}    Expenses: ${CsvWriter.money(totals.expenseMinor)}")
      line("Net balance: ${CsvWriter.money(totals.balanceMinor)}    Transactions: ${totals.transactionCount}")
      line("Expense categories", true)
      categories.forEach { line("${it.name}: ${CsvWriter.money(it.totalMinor)} (${it.transactionCount} transactions)") }
      line("Budgets for ${YearMonth.from(through)}", true)
      budgets.forEach { budget ->
        val category = categories.firstOrNull { it.categoryId == budget.categoryKey }
        val spent = if (budget.categoryKey == 0L) db.financeDao().getTotals(through.withDayOfMonth(1).toString(), through.withDayOfMonth(through.lengthOfMonth()).toString()).expenseMinor
          else db.financeDao().getCategoryTotals(through.withDayOfMonth(1).toString(), through.withDayOfMonth(through.lengthOfMonth()).toString()).firstOrNull { it.categoryId == budget.categoryKey }?.totalMinor ?: 0
        line("${if (budget.categoryKey == 0L) "Overall" else category?.name ?: "Category ${budget.categoryKey}"}: Limit ${CsvWriter.money(budget.limitMinor)} · Spent ${CsvWriter.money(spent)} · Left ${CsvWriter.money(budget.limitMinor-spent)}")
      }
      line("Transaction history · Date | Type | Category | Amount | Note", true)
      var offset = 0
      while (true) {
        val rows = db.financeDao().getTransactions(from.toString(), through.toString(), limit = 500, offset = offset)
        if (rows.isEmpty()) break
        rows.forEach { val t = it.transaction; line("${t.date} ${t.timeMinutes?.let(::clock).orEmpty()} | ${t.type} | ${it.categoryName} | ${CsvWriter.money(t.amountMinor)} | ${t.note}") }
        offset += rows.size
      }
      page?.let(pdf::finishPage); page = null
      pdf.writeTo(output)
    } finally { pdf.close() }
  }

  private fun momentArgs(from: LocalDate, through: LocalDate): Array<Any?> = arrayOf(from.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), through.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
  private fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
}
