package com.focusly.app.feature.goals

import android.content.Context
import android.net.Uri
import com.focusly.app.core.database.FocuslyDatabase
import com.focusly.app.core.database.GoalEntity
import com.focusly.app.core.export.CsvWriter
import com.focusly.app.core.export.DocumentFiles
import com.focusly.app.feature.finance.LocalPdfReport
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object GoalsCsv {
  val headers = listOf("ID", "Name", "Category", "Type", "Current Value", "Target Value", "Start Date", "Deadline", "Parent Goal ID", "Completed", "Description", "Notes")
  fun row(goal: GoalEntity): List<Any?> = with(goal) {
    listOf(id, name, category, goalType, currentValue, targetValue, startDate, deadline, parentGoalId, isCompleted, description, notes)
  }
}

@Singleton
class GoalsExportService @Inject constructor(@ApplicationContext private val context: Context, private val db: FocuslyDatabase) {
  suspend fun csv(uri: Uri) = withContext(Dispatchers.IO) {
    require(uri.scheme == "content") { "Choose an export destination" }
    context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
      writer.write(CsvWriter.row(GoalsCsv.headers))
      var offset = 0
      do {
        val rows = db.goalsDao().getGoals(1000, offset)
        rows.forEach { writer.write(CsvWriter.row(GoalsCsv.row(it))) }
        offset += rows.size
      } while (rows.size == 1000)
    } ?: error("Cannot write to the selected destination")
  }

  suspend fun pdf(uri: Uri) = withContext(Dispatchers.IO) {
    LocalPdfReport("Focusly Goals", "Local goal progress report").use { report ->
      var offset = 0
      do {
        val rows = db.goalsDao().getGoals(1000, offset)
        if (offset == 0 && rows.isEmpty()) report.line("No goals created yet.")
        rows.forEach { goal ->
          report.heading(goal.name)
          report.line("${goal.category} · ${goal.goalType} · ${if (goal.isCompleted) "Completed" else "In progress"}")
          report.line("${goal.currentValue} / ${goal.targetValue}${if (goal.goalType == "MONEY") " BDT" else ""} · Started ${goal.startDate}${goal.deadline?.let { " · Due $it" } ?: ""}")
          if (goal.description.isNotBlank()) report.line(goal.description)
          if (goal.notes.isNotBlank()) report.line(goal.notes, muted = true)
          db.goalsDao().getMilestones(goal.id).forEach { milestone -> report.line("${if (milestone.isCompleted) "[Done]" else "[Pending]"} ${milestone.title}${milestone.dueDate?.let { " · Due $it" } ?: ""}") }
        }
        offset += rows.size
      } while (rows.size == 1000)
      DocumentFiles.write(context, uri) { report.writeTo(it) }
    }
  }
}
