package com.focusly.app.feature.goals

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import com.focusly.app.feature.finance.*
import java.time.LocalDate

@Composable
internal fun GoalEditor(value: GoalEntity, allGoals: List<GoalEntity>, vm: GoalsViewModel, onClose: () -> Unit) {
  var name by remember(value.id) { mutableStateOf(value.name) }
  var category by remember(value.id) { mutableStateOf(value.category) }
  var type by remember(value.id) { mutableStateOf(value.goalType) }
  var current by remember(value.id) { mutableStateOf(value.currentValue) }
  var target by remember(value.id) { mutableStateOf(value.targetValue) }
  var start by remember(value.id) { mutableStateOf(value.startDate) }
  var deadline by remember(value.id) { mutableStateOf(value.deadline ?: "") }
  var description by remember(value.id) { mutableStateOf(value.description) }
  var note by remember(value.id) { mutableStateOf(value.notes) }
  var parent by remember(value.id) { mutableStateOf(value.parentGoalId?.toString() ?: "none") }
  var color by remember(value.id) { mutableStateOf(value.color) }
  var localError by remember { mutableStateOf<String?>(null) }
  val error by vm.error.collectAsState()
  val busy by vm.busy.collectAsState()
  val parents = remember(allGoals, value.id) {
    val relationships = allGoals.associate { it.id to it.parentGoalId }
    allGoals.filter { GoalMath.hierarchyIsValid(value.id, it.id, relationships) }
  }
  FinanceFormDialog(if (value.id == 0L) "New personal goal" else "Edit goal", onClose) {
    FinanceField("Goal name", name, { name = it })
    FinanceField("Category", category, { category = it })
    Text("PROGRESS TYPE", color = TextMuted, fontSize = 10.sp)
    FinanceChoices(listOf("PERCENTAGE" to "Percentage", "NUMERIC" to "Numeric", "MONEY" to "Money", "COUNT" to "Count", "MILESTONE" to "Milestones"), type, { type = it })
    if (type != "MILESTONE") {
      FinanceField(if (type == "MONEY") "Current amount · BDT" else "Current value", current, { current = it }, numeric = true)
      FinanceField(if (type == "MONEY") "Target amount · BDT" else "Target value", target, { target = it }, numeric = true)
    } else Text("Milestone goals advance when their checklist milestones are completed.", fontSize = 11.sp, color = TextMuted)
    FinanceField("Start date · YYYY-MM-DD", start, { start = it })
    FinanceField("Deadline · YYYY-MM-DD (optional)", deadline, { deadline = it })
    Text("PARENT GOAL", color = TextMuted, fontSize = 10.sp)
    FinanceChoices(listOf("none" to "Standalone") + parents.map { it.id.toString() to it.name }, parent, { parent = it })
    FinanceColorPicker(color, { color = it })
    FinanceField("Description", description, { description = it }, singleLine = false)
    FinanceField("Notes", note, { note = it }, singleLine = false)
    FinanceError(localError ?: error)
    PrimaryButton("Save goal", {
      runCatching {
        LocalDate.parse(start)
        val due = deadline.takeIf { it.isNotBlank() }?.also { LocalDate.parse(it) }
        value.copy(name = name, category = category.ifBlank { "Personal" }, goalType = type,
          currentValue = if (type == "MILESTONE") "0" else GoalMath.canonicalValue(current, type),
          targetValue = if (type == "MILESTONE") "1" else GoalMath.canonicalValue(target, type),
          startDate = start, deadline = due, parentGoalId = parent.takeUnless { it == "none" }?.toLong(), color = color, description = description, notes = note)
      }.onSuccess { localError = null; vm.saveGoal(it, onClose) }.onFailure { localError = it.message ?: "Check the values and dates" }
    }, enabled = !busy)
  }
}

@Composable
internal fun MilestoneEditor(value: GoalMilestoneEntity, vm: GoalsViewModel, onClose: () -> Unit) {
  var title by remember(value.id) { mutableStateOf(value.title) }
  var description by remember(value.id) { mutableStateOf(value.description) }
  var due by remember(value.id) { mutableStateOf(value.dueDate ?: "") }
  var localError by remember { mutableStateOf<String?>(null) }
  val error by vm.error.collectAsState()
  val busy by vm.busy.collectAsState()
  FinanceFormDialog(if (value.id == 0L) "Add milestone" else "Edit milestone", onClose) {
    FinanceField("Milestone title", title, { title = it })
    FinanceField("Description", description, { description = it }, singleLine = false)
    FinanceField("Due date · YYYY-MM-DD (optional)", due, { due = it })
    FinanceError(localError ?: error)
    PrimaryButton("Save milestone", {
      runCatching { value.copy(title = title, description = description, dueDate = due.takeIf { it.isNotBlank() }?.also { LocalDate.parse(it) }) }
        .onSuccess { localError = null; vm.saveMilestone(it, onClose) }.onFailure { localError = "Use a valid due date" }
    }, enabled = !busy)
  }
}

@Composable
internal fun GoalProgressEditor(goal: GoalEntity, vm: GoalsViewModel, onClose: () -> Unit) {
  var value by remember(goal.id) { mutableStateOf(goal.currentValue) }
  var note by remember { mutableStateOf("") }
  var localError by remember { mutableStateOf<String?>(null) }
  val error by vm.error.collectAsState()
  val busy by vm.busy.collectAsState()
  FinanceFormDialog("Update progress", onClose) {
    Text(goal.name, fontSize = 17.sp)
    FinanceField(if (goal.goalType == "MONEY") "Current total · BDT" else "Current total", value, { value = it }, numeric = true)
    Text("Enter the total you have reached, not an amount to add. Target: ${goal.targetValue}", color = TextMuted, fontSize = 11.sp)
    FinanceField("Progress note", note, { note = it }, singleLine = false)
    FinanceError(localError ?: error)
    PrimaryButton("Record progress", {
      runCatching { GoalMath.canonicalValue(value, goal.goalType) }.onSuccess { localError = null; vm.recordProgress(goal.id, it, note, onClose) }.onFailure { localError = it.message }
    }, enabled = !busy)
  }
}
